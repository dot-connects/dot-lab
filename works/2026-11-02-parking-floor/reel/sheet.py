"""Contact sheet, one frame every 0.5 s: python sheet.py <frames dir> <out.jpg> [first_index last_index]"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw

src, out = Path(sys.argv[1]), sys.argv[2]
a, b = (int(sys.argv[3]), int(sys.argv[4])) if len(sys.argv) > 4 else (0, 39)
W, H, COLS = 270, 480, 10
idx = [n for n in range(a, b + 1)]
sheet = Image.new("RGB", (COLS * W, -(-len(idx) // COLS) * H), "#222")
for k, n in enumerate(idx):
    im = Image.open(src / f"f-{n * 15:04d}.jpg").resize((W, H), Image.LANCZOS)
    ImageDraw.Draw(im).text((8, 6), f"{n * .5:.1f}s", fill="#ff0", stroke_width=2, stroke_fill="#000")
    sheet.paste(im, (k % COLS * W, k // COLS * H))
sheet.save(out, quality=88)
print(out, sheet.size)
