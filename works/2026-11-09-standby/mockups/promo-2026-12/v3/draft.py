"""v3 rough draft page: what the result will roughly look like. Reel cuts (rendered with the real 3D scene), the wall,
cover B and the eight store frames, all with the new variety. Pictures only, one line each.

    python draft.py   -> draft.html (+ draft/i/*.jpg)
"""
import io, os, re
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
P = os.path.dirname(HERE)
SHOTS = os.path.abspath(os.path.join(HERE, "..", "..", "..", "app", "standby", "build", "shots"))
I = os.path.join(HERE, "draft", "i")
os.makedirs(I, exist_ok=True)
C, H = "iphone/clock/", "iphone/home/"
SRC = {
    "digital": "iphone/store/e01-one-digital-bagel-bar-land.png", "big": H + "big-analog-day-bar-land.png", "mod": H + "modular-day-bar-land.png", "fade": H + "fade-day-bar-land.png",
    "glass": H + "glass-photo-day-bar-land.png", "rsq": C + "relief-square-ice-bar-land.png", "sticker": C + "sticker-day-bar-land.png", "flip": C + "flip-day-bar-land.png",
    "split": C + "split-day-bar-land.png", "lcd": C + "lcd-day-bar-land.png", "analog": C + "analog-day-bar-land.png", "block": C + "color_block-day-bar-land.png",
    "relief": C + "relief-ice-bar-land.png", "rdig": C + "relief-digital-ice-bar-land.png", "wall": C + "wall-day-bar-land.png", "cal": C + "calendar-day-bar-land.png",
    "photos": C + "photos_time-day-bar-land.png", "led": C + "led-day-bar-land.png", "dot": C + "dot_matrix-day-bar-land.png", "daybar": C + "day_bar-day-bar-land.png",
    "pg_paper": "daypaper/store/l03-three-calendar-music-weather-paper-bar-land.png", "pg_sky": "sky/store/s09-four-sky-bar-land.png", "pg_mem": "daypaper/store/s07-two-memories-flip-bar-land.png",
    "pg_radio": "radio/store/l07-three-music-radio-bar-land.png", "ly_two": "iphone/store/s02-two-analog-weather-bar-land.png", "ly_big2": "iphone/store/s03-big2-clock-agenda-weather-bar-land.png", "ly_three": "iphone/store/l01-three-round-music-calendar-bar-land.png", "ly_four": "iphone/store/s05-four-weather-calendar-timer-apps-bar-land.png", "ly_two2": "iphone/store/s04-two2-dday-timer-music-bar-land.png", "pg_mood": "moodlight/store/s13-two2-moodlight-bar-land.png", "pg_night": "iphone/store/s11-two-night-sleep-bar-land.png",
    "bigdate": H + "calendar-bigdate-board-fold-cover-land.png", "pg_relief": "sky/store/l05-big2-relief-weather-dday-bar-land.png", "wall": C + "wall-day-bar-land.png", "port2": H + "modular-day-bar-port.png", "fold2": H + "big-analog-day-fold-inner.png", "flipc": H + "fade-day-flip-cover.png",
}


def im(k: str) -> str:
    out = os.path.join(I, k + ".jpg")
    if not os.path.exists(out):
        src = SRC[k]
        a = Image.open(src if os.path.isabs(src) else os.path.join(SHOTS, src)).convert("RGB")
        a.thumbnail((1200, 1200), Image.LANCZOS)
        a.save(out, quality=86)
    return f"draft/i/{k}.jpg"


CARDS = [("weather", "날씨"), ("agenda", "오늘 일정"), ("calendar", "달력"), ("dday", "D-day"), ("timer", "집중 타이머"),
         ("sleep", "수면 소리"), ("memories", "추억"), ("music", "음악"), ("notif", "알림"), ("alarm", "알람")]


def card(n: str) -> str:
    out = os.path.join(I, f"card_{n}.jpg")
    if not os.path.exists(out):
        a = Image.open(os.path.join(SHOTS, "iphone", "board", f"card-{n}-M-fold-cover-land.png")).convert("RGB").crop((48, 52, 734, 892))
        a.thumbnail((520, 640), Image.LANCZOS); a.save(out, quality=88)
    return f"draft/i/card_{n}.jpg"


def ph(k: str, w: float, style: str = "") -> str:
    return f'<div class="ph" style="--w:{w};{style}"><img src="{im(k)}" alt=""></div>'


def rig(k: str, w: float, style: str, cls: str = "") -> str:
    return f'<div class="rig {cls}" style="--w:{w};{style}"><div class="ph"><img src="{im(k)}" alt=""></div></div>'


