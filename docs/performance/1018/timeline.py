"""Draw the prespecified first taste-delay block from one finished session.

Usage: python3 timeline.py SESSION [--warmup-diagnostic] [--out FIGURE.svg]
Reads runs.csv and events.csv. All times use the app's elapsedRealtimeNanos.
"""

import argparse
import csv
import math
from pathlib import Path
from xml.etree import ElementTree as ET


LANES = [
    ("인증", "auth_start", "auth_success"),
    ("Home 진입", None, "home_enter"),
    ("인기 작품 요청", "popular_start", "popular_end"),
    ("인기 피드 요청", "feed_start", "feed_end"),
    ("취향 추천 요청", "taste_start", "taste_end"),
    ("상단 데이터 공개", None, "upper_release"),
    ("첫 제목 프레임", None, "title_frame"),
    ("첫 표지 프레임", None, "cover_frame"),
]
DESIGNS = {
    "A": ("A′", "Home에서 요청 시작 · 세 응답 후 상단 공개"),
    "B": ("B", "Home에서 요청 시작 · 상단 두 응답 후 공개"),
    "C": ("C", "인증 성공 직후 상단 요청 시작 · 상단 두 응답 후 공개"),
}


def read_rows(path):
    with path.open(newline="") as stream:
        return list(csv.DictReader(stream))


def read_block(folder, diagnostic):
    runfile = folder / "runs.csv"
    if not runfile.is_file() or not (folder / "events.csv").is_file():
        raise ValueError("runs.csv 또는 events.csv 대기 중")
    runs = read_rows(runfile)
    if diagnostic:
        block = [r for r in runs if (r["stage"], r["run"], r["condition"], r["arm"]) == ("warmup", "3", "normal", "C")]
        if len(block) != 1:
            raise ValueError("정상 조건 C 예열 3회차 기록 필요")
    else:
        main = [row for row in runs if row["stage"] == "main"]
        if sorted(int(row["run"]) for row in main) != list(range(1, 37)):
            raise ValueError("계획한 본 측정 36회 기록 미완료")
        block = [row for row in main if row["block"] == "2" and row["condition"] == "taste"]
        if sorted(row["arm"] for row in block) != sorted(DESIGNS):
            raise ValueError("취향 지연 블록 2의 A′·B·C 기록 미완료")
    if any(row["status"] != "ok" for row in block):
        raise ValueError("선택한 실행에 유효하지 않은 기록 포함")

    events = read_rows(folder / "events.csv")
    records = {}
    for row in block:
        stamps = {}
        wanted = {"app_t1"} | {key for _, start, end in LANES for key in (start, end) if key}
        for event in events:
            if event["stage"] != row["stage"] or event["run"] != row["run"] or event["name"] not in wanted:
                continue
            name = event["name"]
            if name in stamps:
                raise ValueError(f"실행 {row['run']}에서 {name} 중복")
            stamps[name] = int(event["ns"])
        if stamps.keys() != wanted:
            raise ValueError(f"실행 {row['run']} 이벤트 누락")
        times = {key: (value - stamps["app_t1"]) / 1e6 for key, value in stamps.items()}
        if min(times.values()) < 0 or any(times[start] > times[end] for _, start, end in LANES if start):
            raise ValueError(f"실행 {row['run']}의 시간 순서 오류")
        records[row["arm"]] = (row["run"], times)
    return records


def element(parent, tag, **attrs):
    return ET.SubElement(parent, tag, {key.replace("_", "-"): str(value) for key, value in attrs.items()})


