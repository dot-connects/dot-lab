"""Contact sheet for checking: python sheet.py out.jpg cols width img1 img2 ..."""
import sys
from PIL import Image
out, cols, w = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]); fs = sys.argv[4:]
ims = [Image.open(f).convert("RGB") for f in fs]; ims = [i.resize((w, round(i.height * w / i.width)), Image.LANCZOS) for i in ims]
h = max(i.height for i in ims); rows = -(-len(ims) // cols)
s = Image.new("RGB", (cols * (w + 16) + 16, rows * (h + 16) + 16), "#888")
for k, i in enumerate(ims): s.paste(i, (16 + (k % cols) * (w + 16), 16 + (k // cols) * (h + 16)))
s.save(out, quality=88)
