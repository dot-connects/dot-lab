"""r59 fable: cover type rule + the mockups drawn from it.

rule(): what the app would compute for a NEW book's cover from (theme layout, cover photo, title, AI focus point, book id).
Everything it reads is cheap to get in book.js (a 24x32 canvas of the cover photo) and nothing calls a model.
Run: python gen.py   -> covers.html, home.html (then shoot.sh), prints each book's computed values. Self-check at the bottom.
"""
import colorsys, html, pathlib, re
from PIL import Image, ImageFilter

HERE = pathlib.Path(__file__).resolve().parent
PAGE_H = 133.33  # cover = 100 x 133.33 cqw

# layout -> where the photo sits (cqw box), the paper, the theme's own ink, the cover face. Boxes are today's theme.css values.
LAYOUTS = {
    "a/c-paper":         dict(ph=(0, 66.67, 100, PAGE_H), paper="#F4F3EF", ink="#141414", face="MaruBuri", on="paper"),
    "a/c-plate":         dict(ph=(8, 10, 92, 94), paper="#F4F3EF", ink="#141414", face="MaruBuri", on="paper"),
    "b/c-window":        dict(ph=(8, 46, 92, 109), paper="#E9EDEC", ink="#1B1A17", face="Pretendard", on="paper"),
    "diary/c-window":    dict(ph=(0, 0, 100, 88), paper="#FBF2DF", ink="#22211F", face="MaruBuri", on="paper"),
    "album/cover-board": dict(ph=(8.64, 8.64, 91.36, 79.36), paper="#EEE7DA", ink="#2E3A57", face="SUIT", on="paper"),
    "photo/c1":          dict(ph=(0, 0, 100, PAGE_H), paper="#FFFFFF", ink="#141414", face="Pretendard", on="photo"),
    "mag/c-mast":        dict(ph=(0, 0, 100, PAGE_H), paper="#FCFCFA", ink="#1A1A18", face="Pretendard", on="photo"),
}
# where a title may sit on a full-bleed photo: name -> (x0, y0, x1, y1) in cqw, vertical?
# The shelf hangs the gift marker over the cover's top right (x 76-92, y 0-19): no slot reaches it.
SLOTS = {"tl": (7, 8, 62, 30, False), "bl": (7, 98, 62, 126, False), "vr": (79, 22, 93, 80, True), "vl": (7, 9, 21, 66, True)}


def lum(rgb):
    f = lambda v: v / 12.92 if v <= .03928 else ((v + .055) / 1.055) ** 2.4
    r, g, b = (f(c / 255) for c in rgb)
    return .2126 * r + .7152 * g + .0722 * b


def contrast(a, b):
    la, lb = sorted((lum(a), lum(b)), reverse=True)
    return (la + .05) / (lb + .05)


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def hexc(c):
    return "#%02X%02X%02X" % tuple(round(v) for v in c)


def cover_crop(im, box, pos=(.5, .5)):
    """object-fit: cover of the photo in its cqw box."""
    w, h = box[2] - box[0], box[3] - box[1]
    r = w / h
    if im.width / im.height > r:
        cw = im.height * r; x = (im.width - cw) * pos[0]; return im.crop((int(x), 0, int(x + cw), im.height))
    ch = im.width / r; y = (im.height - ch) * pos[1]; return im.crop((0, int(y), im.width, int(y + ch)))


def photo_hue(im):
    """The photo's own colour: the fullest 30-degree hue bin among its coloured pixels (None for a grey photo)."""
    bins = [[0, 0, 0] for _ in range(12)]  # weight, sum of hue offset, sum of saturation
    for r, g, b in im.resize((24, 32)).convert("RGB").getdata():
        h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
        if s > .25 and v > .2:
            k = int(h * 12) % 12; bins[k][0] += s; bins[k][1] += s * h; bins[k][2] += s * s
    w, hs, ss = max(bins)
    return None if w < 24 * 32 * .04 else (hs / w, ss / w)


def paper_ink(im, paper, theme_ink):
    """Title ink on paper: the photo's hue made deep (never pure black), at least 7:1 on the paper."""
    hue = photo_hue(im)
    if hue is None: return theme_ink
    l = .19
    while True:
        c = tuple(v * 255 for v in colorsys.hls_to_rgb(hue[0], l, min(.5, hue[1] * .75)))
        if contrast(c, rgb(paper)) >= 7 or l < .08: return hexc(c)
        l -= .02


