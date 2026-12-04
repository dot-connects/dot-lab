"""r54 launch-reel storyboard: writes index.html (frames, 270x480 each) + view.html (review sheet).
Run: python build.py && python shot.py"""
import pathlib

HERE = pathlib.Path(__file__).resolve().parent
N = 7  # series number: mung 5, standby 6, this app 7 (operator 12-05)
S = "../../app/assets/samples/"
J = "../../app/assets/sample/"
P = "../r43-themes/img/"
CV = "../../app/assets/covers/"
ICON = "../../app/android/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
PH = [f"{S}s{i:02d}.jpg" for i in range(1, 11)] + [f"{J}d{i}.jpg" for i in range(1, 11)]
KEEP = {12, 24, 31, 40, 47, 58, 66, 75, 83, 92, 104, 111, 120}


def wall(keep: set[int] | None = None, n: int = 144) -> str:
    out = []
    for i in range(n):
        cls = "" if keep is None else (" class=k" if i in keep else " class=o")
        out.append(f'<i{cls} style="background-image:url({PH[(i * i * 7 + i * 13 + i // 9) % 20]})"></i>')
    return f'<div class="wall">{"".join(out)}</div>'


def phone(inner: str, w: int, style: str = "") -> str:
    return f'<div class="ph" style="width:{w}px;{style}"><div class="sc">{inner}</div></div>'


def cal() -> str:
    heat = [0, 0, 1, 0, 0, 2, 1, 0, 0, 0, 1, 3, 3, 3, 1, 0, 0, 0, 2, 0, 0, 1, 0, 0, 0, 0, 1, 2, 0, 0]
    cells = "".join(f'<b class="h{h}{" on" if 12 <= d <= 14 else ""}">{d}</b>' for d, h in enumerate(heat, 1))
    return f'<div class="cal"><h5>2026년 6월</h5><div class="g"><u></u>{cells}</div><p>6월 12일 – 14일 · 2,295장</p></div>'


def fan(w: int = 62) -> str:
    ks = ["a", "b", "c", "diary", "mag", "album", "photo"]
    return '<div class="fan">' + "".join(
        f'<img src="{CV}{k}.jpg" style="width:{w}px;transform:rotate({(i - 3) * 9}deg) translateY({abs(i - 3) ** 2 * 5}px)">' for i, k in enumerate(ks)) + "</div>"


def flip(a: str = "b-after-2", b: str = "b-after-4") -> str:
    return f'<div class="flip"><img src="{P}{a}.jpg"><img class="t" src="{P}{b}.jpg"></div>'


def cap(t: str) -> str:  # one short line inside the work reel
    return f'<div class="line">{t}</div>'


def card(no: str, en: str, ko: str, l1: str, l2: str, body: str) -> str:
    return f'<div class="feat"><small>{no} — {en} <em>{ko}</em></small><h4>{l1}<br><em>{l2}</em></h4>{body}</div>'


def bub(who: str, t: str, tm: str = "") -> str:
    return f'<div class="m {who}">{"<s>엄마</s>" if who == "l" else ""}<span>{t}</span><time>{tm}</time></div>'


def chat(*days: tuple) -> str:  # (day, rows...) oldest first; the pile grows and older days fade
    body = "".join(f'<div class="{"old" if i < len(days) - 1 else "now"}"><div class="day">{d[0]}</div>{"".join(d[1:])}</div>' for i, d in enumerate(days))
    return f'<div class="chat"><div class="hd">‹ 엄마</div><div class="log">{body}</div></div>'


PV = lambda t, i: f"img/pv-{t}-{i}.jpg"  # the app's theme-preview sample pages (pages.py renders them)
THEMES6 = "테마 6가지"


def turn(a: str, b: str, deg: int = -64, top: int = 78, bg: str = "#2E2721") -> str:
    """A page turning mid-way: [b] lies underneath, [a] lifts from the spine (left edge) with a curl highlight and a cast shadow."""
    return (f'<div class="desk" style="background:{bg}"><div class="bk3" style="top:{top}px"><img class="under" src="{b}"><div class="cast"></div>'
            f'<div class="leaf" style="transform:rotateY({deg}deg)"><img src="{a}"><i></i></div><u></u></div></div>')


def stack3(top: int = 40, w: int = 110, pill_top: int = 0, dy: int = 112, dx: int = 44) -> str:
    """Three themes at once, stacked down the frame and tilted along a diagonal: 잡지, 여백의 책, 앨범 (cover = the app's sample)."""
    out = []
    for k, (t, name) in enumerate([("mag", "잡지"), ("a", "여백의 책"), ("album", "앨범")]):
        x, y = 18 + k * dx, top + k * dy
        out.append(f'<div class="st" style="left:{x}px;top:{y}px;width:{w}px;z-index:{k + 1}"><img src="{PV(t, 0)}"><span>{name}</span></div>')
    pill = f'<div class="tagp" style="right:14px;top:{pill_top or top + 6}px">{THEMES6}</div>'
    return "".join(out) + pill


NAMES6 = [("photo", "사진만"), ("b", "기록 카드"), ("mag", "잡지"), ("a", "여백의 책"), ("album", "앨범"), ("diary", "일기")]  # plan_check.dart pickableThemes order


def covers6(top: int = 30) -> str:
    """All six themes: each theme's sample cover with its name (draft.dart themeNames)."""
    cells = "".join(f'<figure><img src="{PV(t, 0)}"><figcaption>{n}</figcaption></figure>' for t, n in NAMES6)
    return f'<div class="c6" style="top:{top}px">{cells}</div>'


def edit_ph(w: int, style: str) -> str:
    """다듬기 in the app (edit_screen.dart): six step tabs, the page, the 사진 step's swap tray (같은 날 n장)."""
    tabs = "".join(f'<b class="{"on" if n == "사진" else ""}">{n}</b>' for n in ["표지", "색", "글자", "문구", "사진", "확인"])
    tray = "".join(f'<i style="background-image:url({PH[k]})"></i>' for k in [4, 7, 2, 9, 11])
    return phone(f'<div class="etabs">{tabs}</div><img class="epg" src="{PV("a", 2)}"><div class="esel"></div>'
                 f'<div class="etray"><small>같은 날 12장</small><div>{tray}</div></div>', w, style)


ENDK = (f'<div class="endk"><img class="ic" src="{ICON}"><h4>여행 한 권</h4><p>날짜만 골라, 내 여행을 책 한 권으로</p>'
        f'<div class="cta"><em>프로필 링크</em>에서<br>테스터로 먼저 써 봐요</div></div>')

SERIES_FOOT = ("여행 한 권", "여행 사진으로 만드는 책")

TRIO = [("mag", "잡지"), ("a", "여백의 책"), ("album", "앨범")]


def col3(lp: int, up: int, deg: int, w: int = 92, top: int = 12, gap: int = 12, bg: str = "#2E2721", label: bool = True, x: int | None = None) -> str:
    """잡지 · 여백의 책 · 앨범 in one straight column, all three turning at the same moment (page [lp] lifts from the spine, [up] below).
    lp == up: closed books (the settled state)."""
    h = round(w * 4 / 3)
    x = (270 - w) // 2 - 16 if x is None else x
    out = []
    for k, (t, n) in enumerate(TRIO):
        leaf = "" if lp == up else f'<div class="leaf" style="transform:rotateY({deg + k * 3}deg)"><img src="{PV(t, lp)}"><i></i></div>'
        out.append(f'<div class="bk3" style="left:{x}px;top:{top + k * (h + gap)}px;width:{w}px;height:{h}px"><img class="under" src="{PV(t, up)}">'
                   + ('<div class="cast"></div>' if leaf else "") + leaf + '<u></u>' + (f'<span class="lb">{n}</span>' if label else "") + "</div>")
    return f'<div class="desk" style="background:{bg}">{"".join(out)}</div>'


def spread(t: str, left: int | None, under: int, leaf: int | None, deg: int, pw: int, x: int, y: int, name: str = "") -> str:
    """One book lying open as a two-page spread, spine at x + pw. [left] = left page (None = closed book: nothing left of the spine),
    [under] = right page, [leaf] = the right-hand leaf caught mid-turn (rotating about the spine, its front page shown)."""
    ph = round(pw * 4 / 3)
    lp = f'<img class="lp" src="{PV(t, left)}">' if left is not None else ""
    lf = f'<div class="leaf" style="transform:rotateY({deg}deg)"><img src="{PV(t, leaf)}"><i></i></div>' if leaf is not None else ""
    tag = f'<span class="sl">{name}</span>' if name else ""
    return (f'<div class="sp{" shut" if left is None else ""}" style="left:{x}px;top:{y}px;width:{2 * pw}px;height:{ph}px">{lp}'
            f'<div class="rp"><img class="under" src="{PV(t, under)}">{"<div class=cast></div>" if lf else ""}{lf}<u></u></div>{tag}</div>')


