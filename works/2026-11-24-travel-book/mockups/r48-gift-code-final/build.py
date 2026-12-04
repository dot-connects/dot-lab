"""R47 gift-by-code mockups: writes index.html (phones, 1 CSS px = 1 dp) and view.html (review sheet).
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


# ------------------------------------------------------------------ sender
BEHIND = f'<div class="behind">{cover(296)}</div><div class="dim"></div>'

s1 = phone(f"""{BEHIND}<div class="dlg"><h4>책 선물하기</h4>
<p>책을 올려 두고 선물 코드를 만들어요. 코드를 받은 사람이 여행 한 권 앱에서 책을 받아요.</p>
<div class="fld"><small>보내는 사람 이름 (선택)</small><span>민지</span></div>
<div class="pv">{cover(66, rib=True)}<div class="ls"><small>이렇게 가요</small><div><i>1</i>책 올리기 <span>약 45MB</span></div><div><i>2</i>선물 코드 만들기</div><div><i>3</i>코드가 담긴 글 보내기</div></div></div>
<p class="fine">올린 책은 7일 뒤에 서버에서 지워져요.</p>
<div class="act"><u>취소</u><u>코드 만들기</u></div></div>""")

s2 = phone(f"""{BEHIND}<div class="dlg"><h4>책을 올리는 중이에요</h4>
<div class="up">{cover(54)}<div><b>캐나다 · 32쪽</b><div class="bar"><i style="width:40%"></i></div><span><em>18</em> / 45MB</span></div></div>
<p class="fine" style="margin-top:14px">다 올라가면 선물 코드가 나와요. 이 화면에서 잠시만 기다려 주세요.</p>
<div class="act"><u>취소</u></div></div>""")

s3a = phone(f"""<div class="scr center"><div class="xb">{ic("x", 22)}</div>
<div class="gfrom" style="margin-top:6px">민지 님이 보내는 책</div><h3>선물 코드가 나왔어요</h3>
<div style="margin-top:24px">{cover(156, rib=True)}</div><div class="meta">캐나다 · 32쪽</div>
<div class="cbox"><small>선물 코드</small><div class="code">{CODE}</div><span>{UNTIL} 받을 수 있어요</span></div>
<div class="ft"><div class="btn">{ic("share", 18, 2.2)}카톡 등으로 보내기</div><div class="btn ghost">{ic("copy", 17, 2.1)}코드 복사</div><p>여러 사람에게 보내도 돼요.</p></div></div>""")

MSG_REC = f"""<p>여행 책 「캐나다」를 선물해요.</p><p>선물 코드: <b>{CODE}</b></p><p>여행 한 권 앱의 [선물 받기]에 코드를 넣어 주세요. ({UNTIL})</p><p>앱이 없다면 여기서 받아 주세요.<br><a>{LINK}</a></p>"""

# ------------------------------------------------------------------ chat
HD = f'<div class="hd">{ic("left", 24, 1.9)}<b>민지</b>{ic("search", 22, 1.9)}{ic("menu", 22, 1.9)}</div>'
INP = f'<div class="inp"><i>{ic("plus", 18, 1.9)}</i><u></u></div>'
OG = f'<div class="og"><div class="im"><img src="{ICON}"></div><div class="tx"><b>여행 한 권 - Google Play 앱</b><span>여행 사진을 책 한 권으로 엮어 드려요.</span><em>play.google.com</em></div></div>'


def chat(body: str) -> str:
    return phone(f'{HD}{body}{INP}', "chat")


def said(*parts: str, time: str = "오후 1:54") -> str:
    out = []
    for i, b in enumerate(parts):
        el = b if b.startswith('<div class="og') else '<div class="bub' + (" first" if i == 0 else "") + '">' + b + "</div>"
        out.append(el if i < len(parts) - 1 else '<div class="row">' + el + '<span class="tm">' + time + "</span></div>")
    return f'<div class="msg"><img class="av" src="{A}/samples/s03.jpg"><div class="col"><div class="nm">민지</div>{"".join(out)}</div></div>'


m1 = chat(f'<div class="day">2026년 12월 4일 금요일</div>{said(MSG_REC, OG)}')


# ------------------------------------------------------------------ receiver: shelf
def shelf(sub: str, body: str, foot: str = "", fab: str = "새 책", gift_icon: bool = False, over: str = "") -> str:
    g = f'<div class="i on">{ic("gift", 22, 1.8)}</div>' if gift_icon else ""
    return phone(f"""<div class="shelf"><div class="hd2"><div class="t"><b>내 책장</b><span>{sub}</span></div>{g}<div class="i">{ic("gear", 21, 1.7)}</div><div class="i"><u>{ic("grid", 16, 2)}</u></div></div>
{body}{foot}<div class="fab"><em>+</em>{fab}</div></div>{over}""")


def niche(cells: str, caps: str = "") -> str:
    return f'<div class="niche"><div class="rw">{cells}</div></div><div class="sill"></div><div class="caps">{caps}</div>'


EMPTY = niche('<div class="slot">첫 책이<br>여기 놓여요</div><div class="slot none"></div>') + '<p class="hint">최근 여행 날짜를 골라 보세요.<br>처음 2권은 무료예요.</p>'
PILL = f'<div class="gin">{ic("gift", 20, 1.8)}선물 받기</div>'
BOOKS = niche(cover(104, f"{A}/samples/s01.jpg", "발리", "2026. 5. 1 – 5. 8") + cover(104, f"{A}/covers/photo.jpg", "", "", raw=True), "<span>05.01 · 24쪽</span><span>03.14 · 36쪽</span>")

r2a = shelf("아직 비어 있어요", EMPTY, PILL, "첫 책 만들기")
r2b = shelf("2권 · 사진 54장", BOOKS, PILL)

r1a = shelf("아직 비어 있어요", EMPTY, PILL, "첫 책 만들기", over=f"""<div class="dim"></div><div class="sheet"><div class="grab"></div>
<h4>복사한 선물 코드가 있어요</h4><div class="cbox in" style="margin-top:14px"><div class="code" style="font-size:34px">{CODE}</div></div>
<p class="sp">이 코드로 선물받은 책을 받아 올까요?</p>
<div class="btn" style="margin-top:16px">선물 받기</div><div class="txt">나중에</div></div>""")



# ------------------------------------------------------------------ receiver: code entry
def keyboard() -> str:
    key = lambda k, cls="": f'<b class="{cls}">{k}</b>'
    rows = ["".join(key(c) for c in "1234567890"), "".join(key(c) for c in "QWERTYUIOP"), "".join(key(c) for c in "ASDFGHJKL"),
            key(ic("shift", 18, 1.8), "fn") + "".join(key(c) for c in "ZXCVBNM") + key(ic("back", 20, 1.7), "fn"),
            key("?123", "fn w") + key(",") + key("", "sp") + key(".") + key(ic("enter", 19, 2, "#fff"), "go w")]
    return '<div class="kb">' + "".join(f'<div class="kr r{i}">{r}</div>' for i, r in enumerate(rows)) + "</div>"


def entry(field: str, btn_on: bool, kb: bool, extra: str = "", foot: str = "", sub: str = "받은 글에 있는 <b>K7Q-4MX</b> 같은 코드예요.") -> str:
    return phone(f"""<div class="scr"><div class="nb"><div class="bkb">{ic("left", 22)}</div><b>선물 받기</b></div>
