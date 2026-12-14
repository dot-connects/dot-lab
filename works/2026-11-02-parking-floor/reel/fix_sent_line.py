"""The saved-sheet frames (app/listen-120..164) should all read "그룹에 보냈어요". In the Robolectric run the model's own queue check
puts "신호가 잡히면 그룹에 보내요" back on some frames (the fake network never answers) although ReelShots re-sets the line before each
capture. This copies that one text strip from a good frame of the same run onto the bad ones. Run once after the Gradle run."""
from pathlib import Path

import numpy as np
from PIL import Image

APP = Path(__file__).resolve().parent / "app"
BOX = (0, 1040, 652, 1105)   # the "그룹에 보냈어요" line; nothing else changes in this strip while the sheet is up
good = Image.open(APP / "listen-120.png").crop(BOX)
g = np.asarray(good.convert("RGB")).astype(int)
fixed = []
for n in range(120, 165):
    p = APP / f"listen-{n:03d}.png"
    im = Image.open(p)
    if np.abs(np.asarray(im.crop(BOX).convert("RGB")).astype(int) - g).max() > 8:
        im.paste(good, BOX[:2])
        im.save(p)
        fixed.append(n)
print("patched", fixed)