def spreads3(left: int | None, under: int, leaf: int | None, deg: int, pw: int = 90, top: int = 10, gap: int = 12, bg: str = "#2E2721") -> str:
    """잡지 · 여백의 책 · 앨범 as three spreads in one straight column, all doing the same thing at the same moment."""
    ph = round(pw * 4 / 3); x = (270 - 2 * pw) // 2
    out = "".join(spread(t, left, under, leaf, deg + k * 3, pw, x, top + k * (ph + gap), n) for k, (t, n) in enumerate(TRIO))
    return f'<div class="desk" style="background:{bg}">{out}</div>'


def slide6(w: int = 90, top: int = -64, bg: str = "#2E2721") -> str:
    """The six covers running down one column like a slot reel (mid-scroll: the outer ones blurred), on the right of the centre line
    where the closed books then stop, so the covers open from where they landed."""
    h = round(w * 4 / 3); x = 135
    seq = NAMES6 + NAMES6[:2]
    out = "".join(f'<div class="bk3 run{" bl" if k in (0, 1, 6, 7) else ""}" style="left:{x}px;top:{top + k * (h + 12)}px;width:{w}px;height:{h}px"><img class="under" src="{PV(t, 0)}"><u></u><span class="lb lf">{n}</span></div>'
                  for k, (t, n) in enumerate(seq))
    return f'<div class="desk" style="background:{bg}">{out}<div class="runfade"></div></div>'


def edit_big(top: int, pw: int, card: bool = True, nxt: bool = False) -> str:
    """다듬기 drawn straight on the frame (edit_screen.dart): × 다듬기 [바로 저장] · step tabs · the page with ‹ › and the page chip ·
    the 사진 step card (다른 사진으로 바꾸기 / 이 사진 빼기, 같은 날 n장)."""
    tabs = "".join(f'<b class="{"on" if n == "사진" else ""}">{n}</b>' for n in ["표지", "색", "글자", "문구", "사진", "확인"])
    tray = "".join(f'<i style="background-image:url({PH[k]})"></i>' for k in [4, 7, 2, 9, 11])
    cardh = (f'<div class="cd"><div class="acts"><span class="on">⇄ 다른 사진으로 바꾸기</span><span class="del">이 사진 빼기</span></div>'
             f'<small>같은 날 12장</small><div class="tray">{tray}</div>' + ('<div class="nx">다음 · 확인</div>' if nxt else "") + "</div>") if card else ""
    return (f'<div class="ed" style="top:{top}px"><div class="tb"><span>✕</span><b>다듬기</b><em>바로 저장</em></div><div class="tabs">{tabs}</div>'
            f'<div class="pa"><img style="width:{pw}px" src="{PV("a", 2)}"><i class="sel" style="width:{round(pw * .78)}px;height:{round(pw * .58)}px;margin-left:{-round(pw * .39)}px"></i>'
            f'<s class="rl">‹</s><s class="rr">›</s><kbd>2쪽 / 24</kbd></div>{cardh}</div>')


# ---- A: inside the series frame ----
A_SC = [
    ("0–2", "첫 장면부터 사진 칸이 꽉 차 있고 2,295가 떠 있어요. 칸이 위로 계속 흘러가요", "여행 사진 2,295장",
     wall() + '<div class="shade"></div><div class="num">2,295<small>장</small></div>' + cap("여행 사진 2,295장")),
    ("2–3.5", "달력에서 12일, 14일을 차례로 눌러요. 눌린 칸이 검게 이어져요", "날짜만 골랐어요", cal() + cap("날짜만 골랐어요")),
    ("3.5–5", "사진 칸이 하나씩 흐려지고 고른 것만 또렷하게 남아요. 숫자가 31로 줄어요", "자동으로 31장 골랐어요",
     wall(KEEP) + '<div class="pill">자동으로 31장 골랐어요</div>' + cap("잘 나온 것만 남았어요")),
    ("5–6.2", "테마 6가지 표지가 이름표를 달고 한 줄로 위에서 아래로 빠르게 흘러가요(슬롯처럼, 위아래 끝은 흐릿하게)", "책 모양을 골랐어요",
     slide6() + cap("책 모양을 골랐어요")),
    ("6.2–7", "흐름이 느려지다 툭 멈춰요. 잡지 · 여백의 책 · 앨범 세 권이 가운데 한 줄로 반듯하게 서요(멈출 때 살짝 튕김). 책은 가운데 선 오른쪽에 놓여, 표지가 왼쪽으로 열릴 자리를 비워 둬요", "(같은 줄)",
     spreads3(None, 0, None, 0) + cap("책 모양을 골랐어요")),
    ("7–8.2", "멈춘 그 자리에서 세 권의 표지가 동시에 책등(가운데 선)을 축으로 왼쪽으로 넘어가요(종이 끝이 살짝 휘며, 그림은 반쯤 넘어간 순간)", "표지가 열려요",
     spreads3(None, 2, 0, -62) + cap("표지가 열려요")),
    ("8.2–9.4", "표지가 다 넘어가 세 권이 2–3쪽 펼침면으로 펼쳐져요(왼쪽 2쪽, 오른쪽 3쪽). 세로로 긴 표지 세 권보다 낮고 넓어요", "(같은 줄)",
     spreads3(1, 2, None, 0) + cap("표지가 열려요")),
    ("9.4–10.4", "세 권이 같은 박자로 오른쪽 쪽을 넘겨요. 모서리가 먼저 들리고 그림자가 아래 쪽에 지나가요(반쯤 넘어간 순간)", "책이 됐어요",
     spreads3(1, 4, 2, -64) + cap("책이 됐어요")),
    ("10.4–11.5", "4–5쪽 펼침면에서 멈춰요. 표지 → 펼침 → 넘김 → 펼침: 테마 미리 보기 견본 5쪽 그대로", "(같은 줄)",
     spreads3(3, 4, None, 0) + cap("책이 됐어요")),
    ("11.5–14.5", "다듬기 화면을 크게: 사진을 누르면 아래에 같은 날 사진이 올라오고, 하나 고르면 쪽 사진이 바뀌어요. 이어서 글꼴 탭을 눌러 글꼴이 바뀌어요", "마음에 안 드는 곳은 / 직접 다듬어요",
     '<div class="paper"></div>' + edit_big(0, 128) + cap("마음에 안 드는 곳은<br>직접 다듬어요")),
    ("14.5–18", "멍빌리지 끝 화면처럼: 어두운 바탕에 앱 아이콘, 이름, 한 줄 소개(한 줄), 그 아래 테스터 안내(「프로필 링크」만 강조색)", "여행 한 권 / 날짜만 골라, 내 여행을 책 한 권으로 / 프로필 링크에서 테스터로 먼저 써 봐요", ENDK),
]


def series(inner: str, last: bool) -> str:
    foot = ('<b>프로필 링크에서 테스터로 먼저 써 봐요</b><span>많이 써 주시면 진짜 출시해요</span>' if last
            else f'<b>{SERIES_FOOT[0]}</b><span>{SERIES_FOOT[1]}</span>')
    return (f'<div class="ser"><div class="chip">그냥 시켜봄</div><div class="ttl"><em>{N}번째</em> 그냥 시켜본 것</div>'
            f'<div class="sph"><div class="in">{inner}</div></div><div class="foot">{foot}</div></div>')


A = [(s, mv, w, series(h, i == len(A_SC) - 1)) for i, (s, mv, w, h) in enumerate(A_SC)]

