"""v3 plan page: palette, the pages to record, the 28-clock wall map, the store set. Real app shots only (build/shots).

    python build.py     -> pages.html + img/
"""
import html, os
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
SHOTS = os.path.abspath(os.path.join(HERE, "..", "..", "..", "app", "standby", "build", "shots"))
V2IMG = os.path.join(HERE, "..", "v2", "img")
IMG = os.path.join(HERE, "img")
os.makedirs(IMG, exist_ok=True)
C, H = "iphone/clock/", "iphone/home/"

PAL = [("크림", "#F4EEE3", "바탕 · 종이 테마 · 밝은 판"), ("살구", "#FDC179", "디지털(운영자 설정) · 무드등"), ("코랄", "#FF6F59", "강조 글자 · 스티커 · 달력 머리"),
       ("하늘", "#3D8BD8", "큰 숫자 아날로그 · 하늘 테마"), ("세이지", "#8AA258", "모듈 · 액정"), ("얼음", "#CFDADA", "입체 시계 · 라디오 테마"),
       ("남색", "#1B2238", "검정 대신 쓰는 어두운 바탕")]
HEX = {n: h for n, h, _ in PAL}

# the wall: 4 x 7 = the app's 28 faces, each once. (face, shot, colour, liked?, note)
L, E = "liked", "edge"
WALL = [
    ("가는 선", C + "thin-day-bar-land.png", "살구", "", ""), ("아날로그", C + "analog-day-bar-land.png", "남색", L, ""), ("달력과 시계", C + "calendar-day-bar-land.png", "코랄", "", ""), ("한글 시계", C + "hangul-day-bar-land.png", "살구", E, "가장자리"),
    ("벽시계", C + "wall-day-bar-land.png", "크림", "", ""), ("큰 숫자 아날로그", H + "big-analog-day-bar-land.png", "하늘", L, ""), ("모듈", H + "modular-day-bar-land.png", "세이지", L, ""), ("하루 막대", C + "day_bar-day-bar-land.png", "하늘", "", ""),
    ("입체 시계", C + "relief-ice-bar-land.png", "얼음", "", ""), ("디지털", os.path.join(V2IMG, "f_digital.jpg"), "살구", L, "운영자 설정"), ("사진 위 유리", H + "glass-photo-day-bar-land.png", "크림", L, "사진"), ("색 블록", C + "color_block-day-bar-land.png", "코랄", "", ""),
    ("세계", C + "world-day-bar-land.png", "남색", "", ""), ("흐려지는 숫자", H + "fade-day-bar-land.png", "크림", L, ""), ("입체 네모", C + "relief-square-ice-bar-land.png", "얼음", L, ""), ("LED", C + "led-day-bar-land.png", "코랄", "", ""),
    ("전광판", C + "dot_matrix-day-bar-land.png", "살구", "", ""), ("스티커", C + "sticker-day-bar-land.png", "크림", L, ""), ("플립", C + "flip-day-bar-land.png", "남색", L, ""), ("테두리 초", C + "rim-day-bar-land.png", "하늘", "", ""),
    ("책상", C + "desk-day-bar-land.png", "남색", "", ""), ("시·분 나눔", C + "split-day-bar-land.png", "살구", L, ""), ("액정", C + "lcd-day-bar-land.png", "세이지", L, ""), ("입체 디지털", C + "relief-digital-ice-bar-land.png", "얼음", "", ""),
    ("파스텔", C + "solar-day-bar-land.png", "하늘", E, "가장자리"), ("사진 위 시간", C + "photos_time-day-bar-land.png", "크림", "", "사진"), ("풍선", "clock/float-day-bar-land.png", "살구", "", ""), ("공 숫자", C + "balls-day-bar-land.png", "코랄", E, "가장자리"),
]

