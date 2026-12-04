"""R49 upload progress + gift card image mockups: writes index.html (phones, 1 CSS px = 1 dp) and view.html (review sheet).
Run: python build.py && python shot.py"""
import pathlib

HERE = pathlib.Path(__file__).resolve().parent
A = "../../app/assets"
ICON = "../../app/android/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
CODE = "K7Q-4MX"
UNTIL = "12월 11일까지"
LINK = "https://play.google.com/store/apps/details?id=kr.dot.tripbook"

P = {
    "left": "M15 5l-7 7 7 7", "x": "M6 6l12 12M18 6L6 18", "plus": "M12 5v14M5 12h14", "check": "M5 12l5 5 9-10",
    "gear": "M12 9a3 3 0 100 6 3 3 0 000-6zM12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2",
    "grid": "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z",
    "gift": "M4 11h16v9H4zM3 7h18v4H3zM12 7v13M12 7c-1.5-3.2-5-3.4-5-1.2S10 7 12 7zM12 7c1.5-3.2 5-3.4 5-1.2S14 7 12 7z",
    "copy": "M9 9h11v11H9zM5 15H4V4h11v1", "share": "M12 15V4M8 8l4-4 4 4M5 13v7h14v-7", "paste": "M9 4h6v3H9zM9 5H6v15h12V5h-3",
    "search": "M11 4.5a6.5 6.5 0 100 13 6.5 6.5 0 000-13zM16 16l4.5 4.5", "menu": "M4 7h16M4 12h16M4 17h16",
    "back": "M21 5H9l-6 7 6 7h12zM12 9l6 6M18 9l-6 6", "shift": "M12 4l8 9h-4v7H8v-7H4z", "enter": "M19 5v9H6M10 10l-4 4 4 4",
}


def ic(name: str, size: int = 20, w: float = 2, color: str = "currentColor") -> str:
    return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"><path d="{P[name]}"/></svg>'


SB = '<div class="sb"><span>9:41</span><i></i></div>'
GBAR = '<div class="gbar"></div>'


def phone(inner: str, cls: str = "") -> str:
    return f'<div class="phone {cls}">{SB}{inner}{GBAR}</div>'


def cover(w: int, photo: str = f"{A}/samples/s07.jpg", title: str = "캐나다", date: str = "2026. 9. 12 – 9. 20", rib: bool = False, blank: bool = False, raw: bool = False) -> str:
    img = "" if blank else f'<img src="{photo}">'
    dt = f'<div class="dt">{date}</div>' if date and not blank else ""
    r = '<div class="grib">선물</div>' if rib else ""
    return f'<div class="bk" style="width:{w}px">{r}<div class="pg{" blank" if blank else " raw" if raw else ""}">{img}{dt}{"" if raw else f"<div class=ti>{title}</div>"}</div></div>'


# ------------------------------------------------------------------ 1. upload
BEHIND = f'<div class="behind">{cover(296)}</div><div class="dim"></div>'
WAIT = "다 올라가면 선물 코드가 나와요. 이 화면에서 잠시만 기다려 주세요."

u0 = phone(f"""{BEHIND}<div class="dlg"><h4>책을 올리는 중이에요</h4>
<div class="up">{cover(54)}<div><b>캐나다 · 32쪽</b><div class="bar"><i style="width:40%"></i></div><span><em>18</em> / 45MB</span></div></div>
<p class="fine" style="margin-top:14px">{WAIT}</p>
<div class="act"><u>취소</u></div></div>""")


def steps(on: int) -> str:
    names = ["책 묶기", "올리기", "선물 코드"]
    cell = lambda i: f'<span class="{"on" if i == on else ""}">{ic("check", 13, 2.4, "#9A6F45") if i < on else "<i></i>"}{names[i]}</span>'
    return f'<div class="steps">{cell(0)}<s></s>{cell(1)}<s></s>{cell(2)}</div>'