# ---- B: Play store screenshots (9:16, rendered 1080x1920) ----
sh = lambda l1, l2, sub="": f'<div class="sh"><h3>{l1}<br><em>{l2}</em></h3>' + (f'<p>{sub}</p>' if sub else "") + "</div>"
GRID = "".join(f'<i class="{"k" if i in (1, 4, 6, 9, 13, 17, 18) else ""}" style="background-image:url({PH[(i * 7 + 3) % 20]})"></i>' for i in range(20))
S = [
    ("s1", "1 · 약속", "날짜만 고르면 / 책 한 권", "사진 칸이 위에서 흐려지며 가운데 표지 「여행 한 권」으로 모여요. 신뢰 배지 자리는 비워 둠(아직 없음)",
     sh("날짜만 고르면", "책 한 권") + f'<div class="s1wall">{wall(n=72)}</div><img class="s1cov" src="{PV("a", 0)}">'),
    ("s2", "2 · 고르기", "잘 나온 사진만 / 자동으로 골라요", "고른 사진 화면을 크게: 날짜 줄 + 사진 칸(고른 것은 체크) + 「31장 골랐어요」",
     sh("잘 나온 사진만", "자동으로 골라요", "다녀온 날짜를 누르면 그날 사진과 영상에서") +
     f'<div class="pk"><div class="pkh"><b>6월 12일 – 14일</b><span>2,295장에서 골랐어요</span></div><div class="pkg">{GRID}</div><div class="pill2">31장 골랐어요</div></div>'),
    ("s3", "3 · 테마", "책 모양은 / 6가지 중에 골라요", "테마 6가지 표지와 이름(같은 여행, 다른 모양)",
     sh("책 모양은", "6가지 중에 골라요") + covers6(150)),
    ("s4", "4 · 넘겨 보는 책", "한 장씩 넘겨 보는 / 진짜 책이에요", "잡지 · 여백의 책 · 앨범 세 권이 펼침면으로 한 줄로 놓여, 오른쪽 쪽이 넘어가는 순간",
     sh("한 장씩 넘겨 보는", "진짜 책이에요") + spreads3(1, 4, 2, -64, pw=82, top=118, gap=12, bg="var(--paper)")),
    ("s5", "5 · 다듬기", "마음에 안 드는 곳은 / 직접 다듬어요", "다듬기 화면을 크게(사진 단계). 아래에 다듬을 수 있는 것: 사진 · 문구 · 틀 · 글꼴",
     sh("마음에 안 드는 곳은", "직접 다듬어요", "사진 · 문구 · 틀 · 글꼴까지") + '<div class="paper" style="top:132px"></div>' + edit_big(132, 118)),
    ("s6", "6 · 책장 · 꺼내기", "다 만든 책은 / 책장에 꽂혀요", "책장 화면을 크게 + 「사진첩 · PDF · 공유」 표",
     sh("다 만든 책은", "책장에 꽂혀요", "사진첩 · PDF · 공유로 꺼낼 수도 있어요") + f'<img class="shelf" src="../r48-gift-code-final/r2b.png"><img class="newbk2" src="{PV("a", 0)}">'),
    ("s7", "7 · 선물", "코드 하나로 / 책을 선물해요", "표지 + 선물 코드 표 + 받는 사람에게 가는 문자. 받는 사람은 앱에서 코드를 넣고 책을 받아요",
     sh("코드 하나로", "책을 선물해요", "받는 사람은 여행 한 권 앱에서 바로 펼쳐요") +
     f'<img class="gcov" src="{PV("a", 0)}"><div class="tk2"><small>선물 코드</small>K7Q-4MX</div>'
     '<div class="gmsg">여행 책 「여행 한 권」을 선물해요.<br>선물 코드: K7Q-4MX<br><span>여행 한 권 앱의 [선물 받기]에 코드를 넣어 주세요.</span></div>'),
]

# ---- feature graphic 1024x500 (drawn 512x250) ----
F = [
    ("f2", "그래픽 이미지 (2안 다듬음)", f'<div class="fg2">{wall(n=135)}<div class="fsh"></div>'
     f'<div class="fsp">{spread("a", 1, 2, None, 0, 74, 0, 0)}</div><img class="fcov" src="{PV("a", 0)}">'
     f'<h4>날짜만 고르면<br><em>책 한 권</em></h4><div class="fid"><img src="{ICON}"><b>여행 한 권</b></div></div>'),
]

pop = lambda src, st: f'<img class="pop" src="{src}" style="{st}">'
chipx = lambda t, st: f'<div class="ech" style="{st}">{t}</div>'
me = lambda t, tm="": bub("r", t, tm)
mom = lambda t, tm="": bub("l", t, tm)
D1 = ("6월 15일", me("여행 잘 다녀왔어요!", "오전 9:10"), mom("사진 좀 보내 줘~", "오전 9:12"))
D2 = ("8월 2일", mom("사진은 아직이니?", "오후 8:40"), me("주말에 정리해서 보낼게!", "오후 8:41"))
D3 = ("10월 9일", mom("주말이 몇 번 지났는데", "오후 7:05"), me("…", "오후 7:30"))
D4 = ("12월 4일", mom("?", "오전 8:01"))
C = [
    ("0–1.5", "물음표 하나만 떠 있는 대화방에서 시작해요. 알림 소리 '톡'", "여행 사진, 여섯 달째 못 보냈어요", '<div class="cl sm">여행 사진, 여섯 달째<br>못 보냈어요</div>' + chat(D2, D3, D4)),
    ("1.5–3", "대화가 빠르게 아래로 되감겨 첫날로 가요", "여섯 달 전", '<div class="cl">여섯 달 전</div>' + chat(D1)),
    ("3–4.5", "다시 위로 쌓여요. 날짜 칩이 8월로", "두 달 뒤", '<div class="cl">두 달 뒤</div>' + chat(D1, D2)),
    ("4.5–6", "또 쌓여요. 내 말풍선은 점 세 개만", "넉 달 뒤", '<div class="cl">넉 달 뒤</div>' + chat(D1, D2, D3)),
    ("6–8.5", "사진첩으로 넘어가 사진 칸이 끝없이 흘러가요", "사진첩 2,295장 / 고를 엄두가 안 나요", wall() + '<div class="shade d"></div><div class="hook"><b>사진첩 2,295장</b><br>고를 엄두가<br>안 나요</div>'),
    ("8.5–11.5", "내 말풍선에 책 표지가 붙어 나가고, 답장이 와요 (앱은 여기서 처음 나와요)", "책으로 보냈어요 / 여행 책 「여행 한 권」을 선물해요.", '<div class="cl">책으로 보냈어요</div>'
     + chat(D4 + (f'<div class="m r"><span class="bk"><img style="object-position:50% 85%" src="{PV("a", 0)}">여행 책 「여행 한 권」을 선물해요.<br><b>선물 코드: K7Q-4MX</b></span><time>오후 9:20</time></div>', mom("어머 이게 뭐야 책이네", "오후 9:24")))),
    ("11.5–14.5", "말풍선의 표지가 화면 가득 커지고, 표지 → 2–3쪽 펼침 → 넘김 → 4–5쪽 펼침. 그림은 2–3쪽에서 오른쪽 쪽이 반쯤 넘어간 순간", "날짜만 골랐더니 / 책이 됐어요",
     '<div class="desk" style="background:#2E2721">' + spread("a", 1, 4, 2, -62, 120, 15, 70) + '</div>' + '<div class="shade b"></div><div class="hook low">날짜만 골랐더니<br><b>책이 됐어요</b></div>'),
    ("14.5–18", "A와 같은 끝 화면", "여행 한 권 / 날짜만 골라, 내 여행을 책 한 권으로 / 프로필 링크에서 테스터로 먼저 써 봐요", ENDK),
]