def size_for(n, vertical=False):
    """Title size in cqw by its length in letters (spaces not counted). The page is 100 wide."""
    if vertical: return 12.5 if n <= 2 else 11 if n == 3 else 9.4 if n == 4 else 7.6
    for top, s in ((2, 14), (3, 12.5), (4, 10.5), (6, 9), (8, 7.6)):
        if n <= top: return s
    return 6.8  # 9-12 letters, on two lines


def tracking(face, n, on_photo):
    if face == "MaruBuri": return .12 if n <= 3 else .04 if n <= 6 else 0
    if on_photo: return .14 if n <= 3 else .06 if n <= 6 else .02   # light gothic on a photo wants air
    return .16 if n <= 3 else -.01                                   # a two-letter name in gothic needs air to be a title


def lines(title):
    """One line up to 8 letters; longer breaks at the space nearest the middle (no space: stays one line and shrinks)."""
    n = len(title.replace(" ", ""))
    if n <= 8 or " " not in title: return [title]
    cut = min((i for i, c in enumerate(title) if c == " "), key=lambda i: abs(i - len(title) / 2))
    return [title[:cut], title[cut + 1:]]


def hangul_only(t):
    return re.fullmatch(r"[가-힣]+", t) is not None


def place_on_photo(im, title, focus):
    """Full-bleed covers: the calmest slot that keeps away from the photo's subject. Returns (slot, tint alpha, tint colour) or
    ("band", ...) when no slot is calm enough: the title then leaves the photo for a paper band."""
    g = im.resize((48, 64)).convert("L")
    edges = g.filter(ImageFilter.FIND_EDGES)
    n = len(title.replace(" ", ""))
    best = None
    for name, (x0, y0, x1, y1, vert) in SLOTS.items():
        if vert and not (hangul_only(title) and n <= 6): continue
        if x0 / 100 - .06 < focus[0] < x1 / 100 + .06 and y0 / PAGE_H - .06 < focus[1] < y1 / PAGE_H + .06: continue  # subject is here
        box = (int(x0 * .48), int(y0 / PAGE_H * 64), int(x1 * .48), int(y1 / PAGE_H * 64))
        busy = sum(edges.crop(box).getdata()) / ((box[2] - box[0]) * (box[3] - box[1])) / 255
        px = list(im.resize((48, 64)).convert("RGB").crop(box).getdata())
        px.sort(key=lum); light = px[int(len(px) * .85)]          # the light parts of the slot decide if white reads
        score = busy + (.05 if vert else 0)                        # a tie goes to the horizontal slot
        if best is None or score < best[0]: best = (score, name, busy, light)
    if best is None or best[2] > .06: return ("band", 0, None, best and round(best[2], 3))
    _, name, busy, light = best
    hue = photo_hue(im) or (0, 0)
    tint = tuple(v * 255 for v in colorsys.hls_to_rgb(hue[0], .10, min(.5, hue[1])))
    a = 0.0
    while a < .62 and contrast((255, 253, 246), tuple(l * (1 - a) + t * a for l, t in zip(light, tint))) < 5: a += .02   # 5, not 4.5: the thumbnail is smoother than the photo
    if a >= .62: return ("band", 0, None, round(busy, 3))
    return (name, round(a, 2), hexc(tint), round(busy, 3))


def rule(layout, photo, title, focus=(.5, .5), prev=None, pos=(.5, .5)):
    L = LAYOUTS[layout]
    im = cover_crop(Image.open(photo).convert("RGB"), L["ph"], pos)
    n = len(title.replace(" ", ""))
    out = dict(layout=layout, face=L["face"], paper=L["paper"], n=n, lines=lines(title))
    if L["on"] == "photo" and layout != "mag/c-mast":
        slot, a, tint, busy = place_on_photo(im, title, focus)
        out.update(comp=slot, tint_a=a, tint=tint, busy=busy)
        if slot == "band": out.update(ink=paper_ink(im, L["paper"], L["ink"]))
    elif layout == "mag/c-mast":
        hue = photo_hue(im) or (0, 0)
        out.update(comp="mast", tint=hexc(tuple(v * 255 for v in colorsys.hls_to_rgb(hue[0], .10, min(.5, hue[1])))))
    else:
        # a/c-paper has a tall empty paper: a short Hangul title may stand upright. A new book takes the first valid way that
        # the book made just before it (prev = that book's comp, the app has the shelf) did not take.
        ways = ["head"] + (["upright"] if layout == "a/c-paper" and hangul_only(title) and n <= 4 else [])
        out.update(comp=next((w for w in ways if w != prev), ways[0]),
                   ink=L["ink"] if layout in ("b/c-window", "album/cover-board") else paper_ink(im, L["paper"], L["ink"]))
    v = out["comp"] in ("upright", "vr", "vl")
    out.update(vertical=v, size=size_for(n, v), track=tracking(L["face"], n, L["on"] == "photo" and out["comp"] != "band"),
               weight={"MaruBuri": 600, "Pretendard": 500 if L["on"] == "photo" and out["comp"] != "band" else 600, "SUIT": 700}[L["face"]])
    return out