def up_a(title: str, mb: int, pct: int, on: int, fine: str) -> str:
    return phone(f"""{BEHIND}<div class="dlg"><h4>{title}</h4>
<div class="upa">{cover(54)}<div class="t"><b>캐나다 · 32쪽</b><span><em>{mb}</em> / 45MB</span></div><div class="pc">{pct}<small>%</small></div></div>
<div class="bar big"><i style="width:{pct}%"></i></div>{steps(on)}
<p class="fine" style="margin-top:14px">{fine}</p>
<div class="act"><u>취소</u></div></div>""")


ua1 = up_a("책을 올리는 중이에요", 18, 40, 1, WAIT)
ua2 = up_a("거의 다 됐어요", 45, 100, 2, "선물 코드를 만들고 있어요.")

ub = phone(f"""{BEHIND}<div class="dlg"><h4>책을 올리는 중이에요</h4>
<div class="fill">{cover(120)}<div class="top" style="clip-path:inset(60% 0 0 0)">{cover(120)}</div><div class="lv" style="top:60%"></div></div>
<div class="ctr"><div class="pc">40<small>%</small></div><span class="mb">캐나다 · 32쪽 · <em>18</em> / 45MB</span></div>
<p class="fine" style="margin-top:14px">{WAIT}</p>
<div class="act"><u>취소</u></div></div>""")

uc = phone(f"""<div class="scr center"><div style="height:44px"></div><div class="gfrom">민지 님이 보내는 책</div><h3>책을 올리는 중이에요</h3>
<div style="margin-top:26px">{cover(170, rib=True)}</div><div class="meta">캐나다 · 32쪽 · 45MB</div>
<div class="pc" style="margin-top:26px">40<small>%</small></div><div class="bar big" style="width:220px;margin-top:12px"><i style="width:40%"></i></div>
<div class="st"><em>18</em> / 45MB</div>
<div class="ft"><div class="btn ghost">취소</div><p>다 올라가면 선물 코드가 나와요.</p></div></div>""")

# ------------------------------------------------------------------ 2. the card (4:5)
HOW = "<b>여행 한 권</b> 앱 → <b>[선물 받기]</b>"
CANADA = dict(photo=f"{A}/samples/s07.jpg", title="캐나다", date="2026. 9. 12 – 9. 20")
BALI = dict(photo=f"{A}/samples/s01.jpg", title="발리", date="2026. 5. 1 – 5. 8")


def from_line(giver: str) -> str:
    return f"{giver} 님이 보낸 책" if giver else "선물 받은 책"


def card_a(giver: str = "민지", bk: dict = CANADA, pages: int = 32, code: str = CODE, cls: str = "card") -> str:
    return f"""<div class="{cls}"><div class="from">{from_line(giver)}</div>{cover(156, rib=True, **bk)}<div class="mt">{bk["title"]} · {pages}쪽</div>
<div class="band"><small>선물 코드</small><div class="code">{code}</div><p class="how">{HOW}에 넣어 주세요 · {UNTIL}</p></div></div>"""


def card_b(cls: str = "card") -> str:
    return f"""<div class="{cls} tk2"><div class="tkt"><div class="from">{from_line("민지")}</div>{cover(120, rib=True, **CANADA)}<div class="mt">캐나다 · 32쪽</div>
<div class="cutl"></div><small>선물 코드</small><div class="code">{CODE}</div><p class="how">{UNTIL} 받을 수 있어요</p></div>
<p class="how">{HOW}에 넣어 주세요</p></div>"""


def card_c(cls: str = "card") -> str:
    return f"""<div class="{cls} cf"><div class="hd3">{cover(112, rib=True, **CANADA)}<div><div class="from">{from_line("민지")}</div><h5>캐나다</h5><span>32쪽</span></div></div>
<div class="cb"><small>선물 코드</small><div class="code">{CODE}</div><p class="how">{UNTIL} 받을 수 있어요</p></div>
<ol><li><i>1</i><span><b>여행 한 권</b> 앱 열기</span></li><li><i>2</i><span><b>[선물 받기]</b> 누르기</span></li><li><i>3</i><span>선물 코드 넣기</span></li></ol></div>"""


ca = card_a(cls="phone card")
ca2 = card_a("", BALI, 24, "T3H-9WR", cls="phone card")
cb = card_b("phone card")
cc = card_c("phone card")