CSS = """
@font-face{font-family:"Pretendard";font-weight:45 920;src:url(../../app/assets/book/fonts/PretendardVariable.ttf)}
:root{--paper:#F4EFE7;--ink:#2B2621;--ink2:#655C51;--oak:#9A6F45;--tint:#E7DCCB;--line:#CCC7BC}
*{box-sizing:border-box}body{margin:0;padding:20px 12px 60px;background:#E9E2D6;color:var(--ink);font-family:"Pretendard",sans-serif;overflow-x:hidden;word-break:keep-all}
h2{font-size:19px;margin:34px 0 10px}.strip{display:flex;flex-wrap:wrap;gap:8px;max-width:1120px}
.fr{position:relative;width:270px;height:480px;overflow:hidden;background:var(--paper);flex:none}
.fr em{font-style:normal;color:var(--oak)}.fr h4,.fr p{margin:0}
.wall{position:absolute;inset:0;display:grid;grid-template-columns:repeat(9,1fr);grid-auto-rows:30px;gap:1px;background:#1d1a17}
.wall i{background-size:cover;background-position:center}.wall .o{opacity:.16;filter:grayscale(1)}.wall .k{outline:2px solid #fff;outline-offset:-2px}
.shade{position:absolute;inset:0;background:linear-gradient(rgba(20,14,8,.15),rgba(20,14,8,.55))}.shade.d{background:rgba(24,17,10,.62)}.shade.b{background:linear-gradient(rgba(0,0,0,0) 45%,rgba(20,14,8,.8))}
.num{position:absolute;left:0;right:0;top:150px;text-align:center;color:#fff;font-weight:900;font-size:84px;letter-spacing:-4px;line-height:1}.num small{font-size:30px;letter-spacing:0}
.line{position:absolute;left:14px;right:14px;bottom:26px;text-align:center;color:#fff;font-weight:800;font-size:25px;letter-spacing:-.8px;text-shadow:0 1px 10px rgba(0,0,0,.75),0 0 2px rgba(0,0,0,.6)}
.cal~.line,.paper~.line{color:var(--ink);text-shadow:none}
.hook{position:absolute;left:18px;right:10px;top:150px;color:#fff;font-weight:800;font-size:38px;line-height:1.14;letter-spacing:-1.6px}.hook b{font-weight:900;color:#F2C894}.hook.low{top:auto;bottom:44px}
.pill{position:absolute;left:50%;top:44%;transform:translate(-50%,-50%);white-space:nowrap;background:var(--ink);color:var(--paper);font-weight:800;font-size:19px;padding:9px 18px;border-radius:30px;box-shadow:0 6px 18px rgba(0,0,0,.4)}
.ph .pill{font-size:13px;padding:6px 12px}
.cal{position:absolute;inset:0;padding:74px 20px 0}.cal h5{margin:0 0 16px;font-size:26px;font-weight:800;letter-spacing:-.6px}
.cal .g{display:grid;grid-template-columns:repeat(7,1fr);gap:4px}.cal b,.cal u{aspect-ratio:1;border-radius:8px;display:grid;place-items:center;font-size:12px;font-weight:600;background:#EFE8DC}
.cal u{background:none}.cal .h1{background:#E3D5BF}.cal .h2{background:#D2B994}.cal .h3{background:#B98F5F}.cal .on{background:var(--ink);color:#fff;border-radius:0}.cal .on:nth-of-type(12){border-radius:8px 0 0 8px}.cal .on:nth-of-type(14){border-radius:0 8px 8px 0}
.cal p{margin:20px 0 0;font-size:17px;font-weight:700}
.paper{position:absolute;inset:0;background:var(--paper)}
.fan{display:flex;justify-content:center;padding-top:70px}.fan img{aspect-ratio:3/4;object-fit:cover;margin:0 -19px;border-radius:3px;box-shadow:0 8px 16px -6px rgba(40,26,10,.55);transform-origin:50% 120%}
.pickc{position:absolute;left:55px;top:186px;width:160px;border-radius:4px;box-shadow:0 18px 30px -12px rgba(40,26,10,.6)}
.flip{position:absolute;inset:0;background:#3a3129;perspective:900px}.flip img{position:absolute;left:0;top:60px;width:270px;height:360px;object-fit:cover}
.flip .t{transform-origin:0 50%;transform:rotateY(-58deg);box-shadow:-30px 0 40px rgba(0,0,0,.5);filter:brightness(.93)}
.full{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;object-position:top}
/* series frame (scripts/series_frame.py layout "big", /4) */
.ser{position:absolute;inset:0;background:var(--paper);text-align:center}
.chip{position:absolute;left:50%;top:13px;transform:translateX(-50%);font-size:8px;font-weight:600;color:var(--ink2);border:1px solid var(--ink2);border-radius:8px;padding:1px 6px;white-space:nowrap}
.ttl{position:absolute;left:0;right:0;top:29px;font-size:18.5px;font-weight:800;letter-spacing:-.4px}
.sph{position:absolute;left:26.5px;top:62.5px;width:217px;height:381px;border-radius:18px;background:#111113;padding:3px}
.sph .in{width:270px;height:480px;transform:scale(.7815);transform-origin:0 0;position:relative;overflow:hidden;border-radius:19px;background:var(--paper);text-align:left}
.foot{position:absolute;left:0;right:0;bottom:7px;font-size:10px;color:var(--ink2);line-height:1.25}.foot b{display:block;font-size:11.5px;color:var(--ink)}
/* feature cards */
.feat{position:absolute;inset:0;background:var(--paper)}.feat>small{position:absolute;left:18px;top:34px;font-size:11px;font-weight:700;letter-spacing:.08em;color:var(--ink2)}.feat>small em{letter-spacing:0;margin-left:4px}
.feat h4,.top{position:absolute;left:18px;top:56px;font-size:29px;font-weight:900;line-height:1.14;letter-spacing:-1.6px;white-space:nowrap}.top{top:40px}
.ph{position:absolute;aspect-ratio:9/19;background:#111113;border-radius:22px;padding:4px;box-shadow:0 22px 40px -18px rgba(40,26,10,.6)}.sc{position:relative;height:100%;border-radius:18px;overflow:hidden;background:var(--paper)}
.ph .wall{grid-template-columns:repeat(6,1fr);grid-auto-rows:27px}
.pop{position:absolute;aspect-ratio:3/4;object-fit:cover;border:3px solid #fff;border-radius:4px;box-shadow:0 10px 18px -6px rgba(40,26,10,.55)}
.hero{position:absolute;left:45px;top:150px;width:180px;border-radius:4px;box-shadow:0 26px 40px -14px rgba(40,26,10,.65)}
.ck{position:absolute;width:22px;height:22px;border-radius:50%;background:var(--oak);color:#fff;font-style:normal;font-weight:800;font-size:13px;display:grid;place-items:center}
.tagp{position:absolute;background:var(--oak);color:#fff;font-weight:800;font-size:13px;padding:6px 11px;border-radius:16px;white-space:nowrap;transform:rotate(5deg)}
.sel{position:absolute;left:8%;top:6%;width:68%;height:43%;border:2.5px dashed var(--oak);border-radius:4px}
.tk{position:absolute;left:128px;top:296px;background:#fff;border-radius:12px;padding:9px 13px 10px;font-weight:800;font-size:22px;letter-spacing:.05em;white-space:nowrap;transform:rotate(-5deg);box-shadow:0 12px 22px -8px rgba(40,26,10,.55)}.tk small{display:block;font-size:10px;color:var(--oak);letter-spacing:0}
.gb{position:absolute;left:150px;top:386px;background:var(--ink);color:#fff;font-size:12.5px;font-weight:600;line-height:1.35;padding:9px 12px;border-radius:14px 14px 4px 14px}
/* end card */
.end{position:absolute;inset:0;background:var(--paper);text-align:center}.ring{position:absolute;left:135px;top:168px}.ring i{position:absolute;left:-17px;top:-22px;width:34px;height:44px;background-size:cover;background-position:center;border:2px solid #fff;box-shadow:0 4px 8px -3px rgba(40,26,10,.5)}
.ic{position:absolute;left:99px;top:132px;width:72px;height:72px;border-radius:18px;box-shadow:0 8px 16px -6px rgba(40,26,10,.5)}
.end h4{position:absolute;left:0;right:0;top:304px;font-size:30px;font-weight:900;letter-spacing:-1.2px}.tst{position:absolute;left:30px;right:30px;top:404px;padding:9px 0;border-radius:10px;background:var(--ink);color:var(--paper);font-size:13.5px;font-weight:700;line-height:1.3}.newbk{position:absolute;left:112px;top:150px;width:60px;transform:rotate(-6deg);box-shadow:0 6px 10px -4px rgba(40,26,10,.6)}.cl.sm{font-size:21px;line-height:1.15;padding-top:28px;white-space:normal}
.end p{position:absolute;left:0;right:0;top:345px;font-size:16px;font-weight:600;line-height:1.3;color:var(--ink2)}
.gp{position:absolute;left:73px;top:410px;width:124px;height:38px;border-radius:7px;background:#111;color:#fff;display:flex;align-items:center;gap:8px;padding:0 10px;text-align:left;font-weight:600;font-size:14px;line-height:1.05}.gp small{display:block;font-size:8px;font-weight:400}.gp b{font-size:17px}
/* chat (generic messenger) */
.cl{position:absolute;z-index:2;left:0;right:0;top:0;height:92px;padding:38px 18px 0;background:var(--paper);font-size:31px;font-weight:900;letter-spacing:-1.4px;white-space:nowrap}
.chat{position:absolute;inset:92px 0 0;background:#E6E1D8;padding:0 12px;display:flex;flex-direction:column;overflow:hidden}.log{flex:1;min-height:0;display:flex;flex-direction:column;justify-content:flex-end;padding-bottom:10px}.log>div{flex:none}.old{opacity:.5}.hd{position:relative;z-index:1;flex:none;margin:0 -12px;padding:0 12px;background:#E6E1D8;height:42px;line-height:42px;font-size:17px;font-weight:700;color:#27313A}
/* r51: page turn (real book feel), three themes, 다듬기, 멍빌리지-style end */
.desk{position:absolute;inset:0;perspective:1100px}
.bk3 .lb{position:absolute;left:100%;top:40%;margin-left:8px;background:#fff;color:var(--ink);font-size:12px;font-weight:800;padding:4px 8px;border-radius:11px;white-space:nowrap;transform:rotate(5deg);box-shadow:0 6px 12px -6px rgba(0,0,0,.5)}
.c6{position:absolute;left:14px;right:14px;display:grid;grid-template-columns:repeat(3,1fr);gap:12px 10px}.c6 figure{margin:0}.c6 img{display:block;width:100%;aspect-ratio:3/4;object-fit:cover;border-radius:3px;box-shadow:0 10px 16px -8px rgba(40,26,10,.55)}.c6 figcaption{margin-top:5px;text-align:center;font-size:12px;font-weight:800;color:var(--ink)}
.bk3{position:absolute;left:18px;width:234px;height:312px;transform-style:preserve-3d;box-shadow:0 24px 40px -18px rgba(0,0,0,.7)}
.bk3 .under{position:absolute;inset:0;width:100%;height:100%;object-fit:cover}
.bk3 .cast{position:absolute;inset:0;background:linear-gradient(90deg,rgba(0,0,0,.42),rgba(0,0,0,.12) 45%,rgba(0,0,0,0) 70%)}
.bk3 u{position:absolute;top:2px;bottom:2px;right:-5px;width:5px;background:repeating-linear-gradient(90deg,#f3eee6 0 1px,#d9d1c4 1px 2px);border-radius:0 2px 2px 0}
.leaf{position:absolute;inset:0;transform-origin:0 50%;transform-style:preserve-3d}
.leaf img{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;border-radius:0 6px 6px 0}
.leaf i{position:absolute;inset:0;border-radius:0 6px 6px 0;background:linear-gradient(90deg,rgba(0,0,0,.28),rgba(0,0,0,0) 30%,rgba(255,255,255,.0) 70%,rgba(255,255,255,.35) 92%,rgba(0,0,0,.18))}
.st{position:absolute;transform:rotate(-9deg);box-shadow:0 18px 28px -12px rgba(40,26,10,.6)}.st img{display:block;width:100%;aspect-ratio:3/4;object-fit:cover;border-radius:3px}
.st span{position:absolute;left:100%;top:46%;margin-left:8px;background:#fff;color:var(--ink);font-size:12.5px;font-weight:800;padding:4px 9px;border-radius:12px;white-space:nowrap;box-shadow:0 6px 12px -6px rgba(40,26,10,.5)}
.etabs{display:flex;justify-content:space-around;height:30px;align-items:center;border-bottom:.8px solid var(--line);background:var(--paper);margin-top:18px}.etabs b{font-size:10px;font-weight:500;color:var(--ink2);padding:6px 0}.etabs .on{color:var(--ink);font-weight:800;border-bottom:2px solid var(--ink)}
.epg{display:block;width:86%;margin:10px auto 0;aspect-ratio:3/4;object-fit:cover;box-shadow:0 6px 14px -6px rgba(40,26,10,.5)}
.esel{position:absolute;left:12%;top:62px;width:76%;height:30%;border:2.5px solid var(--oak);border-radius:3px}
.etray{position:absolute;left:0;right:0;bottom:0;background:#fff;border-radius:14px 14px 0 0;padding:8px 8px 14px;box-shadow:0 -6px 14px -8px rgba(40,26,10,.4)}.etray small{display:block;font-size:9.5px;font-weight:700;margin-bottom:5px}
.etray div{display:flex;gap:4px}.etray i{flex:1;aspect-ratio:1;background-size:cover;background-position:center;border-radius:3px}.etray i:nth-child(2){outline:2.5px solid var(--oak)}
.ech{position:absolute;background:#fff;color:var(--ink);font-weight:800;font-size:13px;padding:7px 11px;border-radius:10px;white-space:nowrap;box-shadow:0 10px 18px -8px rgba(40,26,10,.55)}
.endk{position:absolute;inset:0;background:#141210;text-align:center;color:#F3EDE4}
.endk .ic{left:99px;top:132px}.endk h4{position:absolute;left:0;right:0;top:220px;font-size:30px;font-weight:900;letter-spacing:-1px;color:#E7B57E}
.endk p{position:absolute;left:0;right:0;top:268px;font-size:14.5px;font-weight:700;letter-spacing:-.4px;white-space:nowrap;color:#CFC6BA}.endk em{color:#E7B57E}
.endk .cta{position:absolute;left:0;right:0;top:340px;font-size:16px;font-weight:800;line-height:1.35}
/* r53: straight column, slot run, 다듬기 drawn on the frame, store screenshots, feature graphic */
.bk3.bl{filter:blur(1.8px);opacity:.7}.runfade{position:absolute;inset:0;background:linear-gradient(#2E2721,rgba(46,39,33,0) 24%,rgba(46,39,33,0) 76%,#2E2721)}
.ed{position:absolute;left:0;right:0;background:var(--paper)}.ed .tb{display:flex;align-items:center;gap:10px;height:34px;padding:0 12px;font-size:15px}.ed .tb b{flex:1}.ed .tb em{color:var(--ink);font-size:11px;font-weight:600;border:1.2px solid var(--ink2);border-radius:14px;padding:4px 10px}
.ed .tabs{display:flex;justify-content:space-around;height:30px;align-items:center;border-bottom:.8px solid var(--line)}.ed .tabs b{font-size:12px;font-weight:500;color:var(--ink2);padding:6px 0}.ed .tabs .on{color:var(--ink);font-weight:800;border-bottom:2.5px solid var(--ink)}
.ed .pa{position:relative;background:#E9E3D9;display:flex;justify-content:center;padding:10px 0}.ed .pa img{display:block;aspect-ratio:3/4;object-fit:cover;box-shadow:0 6px 14px -6px rgba(40,26,10,.5)}
.ed .sel{position:absolute;left:50%;top:21px;border:2.5px solid var(--oak);border-radius:2px}
.ed s{position:absolute;top:50%;margin-top:-13px;width:26px;height:26px;border-radius:50%;background:#fff;text-decoration:none;display:grid;place-items:center;font-size:16px;color:var(--ink);box-shadow:0 2px 6px rgba(0,0,0,.15)}.ed .rl{left:12px}.ed .rr{right:12px}
.ed kbd{position:absolute;left:50%;bottom:4px;transform:translateX(-50%);font:600 10px Pretendard,sans-serif;background:rgba(43,38,33,.75);color:var(--paper);padding:2px 8px;border-radius:9px}
.ed .cd{padding:8px 12px 0}.ed .acts{display:flex;gap:6px}.ed .acts span{flex:1;text-align:center;font-size:11px;font-weight:700;border:1.2px solid var(--line);border-radius:10px;padding:7px 0;background:#fff;white-space:nowrap}.ed .acts .on{background:var(--ink);color:var(--paper);border-color:var(--ink);flex:1.6}.ed .acts .del{color:#A3261B}
.ed small{display:block;font-size:10.5px;font-weight:700;margin:8px 0 5px}.ed .tray{display:flex;gap:5px}.ed .tray i{flex:1;aspect-ratio:1;background-size:cover;background-position:center;border-radius:3px}.ed .tray i:nth-child(2){outline:2.5px solid var(--oak)}
.st9{background:var(--paper)}.sh{position:absolute;left:18px;right:14px;top:30px;z-index:3}.sh h3{margin:0;font-size:29px;font-weight:900;line-height:1.16;letter-spacing:-1.4px;white-space:nowrap}.sh p{margin:8px 0 0;font-size:12.5px;color:var(--ink2);font-weight:600}
.s1wall{position:absolute;left:0;right:0;top:132px;bottom:0;overflow:hidden}.s1wall:after{content:"";position:absolute;inset:0;background:linear-gradient(var(--paper),rgba(244,239,231,.2) 30%,rgba(24,17,10,.35))}
.s1cov{position:absolute;left:50px;top:180px;width:170px;border-radius:3px;box-shadow:0 30px 44px -14px rgba(20,12,4,.75)}
.pk{position:absolute;left:14px;right:14px;top:150px;background:#fff;border-radius:16px;padding:12px;box-shadow:0 18px 30px -16px rgba(40,26,10,.5)}.pkh b{display:block;font-size:15px}.pkh span{font-size:11px;color:var(--ink2)}
.pkg{display:grid;grid-template-columns:repeat(5,1fr);gap:3px;margin-top:10px}.pkg i{aspect-ratio:1;background-size:cover;background-position:center;opacity:.3;filter:grayscale(.6)}.pkg i.k{opacity:1;filter:none;outline:2.5px solid var(--oak);outline-offset:-2.5px}
.pill2{margin:12px auto 2px;width:max-content;background:var(--ink);color:var(--paper);font-weight:800;font-size:15px;padding:8px 16px;border-radius:20px}
.shelf{position:absolute;left:24px;top:150px;width:222px;height:300px;object-fit:cover;object-position:top;border-radius:14px;box-shadow:0 18px 30px -16px rgba(40,26,10,.5)}.newbk2{position:absolute;left:116px;top:273px;width:49px;transform:rotate(-6deg);box-shadow:0 6px 10px -4px rgba(40,26,10,.6)}
.gcov{position:absolute;left:34px;top:160px;width:128px;border-radius:3px;transform:rotate(-4deg);box-shadow:0 22px 34px -14px rgba(20,12,4,.7)}
.tk2{position:absolute;left:104px;top:262px;background:#fff;border-radius:12px;padding:10px 14px;font-weight:800;font-size:24px;letter-spacing:.05em;transform:rotate(4deg);white-space:nowrap;box-shadow:0 14px 24px -10px rgba(40,26,10,.55)}.tk2 small{display:block;font-size:11px;color:var(--oak);letter-spacing:0}
.gmsg{position:absolute;left:26px;right:20px;top:370px;background:var(--ink);color:#fff;font-size:12.5px;font-weight:600;line-height:1.45;padding:11px 14px;border-radius:16px 16px 16px 4px}.gmsg span{color:#CFC6BA;font-weight:500}
.fgx{width:512px;height:250px}.fg1,.fg2{position:absolute;inset:0;overflow:hidden;background:var(--paper)}
.fg1 .fic{position:absolute;left:34px;top:44px;width:60px;height:60px;border-radius:15px;box-shadow:0 8px 16px -6px rgba(40,26,10,.5)}.fg1 h4{position:absolute;left:34px;top:116px;font-size:32px;font-weight:900;letter-spacing:-1.2px}.fg1 p{position:absolute;left:34px;top:162px;font-size:13px;font-weight:700;color:var(--ink2);white-space:nowrap}
.fb{position:absolute;width:68px;aspect-ratio:3/4;object-fit:cover;border-radius:2px;box-shadow:0 16px 24px -10px rgba(40,26,10,.6);top:72px!important}
.fg2 .wall{grid-template-columns:repeat(15,1fr)}.fsh{position:absolute;inset:0;background:linear-gradient(90deg,rgba(24,17,10,.88) 38%,rgba(24,17,10,.25))}.fcov{position:absolute;right:64px;top:28px;width:146px;border-radius:3px;box-shadow:0 24px 36px -12px rgba(0,0,0,.8)}
.fg2 h4{position:absolute;left:34px;top:72px;color:#fff;font-size:34px;font-weight:900;line-height:1.15;letter-spacing:-1.2px}.fg2 h4 em{color:#F2C894}
/* r54: open spreads */
.sp{position:absolute;box-shadow:0 18px 30px -14px rgba(0,0,0,.65)}.sp.shut{box-shadow:none}
.sp .lp{position:absolute;left:0;top:0;width:50%;height:100%;object-fit:cover;border-radius:4px 0 0 4px}
.sp .rp{position:absolute;left:50%;top:0;width:50%;height:100%;perspective:900px;transform-style:preserve-3d}
.sp .rp .under{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;border-radius:0 4px 4px 0}
.sp.shut .rp{box-shadow:0 18px 30px -14px rgba(0,0,0,.65)}
.sp:not(.shut):after{content:"";position:absolute;left:44%;width:12%;top:0;bottom:0;background:linear-gradient(90deg,rgba(0,0,0,0),rgba(0,0,0,.22) 50%,rgba(0,0,0,0));pointer-events:none}
.sp .rp u{position:absolute;top:2px;bottom:2px;right:-4px;width:4px;background:repeating-linear-gradient(90deg,#f3eee6 0 1px,#d9d1c4 1px 2px);border-radius:0 2px 2px 0}
.sp .rp .cast{position:absolute;inset:0;background:linear-gradient(90deg,rgba(0,0,0,.42),rgba(0,0,0,.1) 50%,rgba(0,0,0,0) 75%)}
.sl{position:absolute;left:-2px;top:-9px;z-index:4;background:#fff;color:var(--ink);font-size:10.5px;font-weight:800;padding:2px 7px;border-radius:9px;white-space:nowrap;box-shadow:0 4px 10px -4px rgba(0,0,0,.5)}
.sp.shut .sl{left:auto;right:calc(50% + 8px);top:44%}
.bk3 .lb.lf{left:auto;right:100%;margin:0 8px 0 0;transform:none}
.fsp{position:absolute;left:262px;top:40px;width:148px;height:197px;transform:rotate(-3deg)}.fsp .sp{left:0;top:0}
.fg2 .fcov{right:auto;left:372px;top:22px;width:118px;transform:rotate(4deg)}
.fg2 h4{top:58px!important;font-size:38px!important}.fid{position:absolute;left:34px;top:168px;display:flex;align-items:center;gap:9px;color:#F3EDE4;font-weight:800;font-size:16px}.fid img{width:34px;height:34px;border-radius:9px}
.day{margin:8px auto 12px;width:max-content;font-size:12px;color:#fff;background:rgba(39,49,58,.3);border-radius:12px;padding:3px 12px}
.m{display:flex;flex-wrap:wrap;align-items:flex-end;gap:5px;margin-bottom:14px}.m s{flex-basis:100%;text-decoration:none;font-size:12px;color:#27313A}.m span{background:#fff;color:#1F2429;border-radius:16px;padding:10px 14px;font-size:21px;font-weight:600;line-height:1.3;max-width:196px}
.m time{font-size:9.5px;color:#52606C}.m.r{flex-direction:row-reverse}.m.r span{background:var(--ink);color:#fff}
.m .bk{font-size:13px;width:176px;padding:8px 10px 10px}.m .bk img{display:block;width:100%;aspect-ratio:4/3;object-fit:cover;object-position:top;border-radius:9px;margin-bottom:7px}.m .bk b{font-size:15px}
"""


