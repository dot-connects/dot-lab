"""Contact sheet of a variant's 6 pages (for looking): python sheet.py photo-before [cols]"""
import sys, pathlib
from PIL import Image
H = pathlib.Path(__file__).parent
name = sys.argv[1]; cols = int(sys.argv[2]) if len(sys.argv) > 2 else 3
fs = sorted(H.glob(f"img/{name}-*.jpg"), key=lambda p: int(p.stem.rsplit("-", 1)[1]))
w, h, g = 450, 600, 12
rows = -(-len(fs) // cols)
s = Image.new("RGB", (cols * (w + g) + g, rows * (h + g) + g), "#888")
for i, f in enumerate(fs): s.paste(Image.open(f).resize((w, h), Image.LANCZOS), (g + (i % cols) * (w + g), g + (i // cols) * (h + g)))
out = pathlib.Path(sys.argv[3] if len(sys.argv) > 3 else H / "img" / f"_sheet-{name}.jpg"); s.save(out, quality=88); print(out)