# ------------------------------------------------------------------ 3. chat
MSG_REC = f"""<p>여행 책 「캐나다」를 선물해요.</p><p>선물 코드: <b>{CODE}</b></p><p>여행 한 권 앱의 [선물 받기]에 코드를 넣어 주세요. ({UNTIL})</p><p>앱이 없다면 여기서 받아 주세요.<br><a>{LINK}</a></p>"""
INP = f'<div class="inp"><i>{ic("plus", 18, 1.9)}</i><u></u></div>'
OG = f'<div class="og"><div class="im"><img src="{ICON}"></div><div class="tx"><b>여행 한 권 - Google Play 앱</b><span>여행 사진을 책 한 권으로 엮어 드려요.</span><em>play.google.com</em></div></div>'
DAY = '<div class="day">2026년 12월 4일 금요일</div>'


def hd(name: str) -> str:
    return f'<div class="hd">{ic("left", 24, 1.9)}<b>{name}</b>{ic("search", 22, 1.9)}{ic("menu", 22, 1.9)}</div>'


def said(*parts: str, time: str = "오후 1:54") -> str:
    out = []
    for i, b in enumerate(parts):
        el = b if b.startswith('<div class="og') or b.startswith('<div class="cimg') else '<div class="bub' + (" first" if i == 0 else "") + '">' + b + "</div>"
        out.append(el if i < len(parts) - 1 else '<div class="row">' + el + '<span class="tm">' + time + "</span></div>")
    return f'<div class="msg"><img class="av" src="{A}/samples/s03.jpg"><div class="col"><div class="nm">민지</div>{"".join(out)}</div></div>'


k1 = phone(f'{hd("민지")}{DAY}{said(f"""<div class="cimg">{card_a()}</div>""", MSG_REC, OG)}{INP}', "chat tall")
k2 = phone(f'{hd("민지")}{DAY}{said(f"""<div class="cimg l">{card_a()}</div>""")}{INP}', "chat")
k3 = phone(f"""{hd("수아")}{DAY}<div class="me"><span class="tm">오후 1:54</span><div class="cimg l">{card_a()}</div></div>
<div class="pop">붙여넣기</div><div class="inp"><i>{ic("plus", 18, 1.9)}</i><u class="cur"></u></div>""", "chat")

s3 = phone(f"""<div class="scr center"><div class="xb">{ic("x", 22)}</div>
<div class="gfrom" style="margin-top:6px">민지 님이 보내는 책</div><h3>선물 코드가 나왔어요</h3>
<div style="margin-top:24px">{cover(156, rib=True)}</div><div class="meta">캐나다 · 32쪽</div>
<div class="cbox"><small>선물 코드</small><div class="code">{CODE}</div><span>{UNTIL} 받을 수 있어요</span></div>
<div class="ft"><div class="btn">{ic("share", 18, 2.2)}카톡 등으로 보내기</div><div class="btn ghost">{ic("copy", 17, 2.1)}코드 복사</div><p style="line-height:1.5;word-break:keep-all">선물 카드 그림이 가요. 받는 법 글은 복사해 둘게요.<br>채팅방에 붙여넣으면 같이 가요.</p></div></div>""")

