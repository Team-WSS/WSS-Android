#!/usr/bin/env python3
"""Analyze one WSS 1018 session from runs.csv and events.csv.

Usage: python3 analysis.py SESSION [--out DIR]
Outputs by default go into SESSION/analysis. Times are milliseconds. Empty cells
mean unmeasured, invalid, or inapplicable. See metric-exclusions.csv for reasons.
Counts reflect observed trace markers only; the local fixture does not send the
three content requests over HTTP. A positive paired base-minus-changed duration
means the changed arm required less time. Positive request-start-to-Home means
the request began before Home entry. Per-block differences carry a flag for
whether the arms were consecutive in the actual session. A/A scale is the
largest absolute within-pair difference across all four scheduled B/B pairs.
A descriptive unanimity label requires the full paired sample, a median outside
that observed scale and all comparison blocks moving in the same direction.
"""
import argparse
import csv
from collections import defaultdict
from pathlib import Path
from statistics import median

MS = 1_000_000
PROC_TICK = 10 * MS
ARMS = {"normal": "ABC", "taste": "ABC", "slow": "BC"}
BLOCKS = {"normal": 5, "taste": 5, "slow": 3}
# Intervals are end minus start. Repo-to-Home is signed and positive for early work.
INTERVALS = {
    "t0_t1": ("t0", "app_t1"),
    "version": ("version_start", "version_end"),
    "timer": ("timer_start", "timer_end"),
    "auth_source": ("auth_start", "auth_source_success"),
    "auth": ("auth_start", "auth_success"),
    "auth_to_nav": ("auth_success", "nav_signal"),
    "nav_to_home": ("nav_signal", "home_enter"),
    "t1_to_home": ("app_t1", "home_enter"),
    "home_to_eligible": ("home_enter", "home_request_eligible"),
    "auth_to_home_eligible": ("auth_success", "home_request_eligible"),
    "prep": ("prep_start", "prep_end"),
    "initial_session": ("initial_session_start", "initial_session_end"),
    "take": ("home_take_start", "home_take_end"),
    "eligible_to_upper_release": ("home_request_eligible", "upper_release"),
    "upper_to_title": ("upper_release", "title_frame"),
    "upper_to_cover": ("upper_release", "cover_frame"),
    "taste_ready_to_presented": ("taste_ready", "taste_presented"),
    "taste_ready_to_adapter": ("taste_ready", "taste_adapter"),
}
C_ONLY = {"prep", "initial_session", "take"}
SIGNED = set()
PRIMARY = set()
for origin, start in [("t0", "t0"), ("t1", "app_t1"), ("home", "home_enter")]:
    for label, end in [
        ("title", "title_frame"), ("cover", "cover_frame"), ("upper_release", "upper_release"),
        ("taste_ready", "taste_ready"), ("taste_presented", "taste_presented"),
        ("taste_adapter", "taste_adapter"), ("feed_adapter", "feed_adapter"),
    ]:
        name = f"{origin}_to_{label}"
        INTERVALS[name] = (start, end)
        if label in ("title", "cover", "upper_release", "taste_ready", "taste_presented"):
            PRIMARY.add(name)
for section in ("popular", "feed", "taste"):
    INTERVALS[f"{section}_duration"] = (f"{section}_start", f"{section}_end")
for section in ("popular", "feed"):
    INTERVALS[f"auth_to_{section}"] = ("auth_success", f"{section}_start")
    INTERVALS[f"t1_to_{section}_ready"] = ("app_t1", f"{section}_end")
    INTERVALS[f"{section}_ready_to_upper"] = (f"{section}_end", "upper_release")
    INTERVALS[f"upper_to_{section}_adapter"] = ("upper_release", f"{section}_adapter")
    name = f"{section}_start_to_home"
    INTERVALS[name] = (f"{section}_start", "home_enter")
    SIGNED.add(name)
    for phase in ("precheck", "postcheck"):
        name = f"{section}_{phase}"
        INTERVALS[name] = (f"{name}_start", f"{name}_end")
        C_ONLY.add(name)
for section in ("taste", "feed"):
    INTERVALS[f"scroll_to_{section}_frame"] = ("scroll_start", f"{section}_frame")
    INTERVALS[f"t1_to_{section}_observed_frame"] = ("app_t1", f"{section}_frame")

