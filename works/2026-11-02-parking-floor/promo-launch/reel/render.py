"""어디댔어 launch reel C (월화수목금). render.py quick = a sheet of stills; render.py = frames -> silent mp4 -> sound -> reel.mp4
Heavy: start with BelowNormal and two threads (docs/procedures/heavy-jobs.md)."""
import functools, http.server, shutil, subprocess, sys, threading
from pathlib import Path
import numpy as np
from PIL import Image
from playwright.sync_api import sync_playwright
HERE = Path(__file__).resolve().parent; WORKS = HERE.parents[2]; OLD = HERE.parents[1] / "reel"; TB = WORKS / "2026-11-24-travel-book/promo/music"
FPS, SEC, SR = 30, 18, 48000
BUB = [.02, 1.35, 3.3, 4.15, 5.75, 6.35, 6.95, 8.15, 8.75]
SFX = [(t, OLD / "sfx/mixkit-2580.mp3", .55) for t in BUB] + [(t - .08, TB / "paper.wav", .8) for t in (3, 5.5, 8, 9.9)] + [
    (12.0, OLD / "sfx/mixkit-2354.mp3", .8), (12.9, OLD / "sfx/mixkit-2358.mp3", .45), (15.3, OLD / "sfx/mixkit-2867.mp3", .35)]
MUSIC = OLD / "music/mixkit-497.mp3"

def frames(ns, scale, out):
    class Q(http.server.SimpleHTTPRequestHandler):
        def log_message(self, *a): pass
    srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(Q, directory=str(WORKS)))
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    shutil.rmtree(out, ignore_errors=True); out.mkdir()
    with sync_playwright() as p:
        b = p.chromium.launch(channel="chrome", headless=True)
        pg = b.new_context(viewport={"width": 1080, "height": 1920}, device_scale_factor=scale).new_page()
        pg.on("pageerror", lambda e: print("pageerror:", e))
        pg.goto(f"http://127.0.0.1:{srv.server_address[1]}/{HERE.relative_to(WORKS).as_posix()}/reel.html", timeout=120000)
        pg.wait_for_function("window.READY===1", timeout=120000)
        for i, n in enumerate(ns):
            pg.evaluate("t => window.seek(t)", n / FPS)
            pg.screenshot(path=str(out / f"f-{i:04d}.jpg"), type="jpeg", quality=95, timeout=120000)
        b.close()
    srv.shutdown()

def load(f):
    return np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-i", str(f), "-t", str(SEC + 1), "-f", "f32le", "-ar", str(SR), "-ac", "1", "-"], capture_output=True, check=True).stdout, np.float32).copy()

def sound(wav):
    import wave
    n = SR * SEC; t = np.arange(n) / SR; r = lambda a, b: np.clip((t - a) / (b - a), 0, 1)
    m = load(MUSIC); m = np.pad(m, (0, max(0, n - len(m))))[:n]; m *= .07 / np.sqrt((m ** 2).mean())
    m *= r(0, .1) * (1 - r(9.85, 9.95) + r(11.0, 11.15)) * (1 - r(SEC - 1.4, SEC - .05))   # Friday: a second of silence
    for at, f, g in SFX:
        x = load(f); i = int(at * SR); m[i:i + len(x)] += g * x[:n - i]
    m = np.tanh(m)
    with wave.open(str(wav), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((m * 32767).astype(np.int16).tobytes())

def sheet(files, dst, cols):
    im = [Image.open(f) for f in files]; w, h = im[0].size
    o = Image.new("RGB", (cols * w, -(-len(im) // cols) * h))
    for i, x in enumerate(im): o.paste(x, (i % cols * w, i // cols * h))
    o.save(dst, quality=88)

if "quick" in sys.argv:
    ts = [0, .6, 1.8, 3.15, 4.8, 6.0, 7.4, 8.3, 9.3, 10.1, 10.6, 11.3, 11.7, 12.6, 14, 15.35, 15.8, 17]
    frames([round(x * FPS) for x in ts], .25, HERE / "_q"); sheet(sorted((HERE / "_q").glob("*.jpg")), HERE / "_quick.jpg", 9)
else:
    frames(range(FPS * SEC), 1, HERE / "_frames"); sound(HERE / "_mix.wav")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-threads", "2", "-framerate", str(FPS), "-i", str(HERE / "_frames/f-%04d.jpg"), "-i", str(HERE / "_mix.wav"),
                    "-af", "loudnorm=I=-15:TP=-1.5:LRA=11", "-c:v", "libx264", "-crf", "18", "-preset", "medium", "-pix_fmt", "yuv420p", "-ar", "48000", "-ac", "2",
                    "-c:a", "aac", "-b:a", "160k", "-shortest", "-movflags", "+faststart", str(WORKS / "2026-12-30-wherepark-launch/reel.mp4")], check=True)
    print("wrote", WORKS / "2026-12-30-wherepark-launch/reel.mp4")