# ------------------------------------------------------------------ the sheet
REC = "rec"
SECTIONS: list[tuple[str, str, list[tuple[str, str, str, str, str]]]] = [
    ("1. 책 올리는 창", "잘 올라가고 있는지 한눈에 보이게 세 가지로 그렸어요. 취소는 다 그대로 있어요.", [
        ("u0", "지금", "", u0, "<b>가는 막대(4dp)와 「18 / 45MB」</b>8MB 한 조각이 끝날 때만 움직여서, 45MB 책이면 여섯 번쯤 뚝뚝 끊겨요. 작은 책은 0에서 바로 끝으로 튀어요."),
        ("ua1", "A · 큰 숫자와 굵은 막대 (추천)", REC, ua1, "<b>40%가 크게, 막대는 굵게</b>막대는 조각 사이에도 조금씩 계속 차오르고, 그 위로 빛이 계속 지나가요. 잠깐 느려져도 멈춘 게 아닌 걸 알 수 있어요. 아래 줄은 지금 어느 단계인지. 창 크기는 거의 그대로예요."),
        ("ua2", "A · 다 올라갔을 때", REC, ua2, "<b>막대가 꽉 차고 「선물 코드」 단계로</b>올린 뒤 코드를 만드는 몇 초도 비어 보이지 않아요."),
        ("ub", "B · 표지가 차오르기", "", ub, "<b>회색 표지가 아래부터 제 색으로</b>책이 채워지는 느낌이라 예쁘지만, 표지 사진에 따라 어디까지 찼는지 덜 또렷해요. 그래서 숫자를 같이 둬요."),
        ("uc", "C · 화면 가득", "", uc, "<b>받는 사람의 「받는 중」 화면과 같은 모양</b>크고 시원하지만 창이 아니라 화면을 새로 만들어야 하고, 뒤에 책이 안 보여요."),
    ]),
    ("2. 카톡에 가는 선물 카드", "앱이 그려서 보내는 4:5 그림(1080×1350)이에요. 예전 카드에 선물 코드, 기한, 받는 곳을 넣었어요.", [
        ("ca", "A · 예전 카드 그대로 (추천)", REC, ca, "<b>아래 띠만 「선물 코드」로</b>윗줄, 표지, 선물 띠, 「캐나다 · 32쪽」은 예전 그대로예요. 코드는 직접 쳐야 하니 가장 크게."),
        ("ca2", "A · 이름을 안 적었을 때", REC, ca2, "<b>윗줄이 「선물 받은 책」</b>나머지는 같아요."),
        ("cb", "B · 선물 티켓", "", cb, "<b>점선 아래가 코드 칸</b>상품권처럼 보여서 「코드를 쓰는 것」이 바로 읽혀요. 표지는 조금 작아져요."),
        ("cc", "C · 코드와 순서 먼저", "", cc, "<b>코드가 제일 크고, 받는 순서 1·2·3</b>처음 받는 사람에게 가장 친절하지만 표지가 작아서 선물 느낌은 덜해요."),
    ]),
    ("3. 카톡에 이렇게 가요", "카톡은 그림과 글을 같이 공유하면 글을 빼요. 그래서 그림을 보내고, 글은 복사해 뒀다가 붙여넣는 방법을 추천해요.", [
        ("s3", "3-1 · 선물 코드 화면 (추천안)", REC, s3, "<b>버튼은 그대로, 맨 아래 글만 바뀌어요</b>「카톡 등으로 보내기」를 누르면 카드 그림이 공유되고, 받는 법 글은 복사돼요."),
        ("k3", "3-2 · 보내는 사람 채팅방", REC, k3, "<b>그림이 가고, 입력칸에 붙여넣기 한 번</b>깜빡하고 안 붙여도 코드와 받는 법은 그림 안에 있어요."),
        ("k1", "3-3 · 받는 사람이 보는 것 (추천안)", REC, k1, "<b>카드 그림, 그 아래 글</b>글이 있으니 코드를 길게 눌러 복사할 수 있고, 앱이 없는 사람은 링크로 받아요. 글은 지금 보내는 글 그대로예요."),
        ("k2", "3-4 · 그림만 갈 때", "", k2, "<b>붙여넣기를 안 했거나, 그림만 보내기로 하면</b>받는 사람이 코드 6글자를 보고 쳐요. 복사는 못 하고, 앱이 없는 사람은 스토어에서 직접 찾아야 해요."),
    ]),
]
WAYS = [
    ("가 · 그림만", "", "한 번 공유로 끝나요.", "받는 사람이 코드를 보고 쳐야 해요(복사 안 됨). 설치 링크가 없어요."),
    ("나 · 그림 + 복사해 둔 글 붙여넣기", REC, "그림과 글이 다 가요. 붙여넣기를 깜빡해도 「가」와 같아서 선물은 받을 수 있어요.", "보내는 사람이 붙여넣기를 한 번 더 해요."),
    ("다 · 공유 두 번 (그림, 이어서 글)", "", "붙여넣기를 몰라도 돼요.", "채팅방을 두 번 골라야 하고, 두 번째에 다른 방을 고를 수 있어요. 첫 공유가 끝났는지 앱이 정확히 알기 어려워요."),
]
ASK = [
    "올리는 창: A(추천), B, C 중 어느 것으로 할까요?",
    "선물 카드: A(추천), B, C 중 어느 것으로 할까요?",
    "보내는 방법: 나(추천), 가, 다 중 어느 것으로 할까요?",
    "「나」로 가면 붙여넣는 글은 지금 글 그대로 둘게요. 그림에 안내가 있으니 더 짧게 줄이길 원하시면 알려 주세요.",
]
CHECK = [
    "그림 한 장과 글을 한 번에 공유했을 때 카톡이 정말 글을 빼는지. 글이 같이 가면 붙여넣기 안내는 필요 없어요. (지금까지 본 건 파일과 같이 보냈을 때예요.)",
    "채팅방의 작은 그림에서 코드가 읽히는지, 세로 4:5가 잘리지 않는지.",
    "복사할 때 폰이 화면 아래에 띄우는 「복사됨」 미리보기가 공유 창을 가리지 않는지.",
    "카톡 입력칸에 붙여넣었을 때 줄바꿈과 링크 미리보기가 그대로인지.",
    "올리는 막대: 조각을 흘려보내며 올릴 때 숫자가 실제로 부드럽게 오르는지, 속도가 느려지지 않는지.",
]
MSG_TXT = f"여행 책 「캐나다」를 선물해요.\n\n선물 코드: {CODE}\n\n여행 한 권 앱의 [선물 받기]에 코드를 넣어 주세요. ({UNTIL})\n\n앱이 없다면 여기서 받아 주세요.\n{LINK}"

