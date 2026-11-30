"""Frame(s) of a clip at long side 640 with a labelled 64 px grid, for placing GT prompt points: gridshot.py clip idx..."""
import os, sys
from PIL import Image, ImageDraw
from common import ROOT
c = sys.argv[1]; out = []
for i in map(int, sys.argv[2:]):
    im = Image.open(os.path.join(ROOT, "frames", c, f"{i + 1:03d}.jpg")).convert("RGB")
    s = 640 / max(im.size); im = im.resize((round(im.width * s), round(im.height * s)))
    d = ImageDraw.Draw(im)
    for x in range(0, im.width, 64): d.line([(x, 0), (x, im.height)], fill=(255, 255, 0)); d.text((x + 2, 2), str(x), fill=(255, 255, 0))
    for y in range(0, im.height, 64): d.line([(0, y), (im.width, y)], fill=(0, 255, 255)); d.text((2, y + 2), str(y), fill=(0, 255, 255))
    d.text((im.width - 40, im.height - 14), f"#{i}", fill=(255, 0, 0)); out.append(im)
S = Image.new("RGB", (sum(o.width + 6 for o in out), max(o.height for o in out)), "white"); x = 0
for o in out: S.paste(o, (x, 0)); x += o.width + 6
os.makedirs(os.path.join(ROOT, "work", "grid"), exist_ok=True); S.save(os.path.join(ROOT, "work", "grid", c + ".jpg"), quality=85)
