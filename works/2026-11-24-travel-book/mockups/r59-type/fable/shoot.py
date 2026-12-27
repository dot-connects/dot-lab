"""usage: python shoot.py [covers] [home] [nsr]  (none = all). One headless Chrome at a time, each with a 240 s limit."""
import pathlib, subprocess, sys
from PIL import Image
O = pathlib.Path(__file__).resolve().parent
JOBS = {"covers": ("covers.html", "covers.png", 1.5, "1500,1500", 2250, 1900), "home": ("home.html", "home.png", 3, "520,1142", 1236, 2676),
        "nsr": ("home.html#nsr", "home-nsr.png", 3, "520,1142", 1236, 2676)}
for k in sys.argv[1:] or JOBS:
    page, out, scale, win, w, h = JOBS[k]
    raw = O / "_raw.png"
    try:
        subprocess.run([r"C:\Program Files\Google\Chrome\Application\chrome.exe", "--headless=new", "--disable-gpu", "--hide-scrollbars", f"--force-device-scale-factor={scale}",
                        f"--window-size={win}", f"--screenshot={raw}", (O / "x").as_uri()[:-1] + page], timeout=240, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    except subprocess.TimeoutExpired:
        print(k, "timeout (the screenshot may still be there)")
    if raw.exists():
        im = Image.open(raw); im.crop((0, 0, min(im.width, w), min(im.height, h))).save(O / out); raw.unlink(); print(k, "ok")
