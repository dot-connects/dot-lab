"""Cover candidates for lab #8: covers.html?c=a|b|c -> out/covers/cover-{a,b,c}.png (1080x1920). Run from anywhere (light job)."""
import functools
import http.server
import threading
from pathlib import Path

from playwright.sync_api import sync_playwright

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
(ROOT / "out" / "covers").mkdir(parents=True, exist_ok=True)


class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a: object) -> None:
        pass


srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(Quiet, directory=str(ROOT)))
threading.Thread(target=srv.serve_forever, daemon=True).start()
with sync_playwright() as p:
    b = p.chromium.launch(channel="chrome", headless=True)
    pg = b.new_page(viewport={"width": 1080, "height": 1920})
    for c in "abc":
        pg.goto(f"http://127.0.0.1:{srv.server_address[1]}/reel/covers.html?c={c}")
        pg.wait_for_function("window.READY===1", timeout=30000)
        pg.wait_for_load_state("networkidle")
        pg.screenshot(path=str(ROOT / "out" / "covers" / f"cover-{c}.png"))
    b.close()
srv.shutdown()
