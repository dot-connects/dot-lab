"""Play store screenshots 1080x1920: a caption on top, the real screen below in a phone outline (store/listing.md).

1. StoreShotTest (-PstoreShots) draws the screens; copy them here: detail -> raw-detail.png, camera -> raw-camera.png,
   card -> raw-card.png, dex -> raw-dex.png. The home screen is a real phone's capture: raw-home-real.png (none yet).
2. From works/2026-11-09-catch: python store/shots/frame.py
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).parent
FONT = "C:/Windows/Fonts/malgunbd.ttf"
PAPER, INK, SUN, GRASS = (255, 253, 246), (36, 51, 31), (255, 216, 77), (217, 242, 201)
W, H = 1080, 1920
SHOTS = [   # file, line 1, line 2 (highlighted), background
    ("raw-detail.png", "우리 집 고양이가", "털뭉치가 돼요", GRASS),
    ("raw-camera.png", "진짜 고양이를 비추고", "캡슐로 쏙 뽑아요", PAPER),
    ("raw-card.png", "뽑은 녀석은", "캡슐에 담겨 와요", GRASS),
    ("raw-dex.png", "하나씩 뽑아서", "도감에 모아요", PAPER),
    ("raw-home-real.png", "홈 화면에서", "같이 살아요", GRASS),
]


def pet() -> Image.Image:
    """The first cell of the fur-ball sheet with its green keyed out, as the app does (ai/Sheet.keyGreen)."""
    im = Image.open(HERE / "src/cat-a09-fluff.webp").convert("RGBA")
    im = im.crop((0, 0, im.width // 4, im.height // 3))
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            k = g - max(r, b)
            if k > 60:
                px[x, y] = (0, 0, 0, 0)
            elif k > 18:
                px[x, y] = (r, max(r, b), b, a * (60 - k) // 42)
    return im.crop(im.getbbox())


def frame(src: Path, l1: str, l2: str, bg: tuple[int, int, int], out: Path, with_pet: bool = False) -> None:
    im = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(im)
    f = ImageFont.truetype(FONT, 88)
    d.text((W // 2, 150), l1, font=f, fill=INK, anchor="mm")
    bb = d.textbbox((W // 2, 270), l2, font=f, anchor="mm")
    d.rounded_rectangle((bb[0] - 22, bb[1] - 14, bb[2] + 22, bb[3] + 20), radius=26, fill=SUN)
    d.text((W // 2, 270), l2, font=f, fill=INK, anchor="mm")
    shot = Image.open(src).convert("RGB")
    sw = 704
    sh = int(sw * shot.height / shot.width)
    shot = shot.resize((sw, sh), Image.Resampling.LANCZOS)
    x, y, pad, r = (W - sw) // 2, 400, 18, 70
    d.rounded_rectangle((x - pad, y - pad, x + sw + pad, y + sh + pad), radius=r + pad, fill=INK)
    m = Image.new("L", (sw, sh), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, sw - 1, sh - 1), radius=r, fill=255)
    im.paste(shot, (x, y), m)
    if with_pet:
        p = pet()
        p = p.resize((300, 300 * p.height // p.width), Image.Resampling.LANCZOS)
        im.paste(p, (W - 300 - 24, H - p.height - 30), p)
    im.save(out)


if __name__ == "__main__":
    for i, (name, a, b, bg) in enumerate(SHOTS, 1):
        if (HERE / name).exists():
            frame(HERE / name, a, b, bg, HERE / f"shot{i}.png", with_pet=i == 1)
            print("shot", i)
        else:
            print("missing", name)