def strip(k: str, title: str, frames: list) -> str:
    return f'<h2>{title}</h2><div class="strip" id="{k}">' + "".join(f'<div class="fr" id="{k}{i}">{h}</div>' for i, (_, _, _, h) in enumerate(frames, 1)) + "</div>"


(HERE / "index.html").write_text(
    f'<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>r54 reel frames</title><style>{CSS}</style>'
    + strip("a", f"A · {N}번째 그냥 시켜본 것", A)
    + '<h2>B · 스토어 스크린샷</h2><div class="strip" id="b">' + "".join(f'<div class="fr st9" id="{i}">{h}</div>' for i, _, _, _, h in S) + "</div>"
    + strip("c", "C · 공감 상황", C)
    + '<h2>그래픽 이미지</h2><div class="strip" id="f">' + "".join(f'<div class="fr fgx" id="{i}">{h}</div>' for i, _, h in F) + "</div>"
    + "<script>document.fonts.ready.then(()=>Promise.all([...document.images].map(i=>i.decode().catch(()=>0)))).then(()=>window.__ready=true)</script>",
    encoding="utf-8")

# ---- review sheet ----
INFO = {
    "a": (f"A · lab 시리즈 릴스 「{N}번째 그냥 시켜본 것」", "추천", "약 18초",
          "지금까지 lab 앱 글과 같은 틀이에요. 폰 틀 안에 앱이 실제로 책을 만드는 과정을 넣고, 화면 아래에 한 줄씩만 얹어요. 5초에 테마 6가지 표지가 한 줄로 흘러가다 잡지 · 여백의 책 · 앨범에서 멈추고, 그 자리에서 세 권이 동시에 열려요(7초). 끝 3.5초는 멍빌리지처럼 앱 아이콘 끝 화면이에요.",
          f"{N}번째 그냥 시켜본 것: 여행 한 권\n\n여행 다녀오면 사진이 수천 장인데, 고르기가 귀찮아서 그대로 쌓여만 있었어요.\n그래서 날짜만 고르면 알아서 책으로 만들어 달라고 시켜 봤어요.\n\n다녀온 날짜를 누르면 그날 사진과 영상 중에 잘 나온 것만 자동으로 골라요.\n책 모양 6가지 중에 하나를 고르면 표지부터 한 장씩 넘겨 보는 책 한 권이 돼요.\n마음에 안 드는 곳은 사진, 문구, 틀, 글꼴까지 직접 다듬을 수 있고, 다 된 책은 코드로 선물할 수 있어요.\n\n프로필 링크에서 테스터로 먼저 써 볼 수 있어요. 많이 써 주시면 진짜 출시해요.\n\n#여행사진 #포토북 #사진정리 #여행기록",
          "책에 나오는 여행지에 맞춰 골라요. 견본 책 「여행 한 권」(섬·항구·노을)이면 느린 우쿨렐레나 보사노바 같은 휴가 느낌 연주곡. 쪽이 넘어갈 때 종이 넘기는 소리를 얹어요.",
          "앱 실제 화면 녹화: 달력 · 사진 고르기 · 테마 고르기 · 다듬기 (에뮬레이터에 견본 사진을 넣고 한 번에 녹화). 세 권 동시 넘김은 앱의 테마 미리 보기 견본 쪽(theme_preview.dart, 이 시안의 그림과 같은 쪽)을 앱의 책 엔진으로 그린 뒤, 종이가 휘며 넘어가는 장면을 따로 만들어 얹어요. 틀은 scripts/series_frame.py."),
    "b": ("B · 스토어 영상 · 광고 (Play 등록정보)", "", "약 22초",
          "문제 한 장(사진 2,295장) → 책으로 바뀜 → 세 권이 동시에 넘어감 → 01~04 두 줄 카드 → 끝 화면. 폰 밖으로 사진, 표지, 바꿀 것, 선물 코드가 튀어나와요. 컷은 2번(6초, 19초)만. 스토어 영상판은 B2(책)에서 시작해요.",
          "사진 2,295장, 언제 다 골라요?\n\n여행 한 권은 다녀온 날짜만 고르면 폰에 쌓인 사진에서 잘 나온 것만 자동으로 골라 넘겨 보는 책 한 권으로 만들어요.\n\n01 날짜만 누르면 자동으로 골라 줘요\n02 모양을 고르면 쪽이 알아서 짜여요\n03 마음에 안 드는 곳은 직접 다듬어요\n04 코드만 보내면 책이 선물이 돼요\n\n지금은 프로필 링크에서 테스터로 먼저 써 볼 수 있어요.\n\n#여행사진 #포토북 #사진정리 #여행선물",
          "또렷한 박자가 있는 밝은 연주곡. 카드가 바뀌는 4번에 박자를 맞추고, 쪽 넘기는 소리와 코드가 튀어나올 때 '톡' 소리.",
          "A와 같은 앱 녹화 + 다듬기 네 장면(사진 바꾸기 · 문구 고치기 · 틀 옮기기 · 글꼴 바꾸기), 선물 코드 화면 녹화. 세 권 넘김과 테마 6가지 표지는 A와 같은 견본 쪽. 폰 틀, 튀어나오는 사진·표·말풍선, 글자는 코드로 그려요."),
    "c": ("C · 공감 상황 릴스 (같은 주에 한 번 더)", "", "약 18초",
          "물음표 하나만 남은 엄마와의 대화방에서 시작해 여섯 달을 되감아요. 촬영 없이 그린 대화방과 글자만 써요. 앱은 8.5초에 '책으로 보낸 말풍선'으로 처음 나오고, 그 표지(여백의 책)가 화면 가득 커지며 진짜 책처럼 열려요. 선물한 책은 한 권이라 여기만 한 권이 열려요.",
          "사진 보내 준다고 한 지 여섯 달째.\n\n2,295장을 고를 엄두가 안 나서, 날짜만 고르고 책으로 만들어 보냈어요.\n\n여행 한 권 · 날짜만 골라, 내 여행을 책 한 권으로\n프로필 링크에서 테스터로 먼저 써 볼 수 있어요.\n\n#여행사진 #사진정리 #엄마카톡 #포토북",
          "앞 8초는 음악 없이 메시지 알림 소리만(톡, 톡). 책을 보내는 순간부터 따뜻한 피아노 한 소절, 표지가 열릴 때 종이 소리.",
          "대화방·사진 벽은 코드로 그려요. 표지 열기 3초는 A와 같은 견본 쪽 넘김을 써요. 끝 화면은 A와 같아요."),
}
SETS = {"a": A, "b": None, "c": C}
BOR = {"a": "구조를 빌려 온 곳: lab 시리즈 틀(스탠드 스크린 · 멍빌리지 릴스, 끝 화면은 멍빌리지) + FindPenguins 「67,789장」의 숫자 하나 훅 + Popsa의 '문제 → 바로 결과' 순서.",
       "b": "구조를 빌려 온 곳: 위치 wich(01~04 두 줄 카드, 튀어나오는 요소) + FindPenguins · 퍼블로그(책 넘기는 장면이 주인공) + Popsa(문제 → 결과 → 방법).",
       "c": "구조를 빌려 온 곳: Chatbooks 「Real Moms」(앞 2/3은 상황, 앱은 끝에 잠깐) + FindPenguins(가족한테 보여 줄 사진이 너무 많다는 이유 한 줄). 배우 대신 대화방."}