def draw(records, path, diagnostic):
    left, right = 168, 700
    ink, blue, rust, faint = "#16283c", "#17698f", "#a24528", "#dce4e8"
    maximum = max(max(times.values()) for _, times in records.values())
    base = 10 ** math.floor(math.log10(maximum / 6))
    step = next(n * base for n in (1, 2, 2.5, 5, 10) if n * base >= maximum / 6)
    ticks = [i * step for i in range(math.ceil(maximum / step) + 1)]

    def plot_x(ms):
        return round(left + (right - left) * ms / ticks[-1], 2)

    height = 181 + 257 * len(records)
    title = "예열 진단 · C 단일 실행" if diagnostic else "취향 추천 지연 시 Home 첫 콘텐츠 표시"
    description = ("예열 3회차 · 정상 조건 · 관측한 실행 순서와 시각만 표시"
                   if diagnostic else "본 측정 블록 2 · 취향 추천 1,500 ms 설정 · 비교군별 1회")
    svg = ET.Element("svg", xmlns="http://www.w3.org/2000/svg", viewBox=f"0 0 910 {height}",
                     width="910", height=str(height), role="img", attrib={"aria-labelledby": "title desc"})
    element(svg, "title", id="title").text = title
    element(svg, "desc", id="desc").text = description + ". 각 패널은 T1을 원점으로 한다. 오른쪽 열은 마커 시각(ms)이다."
    group = element(svg, "g", font_family="Apple SD Gothic Neo, Noto Sans CJK KR, sans-serif", fill=ink)

    def label(x, y, value, size=13, **attrs):
        element(group, "text", x=x, y=y, font_size=size, **attrs).text = str(value)

    element(group, "rect", x=0, y=0, width=910, height=height, fill="white")
    label(22, 42, title, 28, font_weight="bold")
    label(22, 70, description + " · Application 초기화 기준(T1)에서 경과한 시간", 14)
    element(group, "rect", x=22, y=91, width=30, height=7, rx=3, fill=blue)
    label(60, 99, "작업 시작–완료")
    element(group, "circle", cx=213, cy=95, r=4, fill=rust)
    label(226, 99, "이벤트 발생")
    label(882, 99, "모든 축과 표 값의 단위는 ms", text_anchor="end")

    for panel, arm in enumerate(sorted(records)):
        run, times = records[arm]
        letter, design = DESIGNS[arm]
        top = 132 + panel * 257
        element(group, "line", x1=22, x2=888, y1=top-15, y2=top-15, stroke=faint)
        label(22, top+8, letter, 20, font_weight="bold")
        label(68, top+7, design, 15, font_weight="bold")
        phase = "예열" if diagnostic else "본 측정"
        label(882, top+7, f"{phase} {run}회차", text_anchor="end")
        label(882, top+30, "T1 기준 시각 (ms)", 12, text_anchor="end")
        for tick in ticks:
            x = plot_x(tick)
            element(group, "line", x1=x, x2=x, y1=top+36, y2=top+225, stroke=faint)
            label(x, top+30, f"{tick:,.0f}", 12, text_anchor="middle")
        for lane, (title, start, end) in enumerate(LANES):
            y = top + 48 + lane * 24
            label(22, y+4, title)
            if start:
                a, b = plot_x(times[start]), plot_x(times[end])
                element(group, "rect", x=a, y=y-4, width=max(1, b-a), height=8, fill=blue, rx=3)
                value = f"{times[start]:,.1f} → {times[end]:,.1f}"
            else:
                element(group, "circle", cx=plot_x(times[end]), cy=y, r=4.5, fill=rust)
                value = f"{times[end]:,.1f}"
            label(882, y+4, value, text_anchor="end")

    label(22, height-38, "요청 구간은 고정 DTO를 반환하는 Repository 호출을 나타낸다.", 13)
    label(22, height-15, "제목과 표지 시각은 화면에 보이는 대상 View의 frame-commit callback을 기록한 값이다.", 13)
    ET.indent(svg)
    ET.ElementTree(svg).write(path, encoding="utf-8", xml_declaration=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("session", type=Path)
    parser.add_argument("--out", type=Path)
    parser.add_argument("--warmup-diagnostic", action="store_true", help="draw only normal C warm-up 3")
    args = parser.parse_args()
    try:
        rows = read_block(args.session, args.warmup_diagnostic)
    except ValueError as error:
        print(f"그림 생성 보류. {error}")
    else:
        filename = "warmup-timeline.svg" if args.warmup_diagnostic else "timeline.svg"
        output = args.out or args.session / filename
        draw(rows, output, args.warmup_diagnostic)
        print(output)