COST_MARKERS = {
    "initial_session_blank", "initial_session_read_error", "prefetch_superseded", "prefetch_discard",
    "home_take_hit", "home_take_miss", "auth_failed",
}
for section in ("popular", "feed"):
    for suffix in ("reused", "reused_error", "reuse_inflight", "reuse_completed", "take_inflight", "take_completed", "fallback_session",
                   "fallback_cancelled", "session_mismatch", "session_read_error", "unused_cancelled",
                   "unused_completed", "unused_already_cancelled", "cancel"):
        COST_MARKERS.add(f"{section}_{suffix}")
COST_MARKERS.add("taste_cancel")
KEYS = ["stage", "block", "run", "condition", "arm", "status", "reason"]


def read(path):
    with path.open(encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle))


def write(path, fields, rows):
    with path.open("w", encoding="utf-8", newline="") as handle:
        output = csv.DictWriter(handle, fieldnames=fields, extrasaction="ignore")
        output.writeheader()
        for row in rows:
            output.writerow({key: round(value, 6) if isinstance(value, float) else value
                             for key, value in row.items()})


def clock_validation(events):
    """Return the method, bracket width in ms and any invalidity reason for this run only."""
    if events["clock_proc"]:
        keys = ["clock_before", "clock_proc", "clock_after"]
        method = "in_app_proc"
    else:
        # The per-process log is filtered by the runner. Both shell samples surround
        # a synchronous delivery on the same guest, after the measured frames.
        keys = ["clock_shell_before", "clock_sample", "clock_shell_after"]
        method = "shell_broadcast"
    if any(len(events[key]) != 1 for key in keys):
        return method, None, "missing_or_repeated_clock_probe"
    before, sample, after = (events[key][0] for key in keys)
    width = (after - before) / MS
    if before > after:
        return method, width, "clock_bracket_reversed"
    if method == "in_app_proc":
        verified = before <= sample + PROC_TICK and after >= sample
    else:
        if width > 100:
            return method, width, "clock_bracket_above_100ms"
        if len(events["clock_before"]) == 1 and sample < events["clock_before"][0]:
            return method, width, "clock_sample_before_startup_probe"
        verified = before <= sample <= after + PROC_TICK
    return method, width, "" if verified else "clock_domains_unverified"


def invalidation(row):
    """Unknown capture failures exclude the whole run. Known isolated markers exclude their intervals."""
    if row["status"] == "ok":
        return "", set()
    codes = [code.strip() for code in row["reason"].split(";") if code.strip()]
    missing = set()
    whole = []
    for code in codes:
        if code == "cover_cache":
            missing.add("cover_frame")
        elif code.startswith("missing:"):
            missing.update(code.removeprefix("missing:").split(","))
        elif code.startswith("missing_"):
            missing.add(code.removeprefix("missing_"))
        else:
            whole.append(code)
    # A missing identity/route/gate marker makes assigning a measured effect to its arm unsafe.
    # Endpoint-specific loss (e.g. an unsuccessful cache lookup) leaves unrelated intervals intact.
    protocol_markers = {"version_end", "timer_start", "timer_end", "auth_start", "auth_success",
                        "nav_signal", "home_enter", "home_request_eligible", "upper_release",
                        "popular_start", "popular_end", "feed_start", "feed_end", "taste_start",
                        "taste_end", "taste_ready", "prep_start", "prep_end", "home_take_hit"}
    for marker in sorted(missing):
        if marker.startswith("config_") or marker in protocol_markers:
            whole.append("unverified_path:" + marker)
    if not codes:
        whole.append("unspecified_capture_failure")
    return ";".join(whole), missing