# ---------- the mockups ----------
BOOKS = [  # key, layout, photo, title, year, date line, extra line, AI focus (x, y of the cover crop), object-position, made order
    ("bali", "a/c-paper", "bali", "발리", "2026", "5월 1일 – 8일", "장소 아홉 곳, 사진 서른다섯 장", (.45, .5), (.5, .5), 4),
    ("canada", "a/c-paper", "canada", "캐나다", "2025", "12월 18일 – 27일", "장소 일곱 곳, 사진 서른세 장", (.3, .7), (.22, .5), 3),
    ("italy", "b/c-window", "italy", "이탈리아", "2024", "9월 28일 – 10월 4일", "장소 열두 곳, 사진 마흔한 장", (.4, .6), (.3, .5), 2),
    ("cebu", "photo/c1", "cebu", "세부", "2024", "4월 27일 – 5월 4일", "", (.36, .47), (.34, .5), 1),
    ("kyoto-diary", "diary/c-window", "kyoto", "가을, 교토를 걷다", "2025", "11월 21일 – 24일", "", (.45, .6), (.5, .5), 5),
    ("jeju-album", "album/cover-board", "jeju", "제주", "2026", "3. 6 – 3. 9", "", (.7, .4), (.6, .5), 6),
    ("udo-plate", "a/c-plate", "udo", "제주 한 달 살기", "2026", "3월 1일 – 30일", "장소 스물세 곳, 사진 예순 장", (.2, .85), (.3, .5), 7),
    ("kyoto-mag", "mag/c-mast", "kyoto", "교토", "2025", "11월 21일 – 24일", "2025년 11월호", (.45, .6), (.5, .5), 8),
    ("group", "photo/c1", "group", "스위스", "2026", "5월 1일 – 8일", "", (.5, .58), (.42, .5), 9),
]
E = html.escape


def cover(b, r):
    key, layout, photo, title, year, date, extra, focus, pos, _ = b
    L = LAYOUTS[layout]; x0, y0, x1, y1 = L["ph"]
    op = f"object-position:{pos[0] * 100:.0f}% {pos[1] * 100:.0f}%"
    ttl = "<br>".join(E(s) for s in r["lines"])
    st = f'font-family:\'{r["face"]}\';font-weight:{r["weight"]};font-size:{r["size"]}cqw;letter-spacing:{r["track"]}em'
    img = lambda cls="ph", box=None: (lambda bx: f'<div class="{cls}" style="left:{bx[0]}cqw;top:{bx[1]}cqw;width:{bx[2] - bx[0]:.2f}cqw;height:{bx[3] - bx[1]:.2f}cqw"><img src="img/{photo}.jpg" alt="" style="{op}"></div>')(box or L["ph"])
    cls = f'c k-{layout.replace("/", "-")} w-{r["comp"]}' + (" v" if r["vertical"] else "")
    head = f'<div class="{cls}" style="--paper:{r["paper"]};--ink:{r.get("ink", "#FFFDF6")};--tint:{r.get("tint") or "#000"};--ta:{r.get("tint_a", 0)}">'
    t = f'<h3 class="ttl" style="{st}">{ttl}</h3>'
    sm = lambda c, x: f'<p class="sm {c}">{E(x)}</p>' if x else ""
    if layout == "photo/c1" and r["comp"] == "band":
        return head + img(box=(0, 0, 100, 108)) + t + sm("date", date) + sm("yr", year) + "</div>"
    if layout == "photo/c1":
        return head + img() + '<i class="tint"></i>' + f'<div class="blk">{t}<i class="rl"></i>{sm("date", date)}</div></div>'
    if layout == "mag/c-mast":
        return head + img() + '<i class="st"></i><i class="sb"></i><p class="mast">TRAVEL</p>' + sm("issue", extra) + t + sm("date", date) + "</div>"
    if layout == "album/cover-board":
        return head + f'<div class="pr" style="left:6cqw;top:6cqw;width:88cqw;height:76cqw"><img src="img/{photo}.jpg" alt="" style="{op}"></div>' + t + sm("date", f"{year}. {date}") + "</div>"
    if layout == "b/c-window":
        return head + img() + f'<div class="blk">{sm("yr", year)}{t}</div>' + sm("date", date) + sm("cnt", extra) + "</div>"
    if r["vertical"]: extra, date = extra.split(", ")[-1], f"{year}년 {date}"   # upright: the short half of the count, the year joins the date
    return head + img() + ("" if r["vertical"] else sm("yr", year)) + t + (f'<p class="line">{E(extra)}</p>' if extra else "") + sm("date", date) + '<p class="sm imp">여행 한 권</p></div>'

