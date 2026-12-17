"""Collect only WSS1018 monotonic events from the isolated package on Pixel_7_Pro."""
import argparse
import collections
import csv
import json
import os
import re
import shutil
import subprocess
import time
from decimal import Decimal
from pathlib import Path

PACKAGE = "com.into.websoso.bench1018"
ACTIVITY = PACKAGE + "/com.into.websoso.ui.splash.SplashActivity"
ADB = os.environ.get("ADB") or shutil.which("adb") or str(Path.home() / "Library/Android/sdk/platform-tools/adb")
MAIN = [
    ("normal", "ABC"), ("taste", "BCA"), ("slow", "BC"), ("taste", "CAB"),
    ("normal", "BAC"), ("normal", "CBA"), ("taste", "ACB"), ("slow", "CB"),
    ("taste", "BAC"), ("normal", "BCA"), ("slow", "BC"), ("normal", "ACB"), ("taste", "ABC"),
]
STAGES = {
    "seed": [("normal", "C")],
    "warmup": [("taste", "A"), ("taste", "B"), ("normal", "C"), ("slow", "C")],
    "aa": [("normal", "BB"), ("taste", "BB"), ("slow", "BB"), ("normal", "BB")],
    "main": MAIN,
}
RUN_FIELDS = ["stage", "block", "run", "condition", "arm", "status", "reason"]
EVENT_FIELDS = ["stage", "run", "name", "ns"]


def adb(*args, timeout=15):
    p = subprocess.run([ADB, "-e", *args], capture_output=True, text=True, timeout=timeout)
    if p.returncode:
        raise RuntimeError(f"adb {args[0]} returned {p.returncode}")
    return p.stdout.strip()


def uptime(ns):
    return int(Decimal(ns) * 1_000_000_000)


def env():
    return {
        "host_epoch": time.time(), "host_load": os.getloadavg(),
        "host_free_bytes": shutil.disk_usage(".").free,
        "guest_df": adb("shell", "df", "-k", "/data").splitlines()[-1],
        "boot_completed": adb("shell", "getprop", "sys.boot_completed"),
        "display": adb("shell", "wm", "size"), "density": adb("shell", "wm", "density"),
        "awake": "mWakefulness=Awake" in adb("shell", "dumpsys", "power"),
        "keyguard_locked": "mShowingLockscreen=true" in adb("shell", "dumpsys", "window", "policy"),
        "anr_dialog": "Application Not Responding" in adb("shell", "dumpsys", "window", "windows"),
        "thermal": re.findall(r"Thermal Status: (\d+)", adb("shell", "dumpsys", "thermalservice")),
    }


def append_csv(path, fields, rows):
    exists = path.exists()
    with path.open("a", newline="") as output:
        writer = csv.writer(output)
        if not exists:
            writer.writerow(fields)
        writer.writerows(rows)


def app_events(pid):
    # Android logd filters by PID and our event tag; no other app/system messages collected.
    lines = adb("logcat", "-d", "--pid=" + pid, "-b", "main", "-v", "raw", "-s", "WSS1018:I", "*:S")
    events = [(m[1], int(m[2])) for line in lines.splitlines()
              if (m := re.fullmatch(r"([a-zA-Z0-9_]+) (\d+)", line.strip()))]
    origins = [i for i, e in enumerate(events) if e[0] == "app_t1"]
    return events[origins[-1]:] if origins else []


def measure(stage, arm, condition, progress):
    adb("shell", "am", "force-stop", PACKAGE)
    cmd = ("read stamp rest < /proc/uptime; echo $stamp; "
           f"exec am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "
           f"-n {ACTIVITY} --es arm {arm} --es condition {condition}")
    stamp = uptime(adb("shell", cmd).splitlines()[0])
    progress.append(("t0", stamp))
    started = time.monotonic()
    pid = ""
    events = []
    while time.monotonic() - started < 25:
        if not pid:
            pid = app_pid()
        if pid:
            events = app_events(pid)
            names = {k for k, _ in events}
            if {"title_frame", "cover_frame", "taste_adapter"} <= names:
                break
            if "auth_failed" in names or (events and not app_pid()):
                break
        time.sleep(0.15)
    progress.extend(events)
    if not {"title_frame", "cover_frame", "taste_adapter"} <= {k for k, _ in events}:
        return
    # Lower-section journey starts only after primary frames and taste list commitment.
    # Read the device timestamp immediately before the first standardized input action.
    scroll = adb("shell", "read stamp rest < /proc/uptime; echo $stamp; input swipe 540 1800 540 600 350")
    progress.append(("scroll_start", uptime(scroll.splitlines()[0])))
    for index in range(4):
        time.sleep(0.35)
        events = app_events(pid)
        if {"feed_frame", "taste_frame"} <= {k for k, _ in events}:
            break
        if index < 3:
            adb("shell", "input", "swipe", "540", "1800", "540", "600", "350")
    # Sample the actual app process clock between two device-shell readings.
    # am broadcast waits for completion. This runs after every observed endpoint.
    clock = adb("shell", "read lo rest < /proc/uptime; echo $lo; "
                "am broadcast -a com.into.websoso.bench1018.CLOCK "
                "-n com.into.websoso.bench1018/com.into.websoso.benchmark.ClockSampleReceiver; "
                "read hi rest < /proc/uptime; echo $hi").splitlines()
    shell_clock = [("clock_shell_before", uptime(clock[0])), ("clock_shell_after", uptime(clock[-1]))]
    progress[:] = [progress[0], progress[-1], *shell_clock, *app_events(pid)]