VCSS = """
/* VOICE everyday  IDEA storyboard review sheet  PICTURE reel key frames  COLOUR app paper/ink/brown  TYPE system sans  LAYOUT one plain column, 2-up frames */
:root{color-scheme:light dark;--bg:light-dark(#f3efe8,#1c1916);--ink:light-dark(#2a2420,#eee8e0);--sub:light-dark(#6b625a,#b3aa9f);--card:light-dark(#fff,#2a2622);--acc:#9a6b45}
:root[data-theme=light]{color-scheme:light}:root[data-theme=dark]{color-scheme:dark}
*{box-sizing:border-box;min-width:0}
body{background:var(--bg);color:var(--ink);font:16px/1.55 system-ui,sans-serif;overflow-x:clip;word-break:keep-all;margin:0}
.band{padding-block:20px;padding-left:max(5vw,16px,env(safe-area-inset-left,0px));padding-right:max(5vw,16px,env(safe-area-inset-right,0px));max-width:560px;margin:0 auto}
h1{font-size:30px;line-height:1.15;margin:0 0 8px}h2{font-size:22px;line-height:1.25;margin:0 0 6px}h3{font-size:16px;margin:24px 0 8px}
h2 i{font-style:normal;font-size:12px;background:var(--acc);color:#fff;border-radius:6px;padding:2px 8px;margin-left:6px;vertical-align:3px}
.rec{color:var(--sub);margin:0 0 4px}
.grid{display:grid;grid-template-columns:1fr 1fr;gap:18px 12px;margin-top:14px}
figure{margin:0}.fgf{margin:10px 0 16px}.fgf img{aspect-ratio:1024/500!important}figure img{display:block;width:100%;height:auto;aspect-ratio:9/16;border-radius:12px;box-shadow:0 2px 10px rgba(0,0,0,.16)}
figcaption{font-size:13.5px;line-height:1.45;margin-top:8px}figcaption b{display:block;font-size:13px;color:var(--acc)}figcaption q{display:block;font-weight:700;quotes:none;margin:2px 0}figcaption span{color:var(--sub)}
pre{white-space:pre-wrap;font:14px/1.6 system-ui,sans-serif;background:var(--card);border-radius:12px;padding:12px 14px;margin:8px 0 0}
p{margin:6px 0}li{margin-bottom:8px}table{border-collapse:collapse;font-size:14px;width:100%}td,th{text-align:left;vertical-align:top;padding:6px 8px 6px 0;border-top:1px solid color-mix(in srgb,var(--sub) 35%,transparent)}
"""
v = [f'<title>여행 한 권 릴스 5차</title>\n<meta name="claude:viewport-fit-sides" content="cover">\n<style>{VCSS}</style>',
     '<div class="band"><h1>여행 한 권 출시 릴스 2편 + 스토어 이미지 (5차)</h1><p class="rec">아직 영상이 아니라 장면 그림이에요. 사진은 앱에 든 견본 사진, 책 쪽은 앱의 테마 미리 보기 견본 쪽을 앱의 책 엔진으로 그린 거예요. 1차(r50) ~ 4차(r53)는 비교할 수 있게 그대로 두었어요. 숫자 2,295장과 31장은 자리만 잡아 둔 것이라 실제 녹화에 나온 숫자로 바꿔요.</p></div>']
