"""r59 cover type rule, runnable. Every choice below comes from (theme, title, photo, subject point, neighbours): no hand placing.
subject = the editor's fx, fy (already in the /layout answer). python rule.py  -> choices printed, covers.html + home.html written."""
import colorsys, json, pathlib, re, sys
import numpy as np
from PIL import Image
D = pathlib.Path(__file__).parent
CREAM = (255, 250, 240)

def lum(c):
    v = [x / 255 for x in c]; v = [x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in v]; return .2126 * v[0] + .7152 * v[1] + .0722 * v[2]
def con(a, b):
    a, b = sorted((lum(a), lum(b))); return (b + .05) / (a + .05)
def hexs(c): return '#%02X%02X%02X' % tuple(int(round(x)) for x in c)
def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))

def ink(name, paper, want=7):
    """title colour: the photo's own strongest hue, made dark until it reads 7:1 on the paper."""
    a = np.asarray(Image.open(D / f'img/{name}.jpg').convert('RGB').resize((48, 48))).reshape(-1, 3) / 255
    hsv = np.array([colorsys.rgb_to_hsv(*p) for p in a]); w = hsv[:, 1] ** 1.5 * np.clip(hsv[:, 2], .12, 1)
    if hsv[:, 1].mean() < .12: return '#33291F'
    h = np.histogram(hsv[:, 0], 24, (0, 1), weights=w)[0]; k = int((h + .5 * np.roll(h, 1) + .5 * np.roll(h, -1)).argmax()); hue = (k + .5) / 24
    for l in np.arange(.40, .08, -.01):
        c = [x * 255 for x in colorsys.hls_to_rgb(hue, l, .42)]
        if con(c, rgb(paper)) >= want: return hexs(c)

def lines(title):
    """size (cqw), rows, letter spacing for a title of 2..12 letters."""
    n = len(re.sub(r'\s', '', title))
    size, ls = {2: (13.5, .10), 3: (12.5, .06), 4: (11.5, .03)}.get(n, (10.5, 0) if n <= 6 else (9.6, -.01) if n <= 9 else (8.6, -.01))
    rows = [title]
    if n > 6 and ' ' in title:
        ws = title.split(' '); cut = min(range(1, len(ws)), key=lambda i: abs(len(''.join(ws[:i])) - len(''.join(ws[i:])))); rows = [' '.join(ws[:cut]), ' '.join(ws[cut:])]
    wide = max(sum(.42 if c == ' ' else .93 if ord(c) > 0x2000 else .58 for c in r) + ls * len(r) for r in rows)
    return min(size, 82 / wide), rows, ls, wide

def crop(name, fx, fy, w, h):
    """the photo as CSS object-fit:cover shows it in a w x h box, 1 px = .5 cqw; plus the subject's place in it."""
    m = Image.open(D / f'img/{name}.jpg').convert('RGB'); W, H = m.size; k = max(w / W, h / H); vw, vh = w / k, h / k
    aim = lambda v: min(100, max(0, 50 + (v - 50) * 2)) / 100
    x, y = (W - vw) * aim(fx), (H - vh) * aim(fy)
    return np.asarray(m.crop((int(x), int(y), int(x + vw), int(y + vh))).resize((int(w * 2), int(h * 2)))).astype(float), ((fx / 100 * W - x) / vw * w, (fy / 100 * H - y) / vh * h)

def place(name, fx, fy, title, taken, top=0):
    """full-photo covers: the calmest free place away from the subject. Returns the place, its colour and how much shade it needs."""
    size, rows, ls, wide = lines(title); a, (sx, sy) = crop(name, fx, fy, 100, 133.33); g = a.mean(2)
    e = np.hypot(np.gradient(g)[0], np.gradient(g)[1]); w, h = size * wide, size * 1.25 * len(rows) + 8; n = len(title); out = []
    P = {'tl': (9, 11, w, h), 'tc': (50 - w / 2, 12, w, h), 'tr': (91 - w, 11, w, h), 'bl': (9, 124 - h - 5, w, h), 'br': (91 - w, 124 - h - 5, w, h)}
    if 3 <= n <= 6 and re.fullmatch(r'[가-힣]+', title): P |= {'vr': (91 - size, 11, size, size * 1.02 * n), 'vl': (9, 11, size, size * 1.02 * n)}
    for k, (x, y, w1, h1) in P.items():
        q = (slice(int(max(0, y) * 2), int((y + h1) * 2)), slice(int(max(0, x) * 2), int((x + w1) * 2)))
        dx, dy = max(x - sx, 0, sx - x - w1), max(y - sy, 0, sy - y - h1); near = max(0, 1 - np.hypot(dx, dy) / 30)
        px = a[q].reshape(-1, 3); busy = e[q].mean() + .35 * g[q].std()
        out.append((busy + 60 * near + (9 if k in taken else 0) + (4 if k[0] == 'b' else 0), k, px))
    s, k, px = min(out, key=lambda t: t[0])
    return k, *tone(name, px), round(float(s), 1), {b: round(float(c), 1) for c, b, _ in sorted(out, key=lambda t: t[0])}

def foot(name, fx, fy):
    """the date's other home: one small line at the foot of the photo. It needs 4.5:1, so its own colour and shade."""
    a, _ = crop(name, fx, fy, 100, 133.33); px = a[232:256, 18:182].reshape(-1, 3); br = px[np.argsort(px.mean(1))][int(len(px) * .92)]; sh = 0
    while con(CREAM, br * (1 - sh)) < 4.5 and sh < .7: sh += .04
    return round(sh, 2)
