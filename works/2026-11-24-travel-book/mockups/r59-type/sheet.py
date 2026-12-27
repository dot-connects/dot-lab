import pathlib, sys
from PIL import Image
H = pathlib.Path(__file__).parent / "real" / "img"; out, w = sys.argv[1], 215
ns = sys.argv[2:]; c = Image.new("RGB", (6 * (2 * w + 22), -(-len(ns) // 6) * (w * 4 // 3 + 14)), "white")
for i, n in enumerate(ns):
    for j, v in enumerate(("now", "new")): c.paste(Image.open(H / f"{n}-{v}-0.jpg").resize((w, w * 4 // 3), Image.LANCZOS), ((i % 6) * (2 * w + 22) + j * (w + 4), (i // 6) * (w * 4 // 3 + 14)))
c.save(out)