OK, CHK = "설정만으로 됨 (오늘 같은 방식으로 녹화함)", "에뮬레이터에서 확인 필요"
# pages to record, in swipe order: (name, shot, layout, cards, theme / colour, palette colour, feasibility)
PAGES = [
    ("한눈에", "iphone/store/s03-big2-clock-agenda-weather-bar-land.png", "큰 칸 + 작은 칸 2", "시계(디지털) · 오늘 일정 · 날씨", "기본 테마, 배경 '남색빛'", "살구", OK),
    ("종이 책상", "daypaper/store/l03-three-calendar-music-weather-paper-bar-land.png", "세 칸", "달력(큰 날짜) · 미디어 · 날씨", "종이 테마", "크림", "달력·날씨는 됨. 미디어 카드는 " + CHK + " (재생 중인 음악이 있어야 함)"),
    ("하늘 네 칸", "sky/store/s09-four-sky-bar-land.png", "네 칸", "시계(아날로그) · 날씨 · 오늘 일정 · D-day", "하늘 테마", "하늘", OK),
    ("추억", "daypaper/store/s07-two-memories-flip-bar-land.png", "두 칸", "추억(N년 전 오늘) · 시계(플립)", "종이 테마", "크림", OK),
    ("무드등", "moodlight/store/s13-two2-moodlight-bar-land.png", "작은 칸 2 + 큰 칸", "날씨 · D-day · 시계(아날로그)", "무드등 테마", "살구", OK),
    ("라디오", "radio/store/l07-three-music-radio-bar-land.png", "세 칸", "미디어 · 시계(플립) · 오늘 일정", "라디오 테마", "얼음", "미디어 카드는 " + CHK + " — 안 되면 배터리 카드로 바꿈"),
    ("입체 시계와 날씨", "sky/store/l05-big2-relief-weather-dday-bar-land.png", "큰 칸 + 작은 칸 2", "시계(입체) · 날씨 · D-day", "하늘 테마", "얼음", OK),
    ("집중", "iphone/store/l04-two2-timer-sleep-calendar-bar-land.png", "작은 칸 2 + 큰 칸", "집중 타이머 · 수면 소리 · 달력", "기본 테마, 강조색 세이지", "세이지", OK),
    ("알림", "iphone/store/s14-four-notif-bar-land.png", "네 칸", "시계 · 알림 · 날씨 · 집중 타이머", "기본 테마, 배경 '남색빛'", "남색", "알림 카드는 " + CHK + " (테스트 알림 + 알림 읽기 허용)"),
    ("아침 준비", "iphone/store/s16-four-alarm-apps-bar-land.png", "네 칸", "시계(LED) · 알람 · 앱 바로가기 · 추억", "기본 테마, 강조색 코랄", "코랄", "알람·앱 바로가기는 " + CHK + " (오늘 알람 넣기는 실패)"),
]

STORE = [
    ("1", "충전기에 꽂으면, 탁상시계", [os.path.join(V2IMG, "f_digital.jpg")], "디지털 (운영자 설정) · 받침 위", "살구"),
    ("2", "시계만 28가지", ["__wall__"], "시계 벽 4×7 — 28종 전부, 중복 없음 (대표 이미지·표지 B 와 같은 그림)", "전부"),
    ("3", "내 사진 위에 유리 시계", [H + "glass-photo-day-bar-land.png"], "사진 위 유리 시계", "크림"),
    ("4", "시계 옆에 날씨 · 일정 · 음악", ["daypaper/store/l03-three-calendar-music-weather-paper-bar-land.png"], "'종이 책상' 페이지", "크림"),
    ("5", "오늘이 한눈에", [H + "modular-day-bar-land.png", H + "calendar-bigdate-board-fold-cover-land.png"], "모듈 + 달력 카드 '큰 날짜'", "세이지"),
    ("6", "테마 7가지, 직접 꾸미기까지", ["sky/store/s09-four-sky-bar-land.png", "daypaper/store/s07-two-memories-flip-bar-land.png", "radio/store/l07-three-music-radio-bar-land.png", "moodlight/store/s13-two2-moodlight-bar-land.png"], "하늘 네 칸 · 추억 · 라디오 · 무드등 — 네 장 모두 다른 카드", "하늘 · 크림 · 얼음 · 살구"),
    ("7", "불을 끄면, 화면도 어둡게", ["iphone/store/s11-two-night-sleep-bar-land.png"], "밤 화면 + 수면 소리", "남색"),
    ("8", "가로 · 세로 · 폴드 · 플립", [H + "big-analog-day-bar-port.png", C + "relief-square-ice-fold-inner.png", H + "fade-day-flip-cover.png"], "세로 = 큰 숫자 아날로그 · 폴드 = 입체 네모 · 플립 = 흐려지는 숫자", "하늘 · 얼음 · 크림"),
]

