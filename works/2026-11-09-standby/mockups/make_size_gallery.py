"""Builds mockups/size-gallery.html: every new face at every card size / screen, from the screenshot tests' PNGs.

Run after the screenshot tests: python mockups/make_size_gallery.py
"""
from __future__ import annotations

import base64
import io
from datetime import datetime
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SHOTS = ROOT / "app/standby/build/shots/iphone/home"
OUT = ROOT / "mockups/size-gallery.html"

FACES = [
    ("modular", "모듈"),
    ("fade", "흐려지는 숫자"),
    ("big-analog", "큰 숫자 아날로그"),
    ("glass-photo", "사진 위 유리 시계"),
]
# (suffix, label, group)
SCREENS = [
    ("day-bar-land", "일반 폰 · 가로", "전체 화면"),
    ("day-bar-port", "일반 폰 · 세로", "전체 화면"),
    ("day-fold-cover-land", "폴드 바깥 · 가로", "전체 화면"),
    ("day-fold-cover-port", "폴드 바깥 · 세로", "전체 화면"),
    ("day-fold-inner", "폴드 안쪽 · 가로", "전체 화면"),
    ("day-fold-inner-port", "폴드 안쪽 · 세로", "전체 화면"),
    ("day-flip-cover", "플립 바깥 화면", "전체 화면"),
    ("day-flip-small", "플립 작은 화면", "전체 화면"),
    ("slots-small", "작은 카드들", "카드 크기"),
    ("slots-mid", "중간 카드들", "카드 크기"),
    ("slots-big-a", "큰 카드 A", "카드 크기"),
    ("slots-big-b", "큰 카드 B", "카드 크기"),
    ("night-fold-cover-land", "밤 · 전체 화면", "밤"),
    ("slots-small-night", "밤 · 작은 카드", "밤"),
    ("slots-mid-night", "밤 · 중간 카드", "밤"),
    ("own-m", "시안 비율 20:9 · 자기 판", "시안과 같은 비율 · 배경 투명"),
    ("dark-m", "배경 투명 · 어두운 보드", "시안과 같은 비율 · 배경 투명"),
    ("paper-m", "배경 투명 · 종이 테마", "시안과 같은 비율 · 배경 투명"),
    ("night-m", "밤 (빨강)", "시안과 같은 비율 · 배경 투명"),
    ("rim-m", "테두리 빛 색 바꿈 (유리)", "시안과 같은 비율 · 배경 투명"),
    ("slots-mid-clear", "배경 투명 · 중간 카드", "시안과 같은 비율 · 배경 투명"),
]
CALENDAR = [
    ("calendar-bigdate-small", "작은 카드"), ("calendar-bigdate-mid", "중간 카드"),
    ("calendar-bigdate-big-a", "큰 카드 A"), ("calendar-bigdate-big-b", "큰 카드 B"),
    ("calendar-bigdate-six-weeks", "6주인 달"), ("calendar-bigdate-arrows-fold-cover-land", "누르면 나오는 화살표"),
    ("calendar-bigdate-small-night", "밤 · 작은 카드"), ("calendar-bigdate-mid-night", "밤 · 중간 카드"),
    ("calendar-own-m", "종이 바탕 (선택)"), ("calendar-dark-m", "카드 배경 · 어두운 보드"), ("calendar-paper-m", "카드 배경 · 종이 테마"),
    ("calendar-night-m", "밤 (빨강)"), ("calendar-accent-m", "강조 색 바꿈 (초록)"),
]


def img(path: Path, width: int = 900) -> str | None:
    if not path.is_file():
        return None
    try:
        im = Image.open(path).convert("RGB")
    except OSError:   # a screenshot run is rewriting it right now
        return None
    if im.width > width:
        im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
    buf = io.BytesIO()
    im.save(buf, "JPEG", quality=82, optimize=True)
    return "data:image/jpeg;base64," + base64.b64encode(buf.getvalue()).decode()


def fig(src: str, label: str) -> str:
    return f'<figure><img src="{src}" alt="{label}" loading="lazy"><figcaption>{label}</figcaption></figure>'