def app_pid():
    p = subprocess.run([ADB, "-e", "shell", "pidof", PACKAGE], capture_output=True, text=True)
    pid = p.stdout.strip()
    return pid if pid.isdigit() else ""


def validate(stage, arm, cond, events):
    stamps = {}
    count = collections.Counter()
    for k, v in events:
        stamps.setdefault(k, v)
        count[k] += 1
    reasons = []
    required = ["app_t1", f"config_{arm}_{cond}", "auth_start", "auth_success", "version_end",
                "timer_start", "timer_end", "nav_signal", "home_enter", "home_request_eligible",
                "upper_release", "popular_start", "popular_end", "feed_start", "feed_end",
                "taste_start", "taste_end", "taste_ready", "popular_adapter", "feed_adapter",
                "taste_adapter", "taste_presented", "title_frame", "cover_frame"]
    missing = [k for k in required if not count[k]]
    if missing:
        reasons.append("missing:" + ",".join(missing))
    if all(count[k] for k in ("popular_adapter", "feed_adapter", "taste_adapter")) and not all(count[k] == 1 for k in ("popular_items_3", "feed_items_6", "taste_items_10")):
        reasons.append("fixture_counts")
    if any(count[k] > 1 for k in required):
        reasons.append("duplicate_marker")
    if stage != "seed" and count["cover_frame"] and count["cover_source_DISK"] != 1:
        reasons.append("cover_cache")
    if stage != "seed" and count["image_fixture_fetch"]:
        reasons.append("image_fixture_cache_miss")
    def ordered(*keys):
        return not all(k in stamps for k in keys) or all(stamps[x] <= stamps[y] for x, y in zip(keys, keys[1:]))
    if not ordered("version_end","auth_success","nav_signal","home_enter","upper_release","title_frame"):
        reasons.append("navigation_order")
    if not ordered("timer_end","nav_signal"):
        reasons.append("timer_order")
    for section in ["popular", "feed"]:
        if not ordered(section+"_start",section+"_end","upper_release"):
            reasons.append("upper_order")
        if arm == "C":
            if any(count[k]!=1 for k in ["prep_start","prep_end","home_take_hit",section+"_reused"]):
                reasons.append("handoff_count_"+section)
            if not ordered("auth_success","prep_start",section+"_start","nav_signal","home_take_hit"):
                reasons.append("prefetch_order_"+section)
        elif count["prep_start"] or count["home_take_start"] or not ordered("home_request_eligible",section+"_start"):
            reasons.append("ordinary_path_"+section)
    if arm == "A" and not ordered("taste_ready","upper_release"):
        reasons.append("taste_gate")
    if cond == "taste" and arm != "A" and not ordered("upper_release","taste_ready"):
        reasons.append("delayed_release")
    if not ordered("home_request_eligible","taste_start") or not ordered("upper_release","cover_frame"):
        reasons.append("display_order")
    if "auth_success" in stamps and "auth_start" in stamps:
        elapsed = (stamps["auth_success"]-stamps["auth_start"])/1e6
        if (cond=="slow" and elapsed <1190) or (cond!="slow" and elapsed>=1000):
            reasons.append("auth_condition")
    return list(dict.fromkeys(reasons))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("session", type=Path)
    parser.add_argument("stage", choices=STAGES)
    args=parser.parse_args()
    folder,stage=args.session,args.stage
    folder.mkdir(parents=True,exist_ok=True)
    if adb("emu","avd","name").splitlines()[0]!="Pixel_7_Pro":
        raise SystemExit("Pixel_7_Pro must be selected")
    seen=list(csv.DictReader((folder/"runs.csv").open())) if (folder/"runs.csv").exists() else []
    if any(r["stage"]==stage for r in seen):
        raise SystemExit("Stage already started; preserve existing runs.")
    if stage!="seed":
        prev=list(STAGES)[list(STAGES).index(stage)-1]
        actual=[r for r in seen if r["stage"]==prev]
        if len(actual)!=sum(len(order) for _,order in STAGES[prev]) or any(r["status"]!="ok" for r in actual):
            raise SystemExit("Previous stage incomplete; inspect events before proceeding.")
    idx=0
    failures=0
    for block,(condition,arms) in enumerate(STAGES[stage],1):
        e=env()
        with (folder/"environment.jsonl").open("a") as out:
            out.write(json.dumps({"stage":stage,"block":block,**e})+"\n")
        if e["boot_completed"]!="1" or not e["awake"] or e["keyguard_locked"] or e["anr_dialog"]:
            raise SystemExit("Device not ready; environment preserved.")
        for arm in arms:
            idx+=1
            events=[]
            try:
                measure(stage,arm,condition,events)
                reasons=validate(stage,arm,condition,events)
            except (RuntimeError,subprocess.SubprocessError,ValueError,IndexError,OSError) as exc:
                reasons=["capture_"+type(exc).__name__]
            append_csv(folder/"events.csv",EVENT_FIELDS,[(stage,idx,k,v) for k,v in events])
            status="invalid" if reasons else "ok"
            append_csv(folder/"runs.csv",RUN_FIELDS,[(stage,block,idx,condition,arm,status,";".join(reasons))])
            print(f"{stage} {idx} {condition}/{arm}: {status} {';'.join(reasons)}",flush=True)
            failures=failures+1 if reasons else 0
            if reasons and (stage!="main" or failures>=2):
                raise SystemExit("Predeclared stop; raw sample preserved.")


if __name__=="__main__":
    main()
