"""Cover candidates for reel v11 -> out/cover-v2.png (the real cat over its pet) and out/cover-v2-rain.png (the rain act).
python reel/render/cover11.py   (needs out-wx11-rain/ and a10/)"""
from PIL import Image

import edit6 as e

OUT = e.R.parent.parent / "out"
rain = e.img(e.R / "out-wx11-rain" / "0040.png")   # 1.3 s: the umbrella open, the bubble "비 와! 우산 챙겨"

a = rain.copy()
cap = e.caption("비 오는 날|폰 속 우리 고양이는 *우산*", 330, 92)
a.paste(cap[0], (0, 0), cap[0])
a.save(OUT / "cover-v2-rain.png")

b = Image.new("RGB", (e.W, e.H))
cat = e.img(e.R / "a10" / "0070.jpg")
b.paste(cat.crop((0, 300, 1080, 1260)), (0, 0))                    # the real cat's face, top half
b.paste(rain.crop((0, 380, 1080, 1340)), (0, 960))                  # its pet with the umbrella, bottom half
cap = e.caption("우리 집 고양이가|*내 폰에* 살아요", 960, 96)
b.paste(cap[0], (0, 0), cap[0])
b.save(OUT / "cover-v2.png")   # chosen: the real cat over its pet = the angle in one picture
print("wrote", OUT / "cover-v2.png", OUT / "cover-v2-rain.png")