CSS = r"""/* r59 fable: cover type. .c = one cover (3:4, lengths in cqw). Photo boxes and papers are today's theme.css values:
   only the words change. Faces are the ones the book runtime already bundles. */
@font-face{font-family:"Pretendard";font-weight:45 920;src:url(../../../app/assets/book/fonts/PretendardVariable.ttf)}
@font-face{font-family:"MaruBuri";font-weight:300;src:url(../../../app/assets/book/fonts/MaruBuri-Light.woff2)}
@font-face{font-family:"MaruBuri";font-weight:400;src:url(../../../app/assets/book/fonts/MaruBuri-Regular.woff2)}
@font-face{font-family:"MaruBuri";font-weight:600;src:url(../../../app/assets/book/fonts/MaruBuri-SemiBold.woff2)}
@font-face{font-family:"SUIT";font-weight:500;src:url(../../../app/assets/book/fonts/SUIT-Medium.woff2)}
@font-face{font-family:"SUIT";font-weight:700;src:url(../../../app/assets/book/fonts/SUIT-Bold.woff2)}
@font-face{font-family:"Instrument Serif";src:url(../../../app/assets/book/fonts/InstrumentSerif-Regular.woff2)}
@font-face{font-family:"NSR";font-weight:700;src:url(../../r58-shape/page/i/NanumSquareRoundB.woff2)}
@font-face{font-family:"NSR";font-weight:800;src:url(../../r58-shape/page/i/NanumSquareRoundEB.woff2)}
.c{position:absolute;inset:0;container-type:inline-size;overflow:hidden;background:var(--paper);color:var(--ink);word-break:keep-all;font-family:"Pretendard",sans-serif}
.c p,.c h3{position:absolute;margin:0;white-space:nowrap}
.c .ph,.c .pr{position:absolute;overflow:hidden;background:#cfc9bd}
.c img{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;display:block}
.c .ttl{line-height:1.18}
.c.v .ttl{writing-mode:vertical-rl;line-height:1}
/* the small print: one voice on every cover */
.c .sm{font:500 3cqw/1 "Pretendard";letter-spacing:.05em;font-variant-numeric:tabular-nums;opacity:.74}
.c .yr{letter-spacing:.16em}
.c .imp{font-weight:600;letter-spacing:.22em}
.c .line{font:400 3.5cqw/1 "MaruBuri";letter-spacing:.02em;opacity:.86}
.c .ttl{word-spacing:-.12em}

/* a/c-paper: paper above, photo below. Title at the head of the paper (or upright at its right), the date on the photo's shoulder */
.k-a-c-paper .yr{left:8cqw;top:9.4cqw}
.k-a-c-paper .ttl{left:7.6cqw;top:15cqw}
.k-a-c-paper .line{left:8cqw;top:36cqw}
.k-a-c-paper .line::before{content:"";position:absolute;left:0;top:-3.6cqw;width:7cqw;height:.3cqw;background:currentColor;opacity:.7}
.k-a-c-paper.v .ttl{left:7.4cqw;top:9.4cqw}
.k-a-c-paper.v .line{left:23cqw;top:9.8cqw;writing-mode:vertical-rl;letter-spacing:.14em}
.k-a-c-paper.v .line::before{display:none}
.k-a-c-paper .date{left:8cqw;top:59.4cqw}
.k-a-c-paper .imp{right:8cqw;top:59.4cqw}
/* a/c-plate: the big square photo, the title under it */
.k-a-c-plate .ttl{left:7.8cqw;top:100cqw}
.k-a-c-plate .line{left:8cqw;top:113.6cqw}
.k-a-c-plate .date{left:8cqw;top:122.4cqw}
.k-a-c-plate .imp{right:8cqw;top:122.4cqw}
.k-a-c-plate .yr{display:none}
/* b/c-window: the record card. Year (the theme's one accent) and title stand on the photo's top edge, the date at their right */
.k-b-c-window .blk{position:absolute;left:8cqw;bottom:calc(133.33cqw - 42.6cqw);display:flex;flex-direction:column;gap:3.2cqw}
.k-b-c-window .blk>*{position:static}
.k-b-c-window .ttl{line-height:1;margin-left:-.03em}
.k-b-c-window .yr{color:#A3391F;opacity:1;font-weight:600}
.k-b-c-window .date{right:8cqw;bottom:calc(133.33cqw - 42cqw)}
.k-b-c-window .cnt{left:8cqw;top:113.4cqw}
/* diary/c-window: photo above, everything centred on the paper under it */
.k-diary-c-window .ttl{left:0;right:0;top:98cqw;text-align:center;line-height:1.3}
.k-diary-c-window .date{left:0;right:0;top:113cqw;text-align:center}
.k-diary-c-window .yr{display:none}
.k-diary-c-window .imp{left:0;right:0;top:123.6cqw;text-align:center;text-indent:.22em}
/* album/cover-board: the white-bordered print stays; the name under it, letters set apart, the date at its right */
.k-album-cover-board .pr{background:#FBFAF5;box-shadow:0 .4cqw 1.4cqw rgba(60,45,25,.28)}
.k-album-cover-board .pr img{inset:2.64cqw;width:calc(100% - 5.28cqw);height:calc(100% - 5.28cqw)}
.k-album-cover-board .ttl{left:6.4cqw;top:92cqw;line-height:1}
.k-album-cover-board .date{right:6.4cqw;top:100.4cqw}
/* photo/c1: the title goes where the photo is calm; no black shade, a tint in the photo's own dark colour only as strong as needed */
.k-photo-c1 .tint{position:absolute;inset:0;opacity:var(--ta)}
.k-photo-c1.w-bl .tint{background:linear-gradient(0deg,var(--tint),transparent 42%)}
.k-photo-c1.w-tl .tint{background:linear-gradient(180deg,var(--tint),transparent 40%)}
.k-photo-c1.w-vr .tint{background:linear-gradient(270deg,var(--tint),transparent 40%)}
.k-photo-c1.w-vl .tint{background:linear-gradient(90deg,var(--tint),transparent 40%)}
.k-photo-c1 .blk{position:absolute;display:flex;flex-direction:column;gap:3.4cqw;color:#FFFDF6}
.k-photo-c1 .blk>*{position:static}
.k-photo-c1 .rl{width:9cqw;height:.3cqw;background:currentColor;opacity:.8}
.k-photo-c1 .blk .sm{opacity:.92}
.k-photo-c1.w-bl .blk{left:8cqw;bottom:10cqw}
.k-photo-c1.w-tl .blk{left:8cqw;top:10cqw}
.k-photo-c1.w-vr .blk{right:8.6cqw;top:23cqw;flex-direction:row-reverse;align-items:flex-start}
.k-photo-c1.w-vl .blk{left:8.6cqw;top:10cqw;flex-direction:row;align-items:flex-start}
.k-photo-c1.v .rl{width:.3cqw;height:9cqw}
.k-photo-c1.v .blk .sm{writing-mode:vertical-rl}
/* photo/c1, no calm place (faces everywhere): the words leave the photo for a paper band */
.k-photo-c1.w-band .ttl{left:7.8cqw;top:114.6cqw;line-height:1}
.k-photo-c1.w-band .date{right:8cqw;top:122.2cqw}
.k-photo-c1.w-band .yr{right:8cqw;top:116cqw}
/* mag/c-mast: masthead smaller and wider-spaced, the issue line under it, shades in the photo's dark colour */
.k-mag-c-mast{color:#FFFDF6}
.k-mag-c-mast .st{position:absolute;inset:0 0 auto 0;height:36%;background:linear-gradient(var(--tint),var(--tint) 45%,transparent);opacity:.7}
.k-mag-c-mast .sb{position:absolute;inset:auto 0 0 0;height:42%;background:linear-gradient(0deg,var(--tint),transparent);opacity:.84}
.k-mag-c-mast .mast{left:0;right:0;top:8.4cqw;text-align:center;font:400 12cqw/1 "Instrument Serif",serif;letter-spacing:.24em;text-indent:.24em}
.k-mag-c-mast .issue{left:0;right:0;top:24.6cqw;text-align:center;letter-spacing:.22em;text-indent:.22em;opacity:.9}
.k-mag-c-mast .ttl{left:7.6cqw;bottom:15.4cqw;line-height:1}
.k-mag-c-mast .date{left:8cqw;bottom:9cqw;opacity:.92}
"""