def main() -> None:
    parts: list[str] = []
    nav: list[str] = []
    for key, name in FACES:
        groups: dict[str, list[str]] = {}
        for suf, label, group in SCREENS:
            src = img(SHOTS / f"{key}-{suf}.png")
            if src:
                groups.setdefault(group, []).append(fig(src, label))
        if not groups:
            continue
        nav.append(f'<a href="#{key}">{name}</a>')
        body = "".join(f'<h3>{g}</h3><div class="grid {"cards" if g == "카드 크기" else "wide"}">{"".join(f)}</div>' for g, f in groups.items())
        parts.append(f'<section id="{key}"><h2>{name}</h2>{body}</section>')
    cal = [fig(src, label) for k, label in CALENDAR if (src := img(SHOTS / f"{k}.png"))]
    if cal:
        nav.append('<a href="#calendar">달력 카드 · 큰 날짜</a>')
        parts.append(f'<section id="calendar"><h2>달력 카드 — 스타일 \'큰 날짜\'</h2><p class="note">시계가 아니라 달력 카드 안의 스타일이에요. 카드를 누르면 좌우 화살표로 기본 ↔ 큰 날짜를 바꿔요.</p><div class="grid cards">{"".join(cal)}</div></section>')
    stamp = datetime.now().strftime("%m-%d %H:%M")
    html = f"""<title>스탠드 스크린 새 시계 크기별</title>
<meta name="claude:viewport-fit-sides" content="cover">
<link href="https://fonts.googleapis.com/css2?family=IBM+Plex+Sans+KR:wght@400;600;700&display=swap" rel="stylesheet">
<style>
:root{{--bg:#F4EEE3;--fg:#1B2238;--muted:#5d6273;--card:#FFFCF6;--line:#e4dccd;--acc:#BC3319}}
@media (prefers-color-scheme: dark){{:root:not([data-theme="light"]){{--bg:#14161f;--fg:#ecebe6;--muted:#a3a6b2;--card:#1d2030;--line:#2c3042;--acc:#ff8a73;color-scheme:dark}}}}
:root[data-theme="dark"]{{--bg:#14161f;--fg:#ecebe6;--muted:#a3a6b2;--card:#1d2030;--line:#2c3042;--acc:#ff8a73;color-scheme:dark}}
body{{background:var(--bg);color:var(--fg);font-family:"IBM Plex Sans KR",system-ui,sans-serif;line-height:1.55}}
.w{{max-width:1200px;margin:0 auto;padding-block:24px 64px;padding-left:max(16px,env(safe-area-inset-left,0px));padding-right:max(16px,env(safe-area-inset-right,0px))}}
h1{{font-size:1.45rem;margin:0}} h2{{font-size:1.2rem;margin:36px 0 4px}} h3{{font-size:.85rem;color:var(--muted);margin:16px 0 8px;letter-spacing:.04em}}
.lead,.note{{color:var(--muted);margin:6px 0 0;max-width:70ch}}
nav{{display:flex;flex-wrap:wrap;gap:8px;margin-top:14px;position:sticky;top:env(safe-area-inset-top,0px);background:var(--bg);padding-block:8px;z-index:3}}
nav a{{color:var(--fg);text-decoration:none;border:1px solid var(--line);background:var(--card);border-radius:999px;padding:5px 12px;font-size:.88rem}}
body::before{{content:"";position:fixed;inset:0 0 auto;height:env(safe-area-inset-top,0px);z-index:10;background:var(--bg)}}
.grid{{display:grid;gap:12px}} .wide{{grid-template-columns:repeat(auto-fill,minmax(300px,1fr))}} .cards{{grid-template-columns:repeat(auto-fill,minmax(360px,1fr))}}
@media (max-width:420px){{.wide,.cards{{grid-template-columns:1fr}}}}
figure{{margin:0;background:var(--card);border:1px solid var(--line);border-radius:14px;padding:8px;display:flex;flex-direction:column;gap:6px;min-width:0}}
figure img{{width:100%;max-width:100%;height:auto;border-radius:8px;display:block}}
figcaption{{font-size:.8rem;color:var(--muted)}}
</style>
<div class="w">
<h1>스탠드 스크린 — 새 시계 크기·비율별</h1>
<p class="lead">앱의 스크린샷 테스트가 실제로 그린 화면이에요(시안이 아니라 앱 코드 결과). 기기별 전체 화면, 보드 카드 크기별, 밤 모드를 모았어요. 갱신 {stamp}.</p>
<nav>{"".join(nav)}</nav>
{"".join(parts)}
</div>"""
    OUT.write_text(html, encoding="utf-8")
    print(OUT, len(html))


if __name__ == "__main__":
    main()