for k, fr in SETS.items():
    if fr is None:  # B = store images at their real proportions
        figs = "".join(f'<figure class="sto"><img src="{i}.png" alt="{lab} {w}" loading="lazy"><figcaption><b>{lab}</b><q>{w}</q><span>{d}</span></figcaption></figure>' for i, lab, w, d, _ in S)
        fgs = "".join(f'<figure class="fgf"><img src="{i}.png" alt="{lab}" loading="lazy"><figcaption><b>{lab}</b></figcaption></figure>' for i, lab, _ in F)
        v.append(f'<section class="band"><h2>B · Play 스토어 스크린샷 7장 + 그래픽 이미지</h2><p class="rec">1080×1920(9:16) 세로 7장, 폰 틀 없이. 순서는 references/app-ad-reels.md 「스토어 스크린샷 패턴」대로: 약속 → 고르기 → 테마 → 결과(넘겨 보는 책) → 다듬기 → 책장 · 꺼내기 → 선물. 1번은 명사형(확정), 2~7번은 해요체 그대로예요.</p>'
                 f'<p class="rec">폰 틀은 안 썼어요. 스토어 썸네일은 작게 보여서 폰 틀 테두리만큼 화면이 작아지고, 릴스와 같은 「화면을 크게 그리기」로 맞추는 게 한눈에 더 잘 읽혀요. 대신 앱 화면 조각(고른 사진 · 다듬기 · 책장)은 실제 앱 모양 그대로 그려 앱이라는 게 보이게 했어요.</p>'
                 f'<div class="grid">{figs}</div><h3>그래픽 이미지 1024×500 (2안을 다듬음)</h3>{fgs}'
                 f'<p class="rec">그래픽 이미지는 Play 맨 위 큰 그림이에요. 가장자리에는 중요한 것을 두지 않았고, 「다운로드」 같은 말은 넣지 않았어요(Play 규칙).</p></section>')
        continue
    t, rec, dur, what, capt, music, raw = INFO[k]
    figs = "".join(f'<figure><img src="{k}{i}.png" alt="{k.upper()}{i} {w}" loading="lazy"><figcaption><b>{k.upper()}{i} · {s}초</b><q>{w}</q><span>{mv}</span></figcaption></figure>' for i, (s, mv, w, _) in enumerate(fr, 1))
    v.append(f'<section class="band"><h2>{t}{"<i>추천</i>" if rec else ""}</h2><p class="rec">{dur} · {what}</p><div class="grid">{figs}</div>'
             f'<p class="rec">{BOR[k]}</p><h3>글 초안</h3><pre>{capt}</pre><h3>음악</h3><p>{music}</p><h3>필요한 재료</h3><p>{raw}</p></section>')