NAMES = {"a/c-paper": "여백의 책 (제목 위·사진 아래)", "a/c-plate": "여백의 책 (기본)", "b/c-window": "기록 카드", "photo/c1": "사진만",
         "diary/c-window": "일기", "album/cover-board": "앨범", "mag/c-mast": "잡지"}
WAYS = {"head": "가로, 종이 머리", "upright": "세로쓰기", "bl": "사진 왼쪽 아래", "tl": "사진 왼쪽 위", "vr": "사진 오른쪽 세로", "vl": "사진 왼쪽 세로",
        "band": "얼굴 많음 → 종이 띠로", "mast": "제호 + 왼쪽 아래"}


def main():
    specs, prev = [], {}
    for b in sorted(BOOKS, key=lambda b: b[9]):          # in the order the books were made
        r = rule(b[1], HERE / "img" / f"{b[2]}.jpg", b[3], b[7], prev.get(b[1]), b[8]); prev[b[1]] = r["comp"]; specs.append((b, r))
    specs.sort(key=lambda x: BOOKS.index(x[0]))
    for b, r in specs: print(b[0], {k: v for k, v in r.items() if k not in ("layout", "paper", "lines")})
    (HERE / "covers.css").write_text(CSS, encoding="utf-8", newline="\n")
    pairs = "".join(
        f'<figure><div class="two"><div class="bk"><img src="now/{b[0]}.jpg" alt=""></div><div class="bk">{cover(b, r)}</div></div>'
        f'<figcaption><b>{E(b[3])}</b> · {NAMES[b[1]]}<br>{r["face"]} {r["weight"]} · {r["size"]}cqw · 자간 {r["track"]:+.2f}em · {WAYS[r["comp"]]}</figcaption></figure>'
        for b, r in specs)
    (HERE / "covers.html").write_text(f"""<!doctype html>
<html lang="ko"><head><meta charset="utf-8"><title>여행 한 권 · 표지 글자 r59 (fable)</title>
<link rel="stylesheet" href="covers.css">
<style>
html,body{{margin:0}}
body{{width:1500px;padding:26px 30px 34px;box-sizing:border-box;background:#F3EEE6;color:#2B241E;font-family:"Pretendard",sans-serif;word-break:keep-all}}
h1{{margin:0 0 6px;font:700 23px/1.3 "Pretendard";letter-spacing:-.01em}}
.lead{{margin:0 0 22px;font:400 14.5px/1.6 "Pretendard";color:#5E554B;max-width:1180px}}
.grid{{display:grid;grid-template-columns:repeat(3,1fr);gap:30px 36px}}
figure{{margin:0}}
.two{{display:flex;gap:14px}}
.two::before{{content:"지금";order:0}}
.bk{{position:relative;width:216px;height:288px;flex:none;box-shadow:0 0 0 .5px rgba(60,45,30,.25),2px 6px 14px -4px rgba(60,40,20,.35)}}
.bk>img{{width:100%;height:100%;display:block}}
.two{{position:relative;padding-top:22px}}
.two::before,.two::after{{position:absolute;top:0;font:600 12.5px/1 "Pretendard";color:#7A6F63}}
.two::before{{left:0}}.two::after{{content:"제안";left:230px}}
figcaption{{margin-top:10px;font:400 12.5px/1.55 "Pretendard";color:#5E554B}}figcaption b{{font-weight:700;color:#2B241E}}
</style></head><body>
<h1>표지 글자 r59 — 사진·종이·배치는 그대로, 글자만</h1>
<p class="lead">왼쪽은 앱 엔진이 지금 그리는 표지, 오른쪽은 같은 틀에 글자 규칙만 바꾼 것. 글꼴·크기·자간·자리·글자색은 전부 gen.py 의 rule() 이 사진과 제목에서 계산한 값이다(손으로 맞춘 값 없음). 천 없음, 새 글꼴 없음(앱에 이미 든 마루부리·프리텐다드·SUIT).</p>
<div class="grid">{pairs}</div>
</body></html>""", encoding="utf-8", newline="\n")

    by = {b[0]: (b, r) for b, r in specs}
    bk = lambda k, e, gift="": f'<div class="bk s1" style="--e:{e}"><i class="sh"></i><i class="pg2"></i><i class="pg"></i><div class="cv">{cover(*by[k])}</div>{gift}</div>'
    row = lambda a, b, c, d, g="": f'<div class="row"><div class="bks">{bk(a[0], a[1], g)}{bk(b[0], b[1])}</div><div class="plank"></div><div class="cap"><div>{c}</div><div>{d}</div></div></div>'
    (HERE / "home.html").write_text(HOME.replace("__ROWS__",
        row(("bali", "#EDE8DE"), ("canada", "#EDE8DE"), "<b>5월, 7박 8일</b>지우 님의 선물", "<b>2025년 12월, 9박 10일</b>", '<i class="gift"></i>')
        + row(("italy", "#DFE4E1"), ("cebu", "#3E87A3"), "<b>2024년 9월, 6박 7일</b>", "<b>2024년 4월, 7박 8일</b>")), encoding="utf-8", newline="\n")