CSS = (HERE / "style.css").read_text(encoding="utf-8")


def shot(sid: str, tag: str, kind: str, ph: str, cap: str) -> str:
    return f'<div class="shot" id="{sid}"><span class="tag {kind}">{tag}</span>{ph}<div class="cap">{cap}</div></div>'


index = f"""<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>R49 올리는 창과 선물 카드 시안</title><style>{CSS}</style></head><body><div class="wrap">
<div class="k">R49 · 2026-12-04</div><h1>올리는 창, 카톡 선물 카드</h1>
{"".join(f'<h2>{t}</h2><p class="sec">{d}</p>' + "".join(shot(*s) for s in shots) for t, d, shots in SECTIONS)}
</div><script>Promise.all([document.fonts.ready,...[...document.images].map(i=>i.decode().catch(()=>0))]).then(()=>window.__ready=true)</script></body></html>"""
(HERE / "index.html").write_text(index, encoding="utf-8")


def fig(sid: str, tag: str, kind: str, _: str, cap: str) -> str:
    return f'<h3>{tag.replace(" (추천)", "").replace(" (추천안)", "")}{"<i>추천</i>" if kind else ""}</h3><figure class="{"cd" if sid.startswith("c") else ""}"><img src="{sid}.png" alt="{tag}" loading="lazy"><figcaption>{cap.replace("</b>", "</b> ")}</figcaption></figure>'


DEMO = """<h3>움직임 미리보기</h3><div class="demo"><small>지금: 조각이 끝날 때만</small><div class="b now"><i></i></div><small>바꾼 뒤: 계속 차오르고 빛이 지나가요</small><div class="b new"><i></i></div></div>
<p class="rec">구현: 지금은 8MB 조각 하나가 끝나야 숫자가 바뀌어요. 조각을 흘려보내며 올리면 중간 숫자를 받을 수 있어서 부드럽게 만들 수 있어요.</p>"""
WAYS_HTML = '<h3>보내는 방법 세 가지</h3>' + "".join(f'<div class="way"><b>{n}{"<i>추천</i>" if k else ""}</b><p>좋은 점: {good}</p><p>아쉬운 점: {bad}</p></div>' for n, k, good, bad in WAYS)
EXTRA = {"1": DEMO, "3": WAYS_HTML + f"<h3>붙여넣는 글 전문</h3><pre>{MSG_TXT}</pre>"}

