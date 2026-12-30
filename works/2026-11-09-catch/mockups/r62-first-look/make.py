"""r62 before/after screens: real app renders with only the new words painted on. make.py <travel shots dir>"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
W = Path(__file__).resolve().parents[3]
SHOTS, OUT = Path(sys.argv[1]), Path(__file__).parent / "site"
F = str(W / "2026-11-24-travel-book/app/assets/book/fonts/PretendardVariable.ttf")
def font(px, w):
    f = ImageFont.truetype(F, px); f.set_variation_by_axes([w]); return f
def wipe(im, box, sx):
    """repaint box row by row with the background colour at column sx"""
    d = ImageDraw.Draw(im)
    for y in range(box[1], box[3]): d.line([(box[0], y), (box[2], y)], fill=im.getpixel((sx, y)))
def save(im, name): im.convert("RGB").save(OUT / name, quality=88)
PRICE = ("1권 1,500원이에요.", "마음에 안 들면 전액 환불돼요(한 달 3번까지).")
sh = Image.open(SHOTS / "d2-3-empty.png").convert("RGB")
wipe(sh, (40, 764, 700, 810), 20); save(sh, "shelf-now.jpg")
d = ImageDraw.Draw(sh)
for i, t in enumerate(PRICE): d.text((60, 785 + 44 * i), t, font=font(27, 400), fill="#5a4a3f", anchor="lm")
save(sh, "shelf-new.jpg")
ob = Image.open(SHOTS / "d1-3.png").convert("RGB"); save(ob, "intro-now.jpg")
block = ob.crop((0, 1005, 720, 1305)); wipe(ob, (0, 955, 719, 1320), 10); ob.paste(block, (0, 945))
wipe(ob, (0, 1245, 719, 1320), 10)
ImageDraw.Draw(ob).text((48, 1282), "1권 1,500원 · 마음에 안 들면 전액 환불(한 달 3번까지)", font=font(25, 600), fill="#2b2420", anchor="lm")
save(ob, "intro-new.jpg")
A = W / "2026-11-02-parking-floor/app-v2/shots/app"
for a, b in (("ob1-mock", "invite-now"), ("join-mock", "invite-new")): save(Image.open(A / f"{a}.png"), b + ".jpg")
for a, b in ((W / "2026-11-02-parking-floor/store/icon-512.png", "where"), (W / "2026-11-09-catch/out/store-icon-512.png", "catch")):
    Image.open(a).convert("RGB").resize((128, 128), Image.LANCZOS).save(OUT / f"icon-{b}.png")
