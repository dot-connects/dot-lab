"""Final reel page: reel5.html + the emulator shots of the colour / font beat (and the night screens when they took).

    python final_build.py     -> v2/reel/reel-final.html + a/clips-final.json
Render:  <content-system venv python> v2/tools/render.py <abs v2/reel> gpu 0 948 reel-final.html 0.4 ../../v3/final/frames
"""
import io, json, os
from PIL import Image, ImageChops, ImageStat

HERE = os.path.dirname(os.path.abspath(__file__))
V2 = os.path.join(HERE, "..", "v2")
A, REC = os.path.join(V2, "reel", "a"), os.path.join(V2, "rec")
cl = json.load(open(os.path.join(A, "clips3.json")))


def still(name: str, png: str, pad_to: float | None = 2400 / 1080) -> bool:
    p = os.path.join(REC, png)
    if not os.path.exists(p) or os.path.getsize(p) < 5000:
        return False
    im = Image.open(p).convert("RGB")
    if pad_to and im.width / im.height < pad_to:   # 2340x1080 screenshot on the 2400x1080 phone: bars in the screen's own edge colour
        w = round(im.height * pad_to)
        c = Image.new("RGB", (w, im.height), im.getpixel((3, im.height // 2)))
        c.paste(im, ((w - im.width) // 2, 0)); im = c
    im.thumbnail((1200, 1200), Image.LANCZOS)
    d = os.path.join(A, name); os.makedirs(d, exist_ok=True)
    im.save(os.path.join(d, "0000.jpg"), quality=92)
    cl[name] = {"n": 1, "ar": round(im.width / im.height, 4)}
    return True


have = {n for n in ("apricot", "sky", "sage", "coral", "cream", "bagel", "shoulders", "fredoka", "playfair", "oswald") if still("lk5_" + n, f"lk5_{n}.png")}
print("looks shot:", sorted(have))
old = {"apricot": "f_digital", "sky": "lk_blue", "sage": "lk_two", "coral": "lk_blue", "cream": "lk_two", "bagel": "lk_bagel", "shoulders": "lk_shoulders", "fredoka": "lk_fredoka", "playfair": "lk_bagel", "oswald": "lk_shoulders"}
tint = {"apricot": "#fdc179", "sky": "#7db8f5", "sage": "#a9c77a", "coral": "#ff7f6a", "cream": "#e6dcc8", "bagel": "#fdc179", "shoulders": "#fdc179", "fredoka": "#fdc179", "playfair": "#fdc179", "oswald": "#fdc179"}
pick = lambda n: "lk5_" + n if n in have else old[n]
ROWS = [["apricot", "sky", "sage", "bagel", "shoulders", "fredoka"], ["coral", "apricot", "sky", "playfair", "bagel", "shoulders"], ["sage", "coral", "cream", "oswald", "fredoka", "playfair"]]
cl["_looks3"] = [[pick(n) for n in r] for r in ROWS]
cl["_looks"] = [[pick(n), tint[n]] for n in ROWS[0]] + cl["_looks"][6:]

# night: use the emulator pair only when the night shot really is a different (darker) screen
night = False
pd, pn = os.path.join(REC, "n5_day.png"), os.path.join(REC, "n5_night.png")
if all(os.path.exists(p) and os.path.getsize(p) > 5000 for p in (pd, pn)):
    a, b = Image.open(pd).convert("L").resize((150, 95)), Image.open(pn).convert("L").resize((150, 95))
    diff = ImageStat.Stat(ImageChops.difference(a, b)).mean[0]
    print("night diff", round(diff, 2), "day mean", round(ImageStat.Stat(a).mean[0], 1), "night mean", round(ImageStat.Stat(b).mean[0], 1))
    if diff > 2 and ImageStat.Stat(b).mean[0] > 3:
        night = still("n_day", "n5_day.png", None) and still("n_night", "n5_night.png", None)
print("night from emulator:", night)
json.dump(cl, open(os.path.join(A, "clips-final.json"), "w"), indent=0)

s = io.open(os.path.join(V2, "reel", "reel8.html"), encoding="utf-8").read()


def rep(a: str, b: str) -> None:
    global s
    assert a in s, a[:80]
    s = s.replace(a, b)


rep("fetch('a/clips3.json')", "fetch('a/clips-final.json')")
io.open(os.path.join(V2, "reel", "reel-final.html"), "w", encoding="utf-8", newline="\n").write(s)
print("reel-final.html")