v.append(f"""<section class="band"><h2>이번에 바뀐 것 (5차, 운영자 의견)</h2><ol>
<li>책이 열리면 <b>펼침면</b>(왼쪽 쪽 + 오른쪽 쪽)으로 보여요. 세로로 긴 표지 세 권보다 낮고 넓어요. 한 권마다 표지 → 넘김 → 2–3쪽 펼침 → 넘김 → 4–5쪽 펼침, 두 번 넘겨 다섯 쪽: 테마 미리 보기 견본 5쪽 그대로예요. 세 권이 같은 박자로 해요(A5 ~ A9).</li>
<li>흘러가는 표지(A4)와 멈춘 세 권(A5)은 가운데 선 오른쪽에 놓여서, 멈춘 자리에서 표지가 왼쪽으로 열려요. 이름표는 비어 있는 왼쪽에 붙였어요.</li>
<li>스토어 4번도 세 권 펼침면, C의 선물 책도 한 권 펼침면(표지 → 2–3쪽 → 4–5쪽)이에요.</li>
<li>스토어 1번은 명사형 「날짜만 고르면 / 책 한 권」(확정). 2~7번은 해요체로 두었어요. 1번만 명사로 끝나도 어색하지 않아요: 1번은 표어, 나머지는 설명이라 한국 앱 스토어에서도 흔한 짜임이에요(스냅스 · 찍스도 제목은 명사, 설명은 문장).</li>
<li>그래픽 이미지는 2안만 다듬었어요: 1번 스크린샷과 같은 말 「날짜만 고르면 / 책 한 권」, 앱 아이콘과 이름, 오른쪽에 표지와 펼침면.</li>
<li>스토어 7장 그대로, 폰 틀 없이. 홍보 영상은 이번엔 빼요(나중에 A 영상으로).</li></ol></section>
<section class="band"><h2>남의 광고는 어떤 말투였나</h2>
<table><tr><th>어디</th><th>말투</th><th>예</th></tr>
<tr><td>위치 wich 릴스</td><td>해요체</td><td>「지도 위에 모여요」 「지도가 따라와요」 「채널로 모아요」</td></tr>
<tr><td>퍼블로그 광고</td><td>명사 제목 + 하세요</td><td>「고급 커버에 … 프로포토북」 「간직하세요」 「검색해보세요」</td></tr>
<tr><td>Google 포토 스토어</td><td>하세요</td><td>「확보하세요」 「제거하세요」 「떠올려보세요」</td></tr>
<tr><td>스냅스 · 찍스 스토어</td><td>명사로 끝남</td><td>「놀랍도록 쉬운 편집」 「오전 주문 오후 도착」 「3분 완성 고화질 포토북」</td></tr>
<tr><td>Popsa 짧은 설명</td><td>명사로 끝남</td><td>「단 5분 만에 포토북 … 제작」</td></tr></table>
<p>큰 회사 광고는 「~하세요」로 시키거나 명사로 끝내요. 해요체는 작은 앱 계정(wich)에서 봤어요. 명령형과 명사형이 더 잘 된다는 숫자는 없었어요(큰 조회수는 광고비).</p>
<p><b>추천:</b> 릴스는 해요체 그대로. lab 계정 목소리가 해요체이고, 화면 글이 상황을 말하는 문장(「날짜만 골랐어요」)이라 시키는 말보다 덜 광고 같아요. 스토어 스크린샷(다음 판)은 짧게 명사로 끝내는 것도 같이 그려 볼게요(예: 「날짜만 고르면 책 한 권」).</p></section>
<section class="band"><h2>추천: 스토어 이미지를 먼저 마무리, 그다음 A, C는 같은 주에</h2>
<p>스토어 이미지는 영상 재료 없이 이 시안에서 마무리할 수 있어요(2 · 5 · 6번만 실제 앱 캡처로 바꾸면 돼요). A와 C는 견본 쪽 펼침 · 넘김 애니메이션 하나를 같이 써요.</p></section>
<section class="band"><h2>정해 주실 것</h2><ol>
<li>A의 열리는 부분이 A5 ~ A9 다섯 장면(멈춤 → 표지 넘김 → 2–3쪽 → 넘김 → 4–5쪽), 약 5.3초예요. 길이가 괜찮을까요? 줄이면 4–5쪽 멈춤(A9)을 0.5초로 줄여요.</li>
<li>스토어 4번은 세 권 펼침면이 작아요(한 쪽 너비가 화면의 30%). 세 권 대신 한 권을 크게 넘기는 쪽이 스토어 썸네일에선 더 잘 보일 수 있어요. 세 권 그대로 갈까요?</li>
<li>그래픽 이미지의 말을 1번 스크린샷과 같게 「날짜만 고르면 / 책 한 권」으로 맞췄어요. 괜찮을까요?</li></ol></section>
<section class="band"><h2>만들기 전에 확인할 것</h2><ol>
<li>2,295장 · 31장은 실제 녹화한 숫자로 바꿔요. 영상 속 숫자와 글의 숫자가 같아야 해요.</li>
<li>다듬기 화면은 시안에선 그림이에요. 녹화 때 실제 다듬기 화면(단계 이름: 표지 · 색 · 글자 · 문구 · 사진 · 확인)으로 바꿔요. 확정한 책은 사진을 바꾸거나 뺄 수 없으니 확정 전 책으로 녹화해요.</li>
<li>스토어 6번 책장은 예전 캡처(발리 · 제주 책장)에 새 책을 얹은 그림이에요. 마무리 때 「여행 한 권」 책이 꽂힌 실제 책장 화면으로 바꿔요.</li><li>스토어 2번 고른 사진 화면과 5번 다듬기 화면은 앱 화면을 줄여 그린 거예요. 마무리 때 실제 화면 캡처로 맞춰요(글자 · 단추 이름은 앱 그대로 썼어요).</li><li>앱이 보내는 선물 문자는 「여행 책 「$제목」를 선물해요」로 받침과 상관없이 「를」이에요. 제목이 「여행 한 권」이면 「여행 한 권」를이 돼요. 시안은 「을」로 썼고, 앱 문구(gift_code.dart giftMessage)는 따로 고쳐야 해요.</li>
<li>선물 코드는 7일 뒤 끝나요. 영상 속 코드는 지어낸 코드로 써요.</li>
<li>공개 뒤에는 끝 화면 테스터 줄 자리에 Google Play 배지와 「Play 스토어에서 '여행 한 권'」.</li>
<li>견본 사진은 Pexels 사진이에요(광고에 써도 됨, 정면 얼굴 없음). 출처는 app/assets/samples/SOURCES.md.</li>
<li>앱 코드 주석 몇 곳은 아직 「테마 7개」라고 적혀 있어요(choose_theme.dart 첫 줄). 고를 수 있는 건 6개(plan_check.dart pickableThemes).</li></ol></section>""")
(HERE / "view.html").write_text("\n".join(v), encoding="utf-8")
print("ok", len(A), len(S), len(C), len(F))
