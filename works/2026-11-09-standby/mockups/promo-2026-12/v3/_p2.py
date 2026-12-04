import io
p = io.open("draft.py", encoding="utf-8").read()


def rep(a, b):
    global p
    assert a in p, a[:70]
    p = p.replace(a, b)


# card pictures: the app's own single-card shots, cut to the card
rep("def ph(k: str, w: float, style: str = \"\") -> str:", '''CARDS = [("weather", "날씨"), ("agenda", "오늘 일정"), ("calendar", "달력"), ("dday", "D-day"), ("timer", "집중 타이머"),
         ("sleep", "수면 소리"), ("memories", "추억"), ("music", "음악"), ("notif", "알림"), ("alarm", "알람")]


def card(n: str) -> str:
    out = os.path.join(I, f"card_{n}.jpg")
    if not os.path.exists(out):
        a = Image.open(os.path.join(SHOTS, "iphone", "board", f"card-{n}-M-fold-cover-land.png")).convert("RGB").crop((48, 52, 734, 892))
        a.thumbnail((520, 640), Image.LANCZOS); a.save(out, quality=88)
    return f"draft/i/card_{n}.jpg"


def ph(k: str, w: float, style: str = "") -> str:''')
rep('"pg_radio": "radio/store/l07-three-music-radio-bar-land.png",', '"pg_radio": "radio/store/l07-three-music-radio-bar-land.png", "ly_two": "iphone/store/s02-two-analog-weather-bar-land.png", '
    '"ly_big2": "iphone/store/s03-big2-clock-agenda-weather-bar-land.png", "ly_three": "iphone/store/l01-three-round-music-calendar-bar-land.png", '
    '"ly_four": "iphone/store/s05-four-weather-calendar-timer-apps-bar-land.png", "ly_two2": "iphone/store/s04-two2-dday-timer-music-bar-land.png",')
a = p.index("    frames = ["); b = p.index("    for f, cap in frames:")
p = p[:a] + '''    cards = '<div style="position:absolute;left:9cqw;right:9cqw;top:16.6cqw;display:grid;grid-template-columns:repeat(5,1fr);gap:1.5cqw 2.2cqw">' + \\
            "".join(f'<div style="text-align:center"><img src="{card(n)}" alt="" style="display:block;width:100%;border-radius:1.5cqw;box-shadow:0 .6cqw 1.6cqw rgba(27,34,56,.28)">'
                    f'<div style="font-size:1.45cqw;font-weight:700;margin-top:.35cqw">{ko}</div></div>' for n, ko in CARDS) + "</div>"
    lays = '<div style="position:absolute;left:6cqw;right:6cqw;top:17.4cqw;display:grid;grid-template-columns:repeat(3,1fr);gap:2.6cqw 2.4cqw">' + \\
           "".join(ph(k, 27, "position:relative;width:auto") for k in ["big", "ly_two", "ly_big2", "ly_two2", "ly_three", "ly_four"]) + "</div>"
    frames = [
        (shot(1, "충전기에 꽂으면, <em>탁상시계</em>", "폰을 세워 두기만 하면 저절로 켜져요", rig("digital", 62, "top:18.6cqw", "cx")), "디지털"),
        (shot(2, "시계만 <em>28가지</em>", "플립 · 입체 · 액정 · 사진 위 유리 숫자", grid2), "열두 칸 모두 다른 시계"),
        (shot(3, "카드로 채우는 <em>내 화면</em>", "날씨 · 일정 · 달력 · 타이머 · 수면 소리 · 추억 · 음악 · 알림", cards), "카드 소개 — 앱이 그린 실제 카드 10장 (새로 넣음)"),
        (shot(4, "시계 옆에 <em>날씨 · 일정 · 음악</em>", "필요한 카드만 골라 한 화면에", rig("pg_paper", 62, "top:18.6cqw", "cx")), "종이 테마 — 달력 · 음악 · 날씨"),
        (shot(5, "페이지 모양을 <em>마음대로</em>", "한 칸부터 네 칸까지 · 카드 자리도 내 맘대로", lays), "칸 나누기 여섯 가지 (새로 넣음)"),
        (shot(6, "테마 7가지, <em>직접 꾸미기까지</em>", "종이 · 라디오 · 무드등 · 하늘", grid6), "하늘 · 종이 · 라디오 · 무드등 — 카드도 다 다름"),
        (shot(7, "불을 끄면, <em>화면도 어둡게</em>", "빗소리 · 파도 · 장작불 · 백색소음과 함께", rig("pg_night", 62, "top:18.6cqw", "cx"), dusk=True), "밤 화면 + 수면 소리"),
        (shot(8, "가로 · 세로 · <em>폴드 · 플립</em>", "화면 모양에 맞춰 다시 그려요", rig("port2", 15.5, "left:9cqw;top:17cqw", "tall") + rig("fold2", 36, "left:33cqw;top:22cqw") + rig("flipc", 22, "left:74cqw;top:29cqw")), "세로 = 모듈 · 폴드 = 큰 숫자 아날로그 · 플립 = 흐려지는 숫자"),
    ]
''' + p[b:]
a = p.index("CUTS = ["); b = p.index("WALL12 = [")
p = p[:a] + '''CUTS = [("c01", "0초 · 꽂힌 채로 시작, 바로 켜진다"), ("c02", "3초 · 박자마다 시계가 바뀐다"), ("c04", "7초 · 시계 벽 (여기까지 그대로)"),
        ("r01", "9초 · 벽을 뚫고 폰 한 대로 밀고 들어간다"), ("r02", "10초 · 카드가 위에서 내려앉는다"), ("r03", "11초 · 카메라는 계속 돈다 — 다음 카드 묶음"), ("r04", "12초 · 또 다른 카드 묶음"),
        ("r05", "13초 · 폰 옆면을 스치며 돌아 들어온다"), ("r06", "13.5초 · 같은 자리에서 색이 바뀌고"), ("r07", "14.5초 · 글꼴이 바뀌고"),
        ("r08", "16초 · 폰들이 줄지어 하나씩 켜진다"), ("r09", "17초 · 박자에 맞춰 전부 다른 테마로"),
        ("c10", "19초 · 받침 위에서 세로로"), ("c11", "20초 · 폴드"), ("c11b", "21초 · 플립"), ("c12", "23초 · 밤 화면"), ("c13", "25초 · 무드등"), ("c14", "28초 · 이름 + 테스터 모집")]
''' + p[b:]
rep("<p>순서와 박자는 그대로, 시계와 카드 화면을 훨씬 다양하게.</p>", "<p>0~8초는 그대로. 8초부터는 카메라가 계속 움직인다 — 밀고 들어가기, 내려앉는 카드, 옆면 스치기, 줄지은 폰.</p>")
io.open("draft.py", "w", encoding="utf-8", newline="\n").write(p)
print("ok")
