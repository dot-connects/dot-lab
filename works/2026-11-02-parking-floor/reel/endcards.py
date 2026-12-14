"""Three end card options side by side -> out/endcards-v2.png (a = in the preview, b, c). Stills of reel-v2.html?end=<k> at 19.8 s."""
import functools
import http.server
import io
import threading
from pathlib import Path

from PIL import Image
from playwright.sync_api import sync_playwright

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent


class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a: object) -> None:
        pass


srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(Quiet, directory=str(ROOT)))
threading.Thread(target=srv.serve_forever, daemon=True).start()
sheet = Image.new("RGB", (3 * 540 + 40, 960), "#161616")
with sync_playwright() as p:
    b = p.chromium.launch(channel="chrome", headless=True, args=["--enable-unsafe-swiftshader", "--ignore-gpu-blocklist"])
    pg = b.new_context(viewport={"width": 1080, "height": 1920}, device_scale_factor=0.5).new_page()
    for i, k in enumerate("abc"):
        pg.goto(f"http://127.0.0.1:{srv.server_address[1]}/reel/reel-v2.html?end={k}")
        pg.wait_for_function("window.READY===1", timeout=120000)
        pg.evaluate("window.seek(19.8)")
        sheet.paste(Image.open(io.BytesIO(pg.screenshot())), (i * 560, 0))
    b.close()
srv.shutdown()
sheet.save(ROOT / "out" / "endcards-v2.png")
print("wrote out/endcards-v2.png", sheet.size)