def shot(n: int, title: str, sub: str, body: str, dusk: bool = False) -> str:
    subc = "#B9BEDA" if dusk else "var(--sub)"
    return (f'<div class="fr ss {"dusk" if dusk else "day"}" id="ss-{n}" data-w="1920"><div class="t" style="top:3.2cqw;font-size:4.6cqw">{title}</div>'
            f'<div class="t" style="top:9.6cqw;font-size:3.2cqw;font-weight:500;color:{subc}">{sub}</div>{body}</div>')


CUTS = [("c01", "0초 · 꽂힌 채로 시작, 바로 켜진다"), ("c02", "3초 · 박자마다 시계가 바뀐다"), ("c04", "7초 · 시계 벽 (여기까지 그대로)"),
        ("r01", "9초 · 벽을 뚫고 들어가면 폰 세 대"), ("r02", "10초 · 세 대에 서로 다른 카드가 내려앉는다"), ("r03", "11초 · 카메라는 계속 돈다 — 다음 카드 묶음"), ("r04", "12초 · 또 다른 카드 묶음"),
        ("r05", "13초 · 폰 옆면을 스치며 돌아 들어온다"), ("r06", "13.5초 · 세 대가 같이 색이 바뀌고"), ("r07", "14.5초 · 글꼴이 바뀌고"),
        ("r08", "16초 · 폰들이 줄지어 하나씩 켜진다 (1초 더 천천히)"), ("r09", "18초 · 박자에 맞춰 전부 다른 테마로"),
        ("c10", "20초 · 받침 위에서 세로로"), ("c11", "21초 · 폴드"), ("c11b", "22초 · 플립"), ("c12", "24초 · 밤 화면"), ("c13", "26초 · 무드등"), ("c14", "29초 · 이름 + 테스터 모집 (4초)")]
WALL12 = ["sticker", "rsq", "glass", "mod", "big", "digital", "fade", "flip", "split", "lcd", "analog", "relief", "wall", "rdig", "daybar", "dot"]