view = f"""<title>여행 한 권 올리는 창·선물 카드 시안</title>
<meta name="claude:viewport-fit-sides" content="cover">
<style>
/* VOICE everyday  IDEA review sheet of phone screens  PICTURE the phone screens  COLOUR app paper/ink/brown  TYPE system sans  LAYOUT one plain column */
:root{{color-scheme:light dark;--bg:light-dark(#f3efe8,#1c1916);--ink:light-dark(#2a2420,#eee8e0);--sub:light-dark(#6b625a,#b3aa9f);--box:light-dark(#fff,#2a2622);--acc:#9a6b45}}
:root[data-theme=light]{{color-scheme:light}}:root[data-theme=dark]{{color-scheme:dark}}
*{{box-sizing:border-box;min-width:0}}
body{{background:var(--bg);color:var(--ink);font:16px/1.55 system-ui,sans-serif;overflow-x:clip;word-break:keep-all}}
.band{{padding-block:20px;padding-left:max(5vw,16px,env(safe-area-inset-left,0px));padding-right:max(5vw,16px,env(safe-area-inset-right,0px));max-width:520px;margin:0 auto}}
h1{{font-size:30px;line-height:1.15;margin:0 0 8px}}h2{{font-size:22px;margin:0 0 6px}}h3{{font-size:16px;margin:26px 0 8px}}
h3 i,.way i{{font-style:normal;font-size:12px;background:var(--acc);color:#fff;border-radius:6px;padding:2px 8px;margin-left:6px;vertical-align:2px}}
.rec{{color:var(--sub);margin:0 0 4px}}
figure{{margin:0}}figure img{{display:block;width:100%;max-width:360px;height:auto;border-radius:22px;box-shadow:0 2px 10px rgba(0,0,0,.14)}}
figure.cd img{{border-radius:10px;max-width:300px}}
figcaption{{font-size:14.5px;margin-top:9px;max-width:360px}}figcaption b{{display:block}}
pre{{white-space:pre-wrap;word-break:break-all;font:14px/1.6 system-ui,sans-serif;background:var(--box);border-radius:12px;padding:12px 14px;margin:8px 0 0}}
li{{margin-bottom:8px}}
.way{{background:var(--box);border-radius:12px;padding:12px 14px;margin-top:8px;font-size:14.5px}}.way p{{margin:4px 0 0;color:var(--sub)}}
.demo{{background:var(--box);border-radius:12px;padding:6px 14px 18px;max-width:360px;margin-bottom:10px}}.demo small{{display:block;font-size:13.5px;color:var(--sub);margin:12px 0 7px}}
.demo .b{{height:10px;border-radius:5px;background:light-dark(#ccc7bc,#4a443d);overflow:hidden}}
.demo .b i{{display:block;height:100%;width:0;border-radius:5px;background:var(--ink);animation:fill 9s linear infinite}}
.demo .now i{{animation-timing-function:steps(6,end)}}
.demo .new i{{background:linear-gradient(100deg,transparent 30%,light-dark(rgba(255,255,255,.45),rgba(0,0,0,.4)) 50%,transparent 70%) 0 0/200% 100%,var(--ink);animation:fill 9s linear infinite,sheen 1.3s linear infinite}}
@keyframes fill{{0%{{width:0}}88%,100%{{width:100%}}}}@keyframes sheen{{from{{background-position:150% 0,0 0}}to{{background-position:-50% 0,0 0}}}}
</style>
<div class="band"><h1>올리는 창, 카톡 선물 카드</h1><p class="rec">책은 「캐나다」(32쪽, 45MB), 보내는 사람은 민지예요. 추천에는 표시를 달았어요.</p></div>
{"".join(f'<section class="band"><h2>{t}</h2><p class="rec">{d}</p>' + "".join(fig(*s) for s in shots) + EXTRA.get(t[0], "") + "</section>" for t, d, shots in SECTIONS)}
<section class="band"><h2>정해 주실 것</h2><ol>{"".join(f"<li>{q}</li>" for q in ASK)}</ol></section>
<section class="band"><h2>폰에서 확인할 것</h2><ol>{"".join(f"<li>{q}</li>" for q in CHECK)}</ol></section>"""
(HERE / "view.html").write_text(view, encoding="utf-8")
print("shots:", " ".join(s[0] for _, _, shots in SECTIONS for s in shots))
