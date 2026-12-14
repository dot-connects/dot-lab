"""Contact sheet of a video, one tile every 0.5 s: python sheet_mp4.py <video> <out.jpg>  (tiles 270x480, 10 per row)."""
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image, ImageDraw

src, dst = sys.argv[1], sys.argv[2]
with tempfile.TemporaryDirectory() as d:
    subprocess.run(["ffmpeg", "-v", "error", "-threads", "2", "-i", src, "-vf", "fps=2,scale=270:480", "-q:v", "3", f"{d}/t-%03d.jpg"], check=True)
    tiles = sorted(Path(d).glob("t-*.jpg"))
    rows = -(-len(tiles) // 10)
    sheet = Image.new("RGB", (2700, 480 * rows), "black")
    for i, p in enumerate(tiles):
        im = Image.open(p)
        ImageDraw.Draw(im).text((6, 4), f"{i / 2:.1f}", fill="yellow", stroke_width=2, stroke_fill="black")
        sheet.paste(im, (i % 10 * 270, i // 10 * 480))
    sheet.save(dst, quality=88)
print(dst, len(tiles))