def main() -> None:
    v1 = io.open(os.path.join(P, "v2", "tools", "promo-v1.html"), encoding="utf-8").read()
    css = re.search(r"<style>(.*?)</style>", v1, re.S).group(1)
    o = [f"""<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>스탠드 스크린 대략 시안</title><style>{css}
.rig::before{{display:none}}.rig::after{{width:64%;height:calc(var(--w)*.042cqw);margin-top:calc(var(--w)*-.012cqw);background:linear-gradient(#fff,#d6cfc1);box-shadow:0 calc(var(--w)*.012cqw) calc(var(--w)*.05cqw) rgba(27,34,56,.28)}}.rig.tall::after{{width:96%}}
.cut img,.one img{{display:block;width:100%;border-radius:12px;border:1px solid var(--line)}}
.cuts{{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:12px}}
.cut p{{font-size:13px;margin:4px 2px 10px;color:var(--navy)}}
.one{{max-width:420px}}.stack>div{{margin-bottom:18px}}
details{{margin-top:40px;font-size:14px;color:#3b4057}}summary{{cursor:pointer;font-weight:700}}
</style></head><body><div class="wrap">
<h1>스탠드 스크린 — 대략 이런 모습</h1>
<p>6번째 그냥 시켜본 것 · 12-06 게시용. 아직 다시 찍기 전이라, 화면 속 그림은 앱이 그려 둔 실제 화면을 넣었다(시각이 9:24 와 9:41 로 섞여 있다).</p>
<nav><a href="#rl">릴스</a><a href="#wl">시계 벽</a><a href="#cv">표지</a><a href="#ss">스토어 8장</a></nav>

<h2 id="rl"><small>01</small>릴스</h2>
<p>0~8초는 그대로. 8초부터는 카메라가 계속 움직인다 — 폰 세 대에 내려앉는 카드, 옆면 스치기, 색·글꼴이 같이 바뀌는 세 대, 줄지은 폰.</p>
<div class="one"><video controls playsinline preload="metadata" poster="draft/poster.jpg" src="draft/reel-preview.mp4" style="display:block;width:100%;border-radius:12px;border:1px solid var(--line)"></video></div>
<p class="cap">움직임 미리보기 (작은 화질, 1초에 10장 — 실제는 더 부드럽다)</p>
<div class="cuts">"""]
    for k, cap in CUTS:
        o.append(f'<div class="cut"><img src="draft/{k}.jpg" alt=""><p>{cap}</p></div>')
    o.append("""</div>

<h2 id="wl"><small>02</small>7초 시계 벽</h2>
<p>화면을 꽉 채운다. 같은 시계는 서로 붙지 않고, 고른 11종이 가운데에 온다.</p>
<div class="one"><img src="draft/wall.jpg" alt=""></div>

<h2 id="cv"><small>03</small>표지 · 대표 이미지 (B)</h2>
<div class="g2"><div class="one"><div class="fr rv day" id="cv-b" data-w="1080">
  <div class="wall" style="grid-template-columns:repeat(2,1fr);gap:4cqw">""" + "".join(ph(k, 60) for k in WALL12[:12]) + """</div>
  <div style="position:absolute;left:7cqw;right:7cqw;top:56cqw;background:var(--cream);border-radius:8cqw;padding:7cqw 4cqw 8cqw;text-align:center;font-weight:800;box-shadow:0 2cqw 8cqw rgba(27,34,56,.35)">
    <div style="font-size:7cqw;color:var(--navy);font-weight:800">충전할 때 켜지는 시계가</div>
    <div style="font-size:30cqw;line-height:1;color:var(--coral);letter-spacing:-.05em">28<span style="font-size:11cqw;color:var(--navy)">가지</span></div>
    <div style="font-size:4.6cqw;margin-top:2cqw">6번째 그냥 시켜본 것</div>
  </div></div><p class="cap">릴스 표지 — 열두 칸 모두 다른 시계</p></div>
<div><div class="fr fg day" id="fg-b" data-w="1024">
  <div class="wall" style="grid-template-columns:repeat(4,1fr)">""" + "".join(ph(k, 30) for k in WALL12) + """</div>
  <div class="pill" style="font-size:3.6cqw;padding:1.6cqw 3.6cqw 1.6cqw 1.8cqw;gap:1.6cqw"><img src="../img/icon.png" alt="" style="width:6cqw;border-radius:1.4cqw">Stand Screen&nbsp;<em>시계 28가지</em></div>
</div><p class="cap">Play 대표 이미지 — 열여섯 칸 모두 다른 시계</p></div></div>

<h2 id="ss"><small>04</small>스토어 스크린샷 8장</h2>
<p>장마다 다른 시계 · 다른 카드 화면.</p>
<div class="g2 stack">""")
    grid2 = '<div style="position:absolute;left:5cqw;right:5cqw;top:16.4cqw;display:grid;grid-template-columns:repeat(4,1fr);gap:1.9cqw 2cqw">' + \
            "".join(ph(k, 21, "position:relative;width:auto") for k in ["mod", "rsq", "sticker", "big", "fade", "digital", "glass", "lcd", "split", "relief", "flip", "analog"]) + "</div>"
    grid6 = '<div style="position:absolute;left:14cqw;right:14cqw;top:17cqw;display:grid;grid-template-columns:1fr 1fr;gap:2cqw 3cqw">' + \
            "".join(ph(k, 34, "position:relative;width:auto") for k in ["pg_sky", "pg_mem", "pg_radio", "pg_mood"]) + "</div>"
    cards = '<div style="position:absolute;left:14cqw;right:14cqw;top:16.4cqw;display:grid;grid-template-columns:repeat(5,1fr);gap:1.3cqw 2.2cqw">' + \
            "".join(f'<div style="text-align:center"><img src="{card(n)}" alt="" style="display:block;width:100%;border-radius:1.5cqw;box-shadow:0 .6cqw 1.6cqw rgba(27,34,56,.28)">'
                    f'<div style="font-size:1.45cqw;font-weight:700;margin-top:.35cqw">{ko}</div></div>' for n, ko in CARDS) + "</div>"
    lays = '<div style="position:absolute;left:6cqw;right:6cqw;top:17.4cqw;display:grid;grid-template-columns:repeat(3,1fr);gap:2.6cqw 2.4cqw">' + \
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
    for f, cap in frames:
        o.append(f'<div>{f}<p class="cap">{cap}</p></div>')
    o.append("""</div>

<details><summary>만드는 쪽 메모 (안 봐도 됨)</summary>
<p>· 네온 · 터미널 테마는 그림과 글 모두에서 뺐다.<br>· '색 → 글꼴' 장면의 파란 디지털은 임시 그림이다(검정 바탕이 이어진다). 다시 찍을 때 밝은 바탕으로 바꾼다.<br>
· 검정 바탕 시계를 남색으로 바꾸는 것은 다시 찍을 때 확인한다. 지금 그림은 검정 그대로다.<br>
· 음악 · 알림 · 알람 · 앱 바로가기 카드는 에뮬레이터에서 채워지는지 확인이 필요하다. 안 되면 그 화면만 앱이 그려 둔 샷을 쓴다.<br>
· 밤 화면은 오늘 에뮬레이터에서 켜지지 않아 앱이 그려 둔 샷을 썼다.</p></details>
</div>
<script>const only=new URLSearchParams(location.search).get('only');if(only){const el=document.getElementById(only);document.body.className='x';document.body.replaceChildren(el);el.style.width=el.dataset.w+'px'}</script>
</body></html>""")
    io.open(os.path.join(HERE, "draft.html"), "w", encoding="utf-8", newline="\n").write("\n".join(o))
    print("draft.html", len(os.listdir(I)), "images")


if __name__ == "__main__":
    main()