def analyze_run(row, events):
    method, width, clock = clock_validation(events)
    clock_keys = ({"clock_before", "clock_proc", "clock_after"} if method == "in_app_proc"
                  else {"clock_shell_before", "clock_sample", "clock_shell_after"})
    global_error, blocked = invalidation(row)
    if blocked.intersection(clock_keys):
        clock = "clock_probe_invalid"
    launch_keys = ["t0", "app_t1", "clock_before"]
    if any(len(events[k]) != 1 or k in blocked for k in launch_keys):
        launch_order = "missing_or_invalid_origin"
    else:
        t0, t1, before = (events[key][0] for key in launch_keys)
        launch_order = "ordered" if t0 <= t1 <= before else "invalid_launch_order"
    values, issues = {}, {}
    visibility = {}
    for section in ("taste", "feed"):
        frames, scrolls = events[f"{section}_frame"], events["scroll_start"]
        if len(frames) != 1 or len(scrolls) != 1 or clock:
            visibility[section] = "unknown"
        elif frames[0] < scrolls[0]:
            visibility[section] = "before_scroll"
        elif frames[0] <= scrolls[0] + PROC_TICK:
            visibility[section] = "within_clock_quantization"
        else:
            visibility[section] = "after_scroll_command"

    for name, (start, end) in INTERVALS.items():
        if name in C_ONLY and row["arm"] != "C":
            continue
        reasons = []
        if global_error:
            reasons.append("run_invalid:" + global_error)
        required = {start, end}
        if start == "t0":
            required.add("app_t1")
            required.add("clock_before")
        for event in sorted(required):
            if event in blocked:
                reasons.append("capture_invalid:" + event)
            if len(events[event]) != 1:
                reasons.append(f"{event}_count={len(events[event])}")
        if start in ("t0", "scroll_start"):
            if clock:
                reasons.append(clock)
        if start == "t0" and launch_order != "ordered":
            reasons.append(launch_order)
        if start == "scroll_start" and visibility[end.split("_")[0]] != "after_scroll_command":
            reasons.append("post_scroll_not_confirmed")
        if end in ("title_frame", "cover_frame") and len(events[end]) == len(events["scroll_start"]) == 1:
            if not clock and events[end][0] >= events["scroll_start"][0]:
                reasons.append("initial_frame_before_scroll_not_confirmed")
        if len(events[start]) == len(events[end]) == 1:
            delta = events[end][0] - events[start][0]
            if delta < 0 and name not in SIGNED:
                reasons.append("out_of_order")
            if not reasons:
                values[name] = delta / MS
        if reasons:
            issues[name] = ";".join(reasons)
    details = {"clock": clock or "verified", "clock_method": method, "clock_bracket_ms": width,
               "t0_origin_order": launch_order, "taste_frame_scope": visibility["taste"],
               "feed_frame_scope": visibility["feed"], "fatal_capture_reason": global_error}
    return values, issues, details