# Home = r57 「나 · 창가 책장」 + r58 shape 1 (CSS copied from r58-shape/page/index.html, --r fixed at 1). #nsr = the same in NanumSquareRound.
HOME = r"""<!doctype html>
<html lang="ko"><head><meta charset="utf-8"><title>여행 한 권 · 홈 r59 (fable)</title>
<link rel="stylesheet" href="covers.css">
<style>
*{box-sizing:border-box}
html,body{margin:0;background:#2a2521}
.scr{--r:1;--ui:"Pretendard",sans-serif;--hw:700;--bw:600;--cw:600;position:relative;width:412px;height:892px;overflow:hidden;color:#3B281C;font-family:var(--ui);background:linear-gradient(180deg,#F9F1E4,#F3E7D5 60%,#EBDBC4)}
.scr:target{--ui:"NSR",sans-serif;--hw:800;--bw:800;--cw:700}
.hd{position:relative;padding:34px 12px 0 26px;display:flex;height:112px}.hd b{display:block;font:var(--hw) 26px/1.2 var(--ui);letter-spacing:-.025em}.hd span{font:400 14px/1.5 var(--ui);color:#6E5443}.hd i{margin-left:auto;display:flex}.hd svg{width:48px;height:48px;padding:12.5px;fill:none;stroke:#3B281C;stroke-width:1.9;stroke-linecap:round;stroke-linejoin:round}
.sun{position:absolute;left:0;top:98px;width:412px;height:290px}
.row{position:relative;padding-top:44px}.row+.row{padding-top:20px}.bks{position:relative;z-index:2;display:flex;gap:28px;padding-left:34px;margin-bottom:-7px}
.plank{position:relative;z-index:1;margin:0 14px;height:19px;border-radius:9px;background:linear-gradient(180deg,#DDB385 0,#D3A676 7px,#EBCBA2 8px,#BE8A5B 10px,#AF7B4F 15px,#9C6A40)}
.plank::after{content:"";position:absolute;left:12px;right:-8px;top:100%;height:14px;background:linear-gradient(180deg,rgba(112,68,34,.32),rgba(112,68,34,0));filter:blur(4px)}
.cap{display:flex;gap:28px;padding:17px 0 0 36px;height:58px}.cap div{width:158px;font:400 13px/1.4 var(--ui);color:#6E5443}.cap b{display:block;font:var(--cw) 14px/1.45 var(--ui);color:#3B281C}
.btn{position:absolute;bottom:22px;height:52px;border-radius:26px;display:flex;align-items:center;font:var(--bw) 15.5px/1 var(--ui);padding:0 24px}.b1{left:20px;background:#FFFAF0;box-shadow:0 5px 12px -5px rgba(90,52,24,.45)}.b2{right:20px;background:#523626;color:#FFF4E2;box-shadow:0 7px 16px -7px rgba(70,36,14,.75)}
.bk{position:relative;width:158px;aspect-ratio:3/4;flex:none}.bk>*{position:absolute}.cv{inset:0;overflow:hidden;z-index:2}.cv::after{content:"";position:absolute;inset:0;border-radius:inherit;pointer-events:none}
.gift{z-index:3;right:14px;top:-5px;width:23px;height:35px;background:#B0563A;clip-path:polygon(0 0,100% 0,100% 100%,50% 80%,0 100%)}
.s1 .cv{box-shadow:0 1px 1px rgba(90,52,24,.25);border-radius:calc(2px + 5px*var(--r)) calc(4px + 14px*var(--r)) calc(4px + 14px*var(--r)) calc(2px + 5px*var(--r))}
.s1 .sh{left:5%;right:-7%;top:6%;bottom:-1%;border-radius:18px;background:rgba(122,76,40,.42);filter:blur(9px)}
.s1 .cv::after{background:linear-gradient(90deg,rgba(70,40,18,.15),transparent 3%,rgba(70,40,18,.2) 5%,rgba(255,250,238,.2) 6.4%,transparent 8%);box-shadow:inset 0 1.5px 1px rgba(255,252,244,.55),inset -1.5px -1.5px 2px rgba(90,52,24,.2)}
.s1 .pg{right:-6px;top:4px;bottom:0;width:30px;border-radius:0 calc(3px + 12px*var(--r)) calc(3px + 12px*var(--r)) 0;background:repeating-linear-gradient(90deg,#FFF9EC 0 1px,#E3D2B6 1px 2px)}
.s1 .pg2{left:3px;right:-8.5px;top:1px;bottom:-3px;border-radius:calc(2px + 5px*var(--r)) calc(4px + 14px*var(--r)) calc(4px + 14px*var(--r)) calc(2px + 5px*var(--r));background:color-mix(in srgb,var(--e) 72%,#8a6a4c)}
</style></head><body>
<div class="scr" id="nsr">
<svg class="sun" viewBox="0 0 412 290" aria-hidden="true"><g fill="#FFF8E4" style="filter:blur(2.2px)"><path d="M196 10L294 22L262 130L164 118zM303 23L401 35L369 143L271 131zM161 127L259 139L227 247L129 235zM268 140L366 152L334 260L236 248z"/></g></svg>
<div class="hd"><div><b>내 책장</b><span>여행 네 권, 사진 183장</span></div><i><svg viewBox="0 0 24 24"><path d="M4 7h9M19 7h1M4 17h1M11 17h9"/><circle cx="16" cy="7" r="2.6"/><circle cx="8" cy="17" r="2.6"/></svg><svg viewBox="0 0 24 24"><rect x="4" y="4" width="6.6" height="12" rx="1.2"/><rect x="13.4" y="4" width="6.6" height="12" rx="1.2"/><path d="M3 20h18"/></svg></i></div>
__ROWS__
<div class="btn b1">선물 받기</div><div class="btn b2">+ 새 책</div>
</div></body></html>"""


def demo():
    assert [size_for(n) for n in (2, 3, 4, 6, 8, 12)] == [14, 12.5, 10.5, 9, 7.6, 6.8]
    assert all(size_for(n) * n * (1 + tracking("MaruBuri", n, False)) <= 62 for n in range(2, 9)), "a one-line title stays inside 62% of the cover"
    assert lines("발리") == ["발리"] and lines("우리 둘의 첫 유럽 여행") == ["우리 둘의 첫", "유럽 여행"] and lines("가을, 교토를 걷다") == ["가을, 교토를 걷다"]
    assert hangul_only("캐나다") and not hangul_only("LA 2주") and not hangul_only("제주 한 달")
    assert contrast(rgb(paper_ink(Image.new("RGB", (9, 12), (20, 160, 170)), "#F4F3EF", "#141414")), rgb("#F4F3EF")) >= 7
    assert paper_ink(Image.new("RGB", (9, 12), (128, 128, 128)), "#F4F3EF", "#141414") == "#141414", "a grey photo keeps the theme ink"


if __name__ == "__main__":
    demo(); main()
