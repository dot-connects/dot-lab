"""Render the lab #8 reel preview: reel.html -> frames -> out/preview-silent.mp4 (540x960, 30 fps, 20 s).

Run (heavy job: BelowNormal, 2 logical threads), from anywhere:
  cmd /c start /belownormal /affinity 0x30 /wait /b C:\\DC\\DD\\content-system\\.venv\\Scripts\\python.exe render.py [--v2|--final] [first last [step]]
--final: reel-final.html at full size (1080x1920, 21 s) -> _frames3/ -> out/reel-silent.mp4; mix_final.py adds the sound.
Steps: phone-screen layers (screens.html) -> car look cards cut from reel/app/look-N.png -> one screenshot per 1/30 s
(reel.html is a pure function of t, so there is no clock to fake) -> ffmpeg -threads 2.
The first page load sometimes times out (2 of 6 runs on 12-14, cause not found): the script then stops with a Playwright
error and writes nothing - run it again.
Needs reel/app/ (Gradle: ReelShots, -Pshot.group=reel) and reel/garage/ (see SOURCES.md).
"""
import functools
import http.server
import subprocess
import sys
import threading
from pathlib import Path

from PIL import Image
from playwright.sync_api import sync_playwright

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
FRAMES = HERE / "_frames"
FPS, SECONDS = 30, 20
LOOK_BOX = (32, 312, 620, 828)   # the car card on the 652x1412 차 꾸미기 render


def main() -> None:
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    v2 = "--v2" in sys.argv   # reel-v2.html -> _frames2/ -> out/preview-v2-silent.mp4
    final = "--final" in sys.argv
    page, frames, video = ("reel-v2.html", HERE / "_frames2", "preview-v2-silent.mp4") if v2 else ("reel.html", FRAMES, "preview-silent.mp4")
    if final:
        page, frames, video = "reel-final.html", HERE / "_frames3", "reel-silent.mp4"
    seconds = 21 if final else SECONDS
    first, last = (int(args[0]), int(args[1])) if len(args) > 1 else (0, FPS * seconds - 1)
    step = int(args[2]) if len(args) > 2 else 1   # e.g. "0 599 15" = a quick look every 0.5 s
    frames.mkdir(exist_ok=True)
    for d in ("layers", "looks", "_frames"):
        (HERE / d).mkdir(exist_ok=True)
    for p in sorted((HERE / "app").glob("look-*.png")):
        Image.open(p).crop(LOOK_BOX).save(HERE / "looks" / p.name)

    class Quiet(http.server.SimpleHTTPRequestHandler):
        def log_message(self, *a: object) -> None:
            pass

    srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(Quiet, directory=str(ROOT)))
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    base = f"http://127.0.0.1:{srv.server_address[1]}/reel"
    with sync_playwright() as p:
        b = p.chromium.launch(channel="chrome", headless=True, args=["--enable-unsafe-swiftshader", "--ignore-gpu-blocklist"])
        pg = b.new_page(viewport={"width": 652, "height": 1412})
        pg.on("console", lambda m: print("console:", m.text) if m.type == "error" else None)
        pg.on("pageerror", lambda e: print("pageerror:", e))
        for s in ("lock", "card", "wall", "home"):
            pg.goto(f"{base}/screens.html?s={s}")
            pg.wait_for_function("window.READY===1", timeout=30000)
            pg.screenshot(path=str(HERE / "layers" / f"{s}.png"), omit_background=True)
        pg.close()
        pg = b.new_context(viewport={"width": 1080, "height": 1920}, device_scale_factor=1 if final else 0.5).new_page()
        pg.on("console", lambda m: print("console:", m.text) if m.type == "error" else None)
        pg.on("pageerror", lambda e: print("pageerror:", e))
        pg.goto(f"{base}/{page}")
        pg.wait_for_function("window.READY===1", timeout=120000)
        for n in range(first, last + 1, step):
            pg.evaluate("t => window.seek(t)", n / FPS)
            pg.screenshot(path=str(frames / f"f-{n:04d}.jpg"), type="jpeg", quality=96 if final else 93)
            if n % 60 == 0:
                print("frame", n, flush=True)
        b.close()
    srv.shutdown()
    if (first, last, step) == (0, FPS * seconds - 1, 1):
        (ROOT / "out").mkdir(exist_ok=True)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-threads", "2", "-framerate", str(FPS), "-i", str(frames / "f-%04d.jpg"),
                        "-c:v", "libx264", "-crf", "17" if final else "19", "-preset", "medium", "-pix_fmt", "yuv420p", "-movflags", "+faststart",
                        str(ROOT / "out" / video)], check=True)
        print("wrote out/" + video)


if __name__ == "__main__":
    main()