<div class="pad"><h3 class="l">선물 코드를 넣어 주세요</h3><p class="sub">{sub}</p>{field}{extra}
<div class="btn{'' if btn_on else ' off'}" style="margin-top:22px">책 받기</div></div>{foot}{keyboard() if kb else ""}</div>""")


def boxes(chars: str) -> str:
    cell = lambda i: f'<i class="{"cur" if i == len(chars) else ""}">{chars[i] if i < len(chars) else ""}</i>'
    return f'<div class="bx">{cell(0)}{cell(1)}{cell(2)}<s></s>{cell(3)}{cell(4)}{cell(5)}</div>'


def field(text: str = "", err: bool = False) -> str:
    ghost = "K7Q-4MX"[len(text):]
    inner = f'<span class="code" style="font-size:30px">{text}</span>' + ("" if err else '<i class="caret"></i>') + (f'<span class="ph">{ghost}</span>' if ghost else "")
    return f'<div class="fd{" err" if err else ""}">{inner}</div>'


PASTE = f'<div class="chip">{ic("paste", 16, 1.9)}붙여넣기</div>'
HELP = '<p class="help">받은 글을 통째로 붙여넣어도 돼요.</p>'
DASH = '<p class="dash">가운데 <b>-</b> 도 코드예요. 빼고 넣어도 알아서 맞춰져요.</p>'
r3b = entry(field("K7Q-4"), False, True, f'{DASH}<div class="rowc">{PASTE}{HELP}</div>')


def err(text: str, title: str, why: str) -> str:
    return entry(field(text, True), True, False, f'<div class="er"><b>{title}</b><span>{why}</span></div>')


r4a = err("K7Q-4MZ", "이 코드로 온 선물을 찾지 못했어요", "글자를 다시 확인해 주세요. 헷갈리는 0, O, 1, I는 코드에 쓰지 않아요.")
r4b = err(CODE, "받을 수 있는 기간이 지났어요", "선물 코드는 7일 동안 쓸 수 있어요. 보낸 사람에게 한 번 더 선물해 달라고 해 주세요.")
r4c = err(CODE, "인터넷에 연결되지 않았어요", "연결을 확인한 뒤 [책 받기]를 다시 눌러 주세요.")

r5 = phone(f"""<div class="scr center"><div style="height:74px"></div><div class="gfrom">민지 님이 보낸 책</div><h3 style="font-size:26px">책이 도착했어요</h3>
<div style="margin-top:26px">{cover(190, rib=True, blank=True)}</div><div class="meta" style="font-size:14px;color:var(--body)">캐나다 · 32쪽 · 45MB</div>
<div class="bar" style="width:200px;margin-top:38px"><i style="width:40%"></i></div><div class="st">책을 받는 중이에요 · <em>18</em> / 45MB</div></div>""")

# ------------------------------------------------------------------ the sheet
SECTIONS: list[tuple[str, str, list[tuple[str, str, str, str, str]]]] = [
    ("1. 보내는 사람", "[책 선물하기]를 누른 뒤 차례대로예요.", [
        ("s1", "1-1 · 선물하기 창", "", s1, "<b>이름을 적고 「코드 만들기」</b>올린 책은 7일 뒤에 서버에서 지워진다는 것을 여기서 알려요."),
        ("s2", "1-2 · 올리는 중", "", s2, "<b>막대와 「18 / 45MB」</b>취소하면 올리던 것을 버려요."),
        ("s3a", "1-3 · 선물 코드가 나왔어요", "", s3a, "<b>표지, 선물 띠, 큰 코드</b>주 버튼은 「카톡 등으로 보내기」 하나, 「코드 복사」는 테두리만."),
    ]),
    ("2. 카톡에 가는 글", "글 한 통만 가요. 아래 링크 미리보기는 카톡이 스토어 정보로 그려요.", [
        ("m1", "2 · 받는 사람이 보는 말풍선", "", m1, "<b>「여행 책 「캐나다」를 선물해요.」</b>보내는 사람 말투라 이름을 적었든 안 적었든 글은 같아요. 기한은 날짜로."),
    ]),
    ("3. 받는 사람", "글을 복사하고 앱을 열면 앱이 먼저 묻고, 아니면 책장의 [선물 받기]에서 직접 넣어요.", [
        ("r1a", "3-1 · 복사한 코드가 있을 때", "", r1a, "<b>앱을 열자마자 아래 시트로 한 번</b>「나중에」를 누르면 같은 코드는 다시 안 물어요."),
        ("r2a", "3-2 · 빈 책장", "", r2a, "<b>왼쪽 아래 「선물 받기」</b>지금 「선물 받은 책 넣기」가 있던 자리 그대로예요."),
        ("r2b", "3-3 · 책이 있는 책장", "", r2b, "<b>빈 책장과 똑같은 자리, 똑같은 모양</b>위쪽 아이콘은 없어요."),
        ("r3b", "3-4 · 코드 넣기", "", r3b, "<b>한 칸, 줄표까지 보이는 틀</b>아직 안 넣은 자리는 흐리게 「K7Q-4MX」 모양으로 남아 있고, 네 번째 글자를 치면 -는 알아서 들어가요. -를 직접 쳐도, 빼고 쳐도 돼요."),
        ("r4a", "3-5 · 틀린 코드", "", r4a, "<b>칸 바로 아래에서 알려요</b>그 자리에서 고칠 수 있어요."),
        ("r4b", "3-6 · 7일 지남", "", r4b, "<b>다음에 할 일까지</b>보낸 사람에게 다시 부탁하라고 알려요."),
        ("r4c", "3-7 · 인터넷 없음", "", r4c, "<b>넣은 코드는 그대로 둬요</b>연결하고 다시 누르면 돼요."),
        ("r5", "3-8 · 받는 중", "", r5, "<b>지금 있는 도착 화면 그대로</b>아래 글만 「책을 받는 중이에요 · 18 / 45MB」. 다 받으면 「책장에 꽂는 중이에요」 → 「책장에 꽂았어요」로 이어져요."),
    ]),
]
ASK = [
    "「7일 지남」은 서버가 지난 코드를 기억해 둘 때만 「틀린 코드」와 구분돼요. 아니면 두 문구를 하나로 합쳐요.",
    "안드로이드 12부터는 앱이 복사한 글을 읽으면 폰이 「붙여넣음」 알림을 띄울 수 있어요. 폰에서 확인.",
    "받는 사람 폰에 영문 자판이 바로 뜨는지 폰에서 확인 (시안은 영문 자판).",
    "받는 중 화면의 표지는 지금 코드대로 다 받은 뒤에 나타나요.",
    "링크 미리보기의 제목·설명은 추정이에요. 스토어 등록 정보대로 나와요.",
    "책 메뉴의 「책 선물하기」 아래 글(「파일 하나로 묶어 카카오톡 등으로 보내요」)도 코드에 맞게 바꿔야 해요.",
    "설정 맨 위 「선물 받은 책 넣기」 줄은 책장에 알약이 늘 있으니 없애도 돼요.",
]

CSS = (HERE / "style.css").read_text(encoding="utf-8")


def shot(sid: str, tag: str, kind: str, ph: str, cap: str) -> str:
    return f'<div class="shot" id="{sid}"><span class="tag {kind}">{tag}</span>{ph}<div class="cap">{cap}</div></div>'


index = f"""<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>R48 선물 코드 최종 시안</title><style>{CSS}</style></head><body><div class="wrap">
<div class="k">R48 · 2026-12-04 · 최종</div><h1>책 선물, 코드로 주고받기</h1>
{"".join(f'<h2>{t}</h2><p class="sec">{d}</p>' + "".join(shot(*s) for s in shots) for t, d, shots in SECTIONS)}
</div><script>Promise.all([document.fonts.ready,...[...document.images].map(i=>i.decode().catch(()=>0))]).then(()=>window.__ready=true)</script></body></html>"""
(HERE / "index.html").write_text(index, encoding="utf-8")

strip = lambda cap: cap.replace("<b>", "<b>").replace("</b>", "</b> ")
view = f"""<title>여행 한 권 선물 코드 최종 시안</title>
<meta name="claude:viewport-fit-sides" content="cover">
<style>
/* VOICE everyday  IDEA review sheet of phone screens  PICTURE the phone screens  COLOUR app paper/ink/brown  TYPE system sans  LAYOUT one plain column */
:root{{color-scheme:light dark;--bg:light-dark(#f3efe8,#1c1916);--ink:light-dark(#2a2420,#eee8e0);--sub:light-dark(#6b625a,#b3aa9f);--acc:#9a6b45}}
:root[data-theme=light]{{color-scheme:light}}:root[data-theme=dark]{{color-scheme:dark}}
*{{box-sizing:border-box;min-width:0}}
body{{background:var(--bg);color:var(--ink);font:16px/1.55 system-ui,sans-serif;overflow-x:clip;word-break:keep-all}}
.band{{padding-block:20px;padding-left:max(5vw,16px,env(safe-area-inset-left,0px));padding-right:max(5vw,16px,env(safe-area-inset-right,0px));max-width:520px;margin:0 auto}}
h1{{font-size:30px;line-height:1.15;margin:0 0 8px}}h2{{font-size:22px;margin:0 0 6px}}h3{{font-size:16px;margin:26px 0 8px}}
h3 i{{font-style:normal;font-size:12px;background:var(--acc);color:#fff;border-radius:6px;padding:2px 8px;margin-left:6px;vertical-align:2px}}
.rec{{color:var(--sub);margin:0 0 4px}}
figure{{margin:0}}figure img{{display:block;width:100%;max-width:360px;height:auto;border-radius:22px;box-shadow:0 2px 10px rgba(0,0,0,.14)}}
figcaption{{font-size:14.5px;margin-top:9px;max-width:360px}}figcaption b{{display:block}}
pre{{white-space:pre-wrap;word-break:break-all;font:14px/1.6 system-ui,sans-serif;background:light-dark(#fff,#2a2622);border-radius:12px;padding:12px 14px;margin:8px 0 0}}
li{{margin-bottom:8px}}
</style>
<div class="band"><h1>책 선물, 코드로 주고받기</h1><p class="rec">고르신 화면만 순서대로예요. 책은 「캐나다」(32쪽, 45MB), 보내는 사람은 민지.</p></div>
{"".join(f'<section class="band"><h2>{t}</h2><p class="rec">{d}</p>' + "".join(f'<h3>{tag.replace(" (추천)", "")}{"<i>추천</i>" if kind else ""}</h3><figure><img src="{sid}.png" alt="{tag}" loading="lazy"><figcaption>{strip(cap)}</figcaption></figure>' for sid, tag, kind, _, cap in shots) + (f'<h3>글 전문</h3><pre>여행 책 「캐나다」를 선물해요.\n\n선물 코드: {CODE}\n\n여행 한 권 앱의 [선물 받기]에 코드를 넣어 주세요. ({UNTIL})\n\n앱이 없다면 여기서 받아 주세요.\n{LINK}</pre>' if t.startswith("2") else "") + "</section>" for t, d, shots in SECTIONS)}
<section class="band"><h2>구현 때 확인할 것</h2><ol>{"".join(f"<li>{q}</li>" for q in ASK)}</ol></section>"""
(HERE / "view.html").write_text(view, encoding="utf-8")
print("shots:", " ".join(s[0] for _, _, shots in SECTIONS for s in shots))