def session(input_dir, out):
    runs = read(input_dir / "runs.csv")
    events = defaultdict(lambda: defaultdict(list))
    names = COST_MARKERS | {name for pair in INTERVALS.values() for name in pair}
    for event in read(input_dir / "events.csv"):
        name = event["name"]
        events[(event["stage"], int(event["run"]))][name].append(int(event["ns"]))
        names.add(name)
    names = sorted(names)
    out.mkdir(exist_ok=True, parents=True)
    metrics, counts, problems, results = [], [], [], {}
    groups = defaultdict(list)
    for row in runs:
        stage, run = row["stage"], int(row["run"])
        key = (stage, run)
        if key in results:
            raise ValueError(f"Duplicate run identifier {key}")
        if row["status"] not in ("ok", "invalid"):
            raise ValueError(f"Unknown status for {key}")
        ids = {field: row[field] for field in KEYS}
        trace = events[key]
        values, issues, details = analyze_run(row, trace)
        results[key] = values
        groups[(stage, row["condition"], row["arm"])].append(row)
        metrics.append({**ids, **details, **values})
        counts.append({**ids, **{name: len(trace[name]) for name in names}})
        for metric, reason in issues.items():
            problems.append({**ids, "metric": metric, "metric_reason": reason})
    if set(events) - set(results):
        raise ValueError("Events found without matching runs.csv rows")
    write(out / "individual-ms.csv", KEYS + ["clock", "clock_method", "clock_bracket_ms", "t0_origin_order", "taste_frame_scope", "feed_frame_scope", "fatal_capture_reason"] + list(INTERVALS), metrics)
    write(out / "event-counts.csv", KEYS + names, counts)
    write(out / "metric-exclusions.csv", KEYS + ["metric", "metric_reason"], problems)

    summary = []
    for condition, arms in ARMS.items():
        for arm in arms:
            rows = groups[("main", condition, arm)]
            for name in INTERVALS:
                if arm != "C" and name in C_ONLY:
                    continue
                values = [results[("main", int(row["run"]))][name] for row in rows
                          if name in results[("main", int(row["run"]))]]
                summary.append(dict(condition=condition, arm=arm, metric=name, n_attempted=len(rows),
                                    n_valid=len(values), median_ms=median(values) if values else None,
                                    min_ms=min(values) if values else None, max_ms=max(values) if values else None))
    write(out / "group-summary.csv", ["condition", "arm", "metric", "n_attempted", "n_valid",
                                      "median_ms", "min_ms", "max_ms"], summary)

    # A/A pairs are adjacent, same-arm attempts in each prespecified pair. Pool their four absolute differences.
    aa_blocks = defaultdict(list)
    for row in runs:
        if row["stage"] == "aa":
            aa_blocks[int(row["block"])].append(row)
    aa_pairs, scales = [], defaultdict(list)
    for block, pair in sorted(aa_blocks.items()):
        if len(pair) == 1:
            continue
        if len(pair) != 2:
            raise ValueError(f"Invalid A/A pair size in block {block}")
        first, second = sorted(pair, key=lambda row: int(row["run"]))
        a, b = int(first["run"]), int(second["run"])
        if b != a + 1 or (first["arm"], first["condition"]) != (second["arm"], second["condition"]):
            raise ValueError(f"Invalid A/A pairing {a}, {b}")
        for name in INTERVALS:
            left, right = results[("aa", a)].get(name), results[("aa", b)].get(name)
            if left is None or right is None:
                continue
            diff = round(right - left, 6)
            scales[name].append(abs(diff))
            aa_pairs.append(dict(pair=block, condition=first["condition"], arm=first["arm"],
                                 first_run=a, second_run=b, metric=name, second_minus_first_ms=diff,
                                 absolute_ms=abs(diff)))
    write(out / "aa-pairs.csv", ["pair", "condition", "arm", "first_run", "second_run", "metric",
                                 "second_minus_first_ms", "absolute_ms"], aa_pairs)
    write(out / "aa-scale.csv", ["metric", "valid_pairs", "max_abs_ms"],
          ({"metric": name, "valid_pairs": len(scales[name]), "max_abs_ms": max(scales[name], default=None)}
           for name in INTERVALS))

    pairs, comparisons = [], []
    for condition, arms in ARMS.items():
        for base, change in zip(arms, arms[1:]):
            sides = []
            for arm in [base, change]:
                by_block = {}
                for row in groups[("main", condition, arm)]:
                    block = int(row["block"])
                    if block in by_block:
                        raise ValueError(f"More than one arm {arm} attempt in block {condition}/{block}")
                    by_block[block] = int(row["run"])
                sides.append(by_block)
            for name in INTERVALS:
                if name in C_ONLY:
                    continue
                diffs = []
                for block in sorted(sides[0].keys() & sides[1].keys()):
                    a, b = sides[0][block], sides[1][block]
                    left, right = results[("main", a)].get(name), results[("main", b)].get(name)
                    diff = None if left is None or right is None else round(left - right, 6)
                    if diff is not None:
                        diffs.append(diff)
                    pairs.append(dict(condition=condition, comparison=base+change, block=block, base_run=a,
                                      changed_run=b, adjacent=int(abs(a-b)==1), metric=name,
                                      base_ms=left, changed_ms=right, base_minus_changed_ms=diff))
                aa = max(scales[name], default=None)
                mid = median(diffs) if diffs else None
                positive = sum(d > 0 for d in diffs)
                negative = sum(d < 0 for d in diffs)
                zero = len(diffs)-positive-negative
                if name not in PRIMARY:
                    decision = "descriptive_only"
                elif not diffs:
                    decision = "no_paired_data"
                elif len(diffs) != BLOCKS[condition] or len(scales[name]) != 4:
                    decision = "incomplete_pairs_or_aa"
                elif abs(mid) <= aa:
                    decision = "median_within_observed_aa_scale"
                elif positive == len(diffs):
                    decision = "all_blocks_lower_beyond_aa"
                elif negative == len(diffs):
                    decision = "all_blocks_higher_beyond_aa"
                else:
                    decision = "directions_mixed_or_tied"
                comparisons.append(dict(condition=condition, comparison=base+change, metric=name, paired_n=len(diffs),
                                        lower=positive, higher=negative, tied=zero,
                                        median_base_minus_changed_ms=mid, min_diff_ms=min(diffs, default=None),
                                        max_diff_ms=max(diffs, default=None), aa_n=len(scales[name]), aa_max_abs_ms=aa,
                                        decision=decision))
    write(out / "block-differences.csv", ["condition", "comparison", "block", "base_run", "changed_run", "adjacent",
                                          "metric", "base_ms", "changed_ms", "base_minus_changed_ms"], pairs)
    write(out / "comparisons.csv", ["condition", "comparison", "metric", "paired_n", "lower", "higher", "tied",
                                    "median_base_minus_changed_ms", "min_diff_ms", "max_diff_ms", "aa_n",
                                    "aa_max_abs_ms", "decision"], comparisons)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("session", type=Path)
    parser.add_argument("--out", type=Path)
    args = parser.parse_args()
    session(args.session, args.out or args.session / "analysis")