# the ten clocks of the 2-6 s beat, in order: no colour twice in a row
BEAT = [("디지털", "살구"), ("큰 숫자 아날로그", "하늘"), ("모듈", "세이지"), ("흐려지는 숫자", "크림"), ("사진 위 유리", "크림"), ("입체 네모", "얼음"), ("스티커", "코랄"), ("플립", "남색"), ("시·분 나눔", "살구"), ("액정", "세이지")]

_names: dict = {}


def img(src: str, w: int = 720) -> str:
    """Copy a shot into img/ (shrunk) and return its relative path."""
    full = src if os.path.isabs(src) or src.startswith(HERE) else os.path.join(SHOTS, src)
    full = os.path.normpath(full)
    if full not in _names:
        name = "s%02d.jpg" % len(_names)
        im = Image.open(full).convert("RGB")
        im.thumbnail((w, w), Image.LANCZOS)
        im.save(os.path.join(IMG, name), quality=85)
        _names[full] = "img/" + name
    return _names[full]


def chip(c: str) -> str:
    return "".join(f'<span class="chip"><i style="background:{HEX[x.strip()]}"></i>{x.strip()}</span>' for x in c.split("·")) if c != "전부" else '<span class="chip">팔레트 전부</span>'


def main() -> None:
    e = html.escape
    o = [open(os.path.join(HERE, "head.part.html"), encoding="utf-8").read()]
    # 1 palette
    o.append('<h2 id="pal"><small>01</small>팔레트</h2><p>크림 바탕 위에 여섯 색. 시계·페이지마다 한 색을 주고, 이어지는 두 화면이 같은 색이 되지 않게 순서를 잡는다. 검정 바탕은 남색으로 바꾼다.</p><div class="pal">')
    for n, h, use in PAL:
        o.append(f'<div class="sw"><i style="background:{h}"></i><b>{n}</b><span>{h}</span><em>{e(use)}</em></div>')
    o.append('</div><div class="note"><b>색을 바꾸는 방법 (코드 수정 없음, 설정 값):</b> 시계마다 글자색·배경색(<code>styles.색</code>, <code>background</code>, <code>bgColor</code>), 페이지마다 강조색(<code>boards.accent</code>), 테마 7가지(<code>theme</code>), 페이지 배경 9가지(<code>boardBg</code>: 남색빛·호박빛·오로라·색 직접 고르기 등). 오늘 디지털 글꼴·색을 이 방식으로 넣어 녹화했다. '
             '<b>아직 확인 못 한 것:</b> 디지털이 아닌 시계(플립·아날로그·세계 등)의 검정 바탕이 배경색 설정을 따르는지 — 내일 녹화 전에 28종을 한 장으로 뽑아 색부터 보여 드린다.</div>')
    # beat order
    o.append('<h3>2~6초 시계 10종의 색 순서</h3><div class="beat">' + "".join(f'<span><i style="background:{HEX[c]}"></i>{e(n)}</span>' for n, c in BEAT) + "</div>")
    # 2 pages
    o.append('<h2 id="pg"><small>02</small>녹화할 페이지 10개</h2><p>넘기는 순서대로. 카드 조합·테마·색이 페이지마다 다르다. 그림은 앱이 같은 구성으로 그린 실제 화면(스크린샷 테스트)이고, 녹화 때는 9:41·오늘 날짜·실제 날씨로 다시 찍힌다.</p><div class="grid2">')
    for i, (name, shot, layout, cards, theme, col, feas) in enumerate(PAGES, 1):
        cls = "ok" if feas == OK else "chk"
        o.append(f'<div class="card"><img src="{img(shot)}" alt=""><div class="t"><b>{i}. {e(name)}</b>{chip(col)}</div>'
                 f'<div class="d">{e(layout)} — {e(cards)}<br>{e(theme)}</div><div class="f {cls}">{e(feas)}</div></div>')
    o.append('</div><div class="note"><b>카드 가짓수:</b> 시계 · 날씨 · 오늘 일정 · 달력 · D-day · 집중 타이머 · 수면 소리 · 추억 · 미디어 · 알림 · 알람 · 앱 바로가기 = 12종 (배터리는 미디어가 안 될 때 대신). 오늘 릴스는 4페이지에 7종이었다.</div>')
    # 3 wall
    o.append('<h2 id="wall"><small>03</small>7초 시계 벽 — 4 × 7 = 28종, 중복 없음</h2><p>"시계만 28가지"라는 글자와 타일 수가 똑같다. 코랄 테두리 = 운영자가 고른 11종(가운데 두 줄과 그 위). 회색 점선 = 파스텔·공 숫자·한글(모서리).</p><div class="wall" id="wallgrid">')
    for name, shot, col, kind, note in WALL:
        o.append(f'<div class="tile {kind}"><img src="{img(shot, 520)}" alt=""><div class="n"><i style="background:{HEX[col]}"></i>{e(name)}</div></div>')
    o.append('</div><div class="note">지금 그림의 검정 바탕 타일(아날로그·플립·세계·가는 선·LED·전광판·책상 등)은 녹화 때 남색 바탕이나 색 판으로 바꾸는 것이 목표다 — 위 "아직 확인 못 한 것" 참고. 안 바뀌는 시계가 있으면 그 시계는 바깥 줄로 옮긴다. 대표 이미지와 표지 B 도 이 28종 벽으로 다시 만든다.</div>')
    # 4 store
    o.append('<h2 id="st"><small>04</small>스토어 스크린샷 8장</h2><p>장마다 다른 페이지·시계. 같은 화면이 두 번 나오지 않는다.</p><div class="scroll"><table><tr><th>#</th><th>문구</th><th>화면</th><th>무엇</th><th>색</th></tr>')
    for n, cap, shots, what, col in STORE:
        pics = "".join('<span class="mini">시계 벽 (03)</span>' if s == "__wall__" else f'<img class="th" src="{img(s)}" alt="">' for s in shots)
        o.append(f"<tr><td>{n}</td><td><b>{e(cap)}</b></td><td>{pics}</td><td>{e(what)}</td><td>{chip(col)}</td></tr>")
    o.append("</table></div>")
    o.append('<h2 id="nx"><small>05</small>승인되면 내일 할 일</h2><ol><li>28종 색 확인용 한 장을 먼저 뽑아 보여 드림 (검정 → 남색이 되는지).</li><li>미디어·알림·알람·앱 바로가기 카드가 에뮬레이터에서 채워지는지 확인. 안 되는 카드는 배터리 등으로 바꾸고 알려 드림.</li>'
             '<li>밤 화면이 오늘은 에뮬레이터에서 안 켜졌다 — 원인을 먼저 찾고, 안 되면 지금처럼 앱 자체 렌더 샷을 쓴다.</li><li>페이지 10개 · 시계 28종 녹화 → 릴스 · 스토어 8장 · 대표 이미지/표지 B 다시.</li></ol></div></body></html>')
    open(os.path.join(HERE, "pages.html"), "w", encoding="utf-8", newline="\n").write("\n".join(o))
    print("pages.html", len(_names), "images", sum(os.path.getsize(os.path.join(IMG, f)) for f in os.listdir(IMG)) // 1024, "KB")


if __name__ == "__main__":
    main()