def tone(name, px):
    """cream letters when the place is dark enough; on a bright place the photo's own dark ink; a shade only as the last way."""
    o = np.argsort(px.mean(1)); br, dk = px[o][int(len(o) * .92)], px[o][int(len(o) * .08)]; shade = 0
    while con(CREAM, br * (1 - shade)) < 3.2 and shade < .6: shade += .04
    if shade > .16:
        d = ink(name, hexs(px.mean(0)), 5.5)
        if d and con(rgb(d), dk) >= 3.2: return d, 0
    return hexs(CREAM), round(shade, 2)

CROWDED = 25
PAPER = {'a': '#F7F3EA', 'b': '#EFEFEA', 'photo': '#FBFAF6', 'mag': '#F6F4EE', 'diary': '#FBF2DF', 'album': '#EEE7DA'}
SERIF = {'a', 'diary', 'mag'}
def cover(b, taken=()):
    t, name, title = b['theme'], b['img'], b['title']; size, rows, ls, wide = lines(title); fx, fy = b['at']
    st = f'--s:{size:.2f}cqw;--ls:{ls}em;--p:{min(100, max(0, 50 + (fx - 50) * 2))}% {min(100, max(0, 50 + (fy - 50) * 2))}%'
    H = f'<h3>{"<br>".join(rows)}</h3><p>{b["sub"]}</p>'; mark = '<u>여행 한 권</u>'; img = f'<div class="im"><img src="img/{name}.jpg" alt=""></div>'
    n = len(title); y0 = 10 + size * 1.25 * len(rows) + 2.2 + 5.2; st += f';--top:{y0 + 5.5 + (7 if t == "mag" else 0):.1f}cqw'
    if t == 'photo':
        k, c, sh, best, why = place(name, fx, fy, title, taken)
        if best <= CROWDED:   # the title needs 3:1, the small date 4.5:1: so the date always sits at the foot, with its own shade
            low, sf = True, foot(name, fx, fy)
            return k, f'<div class="cv full {k} go{" low" if low else ""}" style="{st};--sh:{sh};--sf:{sf};--i:{c}">{img}<i class="sd"></i><i class="sf"></i><div class="tx">{H}</div>{mark}</div>', dict(place=k, color=c, shade=sh, foot=sf, score=why)
        why = 'crowded: words leave the photo'; k = 'foot'
    if t == 'mag':
        big = min(1.55 * size, 78 / wide); a, (sx, sy) = crop(name, fx, fy, 100, 133.33); q = a[20:int((26 + big * 1.2) * 2), int(100 - big * wide):int(100 + big * wide)]; g = q.mean(2)
        s0 = np.hypot(*np.gradient(g)).mean() + .35 * g.std()
        if s0 <= CROWDED:
            c, sh = tone(name, q.reshape(-1, 3)); return 'mast', f'<div class="cv full mag my low" style="{st};--s:{big:.2f}cqw;--sh:{sh:.2f};--sf:{foot(name, fx, fy)};--i:{c}">{img}<i class="sd"></i><i class="sf"></i><div class="tx"><em>TRAVEL</em>{H}</div>{mark}</div>', dict(place='masthead', color=c, shade=sh, size=round(big, 1), score=round(float(s0), 1))
        why = f'crowded ({s0:.0f}): words leave the photo'; k = 'c'; H = '<em>TRAVEL</em>' + H
    col = ink(name, PAPER[t]); W, Hh = Image.open(D / f'img/{name}.jpg').size
    if t == 'a':   # three settings of the same parts; the shelf's neighbour never repeats
        opts = ['v', 'l', 'c'] if Hh > W and 3 <= n <= 6 and re.fullmatch(r'[가-힣]+', title) else ['l', 'c']   # upright beside the photo only if the photo stands too
        k = next((o for o in opts if o not in taken), opts[0])
    elif t in ('b', 'diary'): k = t
    return k, f'<div class="cv pap k-{k} {"my" if t in SERIF else "go"}" style="{st};--c:{PAPER[t]};--i:{col}">{img}<div class="tx">{H}</div>{mark}</div>', dict(place=k, ink=col, size=round(size, 1), contrast=round(con(rgb(col), rgb(PAPER[t])), 1), **({'why': why} if t in ('photo', 'mag') else {}))

BOOKS = [dict(key='bali', theme='a', img='bali', title='발리', sub='2026년 5월 1일 – 8일', at=(35, 50)), dict(key='canada', theme='a', img='canada', title='캐나다', sub='2025년 12월 18일 – 27일', at=(16, 70)),
         dict(key='italy', theme='b', img='italy', title='이탈리아', sub='2024년 9월 28일 – 10월 4일', at=(30, 45)), dict(key='cebu', theme='photo', img='cebu', title='세부', sub='2024년 4월 27일 – 5월 4일', at=(38, 45)),
         dict(key='kyoto', theme='diary', img='kyoto', title='교토', sub='2025년 11월 21일 – 24일', at=(50, 58)), dict(key='jeju', theme='mag', img='jeju', title='제주', sub='2026년 6월 12일 – 14일', at=(72, 45))]
THEME = dict(a='여백의 책', b='기록 카드', photo='사진만', diary='일기', mag='잡지')
def shelf(books):
    out, taken = {}, []
    for b in books:
        k, h, info = cover(b, taken[-3:]); taken.append(k); out[b['key']] = h; print(b['key'], b['title'], json.dumps(info, ensure_ascii=False))
    return out
exec((D / 'page.py').read_text(encoding='utf8')) if __name__ == '__main__' else None
