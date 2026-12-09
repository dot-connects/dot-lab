import sys
from PIL import Image, ImageDraw, ImageFont
S = sys.argv[1]
F = r"C:\Windows\Fonts\malgunbd.ttf"
PAPER, INK, SUN, GRASS = (255, 253, 246), (36, 51, 31), (255, 216, 77), (217, 242, 201)

def frame(src, l1, l2, out, bg, lens=None):
    W, H = 1080, 1920
    im = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(im); f = ImageFont.truetype(F, 84)
    d.text((W // 2, 150), l1, font=f, fill=INK, anchor="mm")
    bb = d.textbbox((W // 2, 270), l2, font=f, anchor="mm")
    d.rounded_rectangle((bb[0] - 22, bb[1] - 14, bb[2] + 22, bb[3] + 20), radius=26, fill=SUN)
    d.text((W // 2, 270), l2, font=f, fill=INK, anchor="mm")
    raw = Image.open(src).convert("RGB")
    sw = 660; k = sw / raw.width; sh = int(raw.height * k)
    shot = raw.resize((sw, sh), Image.LANCZOS)
    x, y = (W - sw) // 2, 400
    pad, r = 18, 66
    d.rounded_rectangle((x - pad, y - pad + 8, x + sw + pad, y + sh + pad + 8), radius=r + pad, fill=INK)
    d.rounded_rectangle((x - pad, y - pad, x + sw + pad, y + sh + pad), radius=r + pad, fill=INK)
    m = Image.new("L", (sw, sh), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, sw - 1, sh - 1), radius=r, fill=255)
    im.paste(shot, (x, y), m)
    if lens:   # magnify the same screen around (cx, cy): the pet is small at real size
        cx, cy, half, R, ox, oy = lens
        z = raw.crop((cx - half, cy - half, cx + half, cy + half)).resize((2 * R, 2 * R), Image.LANCZOS)
        px, py = x + cx * k, y + cy * k
        d.line((px, py, ox, oy), fill=SUN, width=8)
        d.ellipse((px - 46, py - 46, px + 46, py + 46), outline=SUN, width=8)
        d.ellipse((ox - R - 12, oy - R - 12, ox + R + 12, oy + R + 12), fill=SUN)
        cm = Image.new("L", (2 * R, 2 * R), 0); ImageDraw.Draw(cm).ellipse((0, 0, 2 * R - 1, 2 * R - 1), fill=255)
        im.paste(z, (ox - R, oy - R), cm)
    im.save(out)

frame(f"{S}/full-k1.png", "진짜 고양이를 비추고", "캡슐로 쏙 뽑아요", f"{S}/act/act-camera.png", PAPER)
frame(f"{S}/full-p4.png", "뽑은 털뭉치가", "홈 화면을 걸어 다녀요", f"{S}/act/act-homepet.png", GRASS,
      lens=(605, 1925, 120, 180, 760, 1000))
