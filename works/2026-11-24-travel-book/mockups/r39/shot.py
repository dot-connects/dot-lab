"""Render r39: serves the travel-book folder over http, then CDP screenshots of each .shot .phone (2x) + the page (1x).
Run: python shot.py [id ...]"""
import os, base64, json, subprocess, sys, time, urllib.request, tempfile, socket, pathlib
import websocket
HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path.insert(0, str(HERE.parent / "r5"))
from renderlock import render_slot

def free() -> int:
    s = socket.socket(); s.bind(("127.0.0.1", 0)); p = s.getsockname()[1]; s.close(); return p

ONLY = sys.argv[1:]

def main() -> None:
    hp, cp = free(), free()
    srv = subprocess.Popen([sys.executable, "-m", "http.server", str(hp), "--bind", "127.0.0.1", "-d", str(ROOT)], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    ch = subprocess.Popen([r"C:\Program Files\Google\Chrome\Application\chrome.exe", "--headless=new", f"--remote-debugging-port={cp}", "--remote-allow-origins=*",
                           "--no-first-run", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={tempfile.mkdtemp()}", "about:blank"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        for _ in range(50):
            try: tabs = json.load(urllib.request.urlopen(f"http://127.0.0.1:{cp}/json")); break
            except Exception: time.sleep(0.2)
        ws = websocket.create_connection([t for t in tabs if t["type"] == "page"][0]["webSocketDebuggerUrl"], timeout=120)
        n = 0
        def cmd(m, **k):
            nonlocal n; n += 1; ws.send(json.dumps({"id": n, "method": m, "params": k}))
            while True:
                r = json.loads(ws.recv())
                if r.get("method") == "Runtime.consoleAPICalled" and r["params"]["type"] == "error": print("console:", r["params"]["args"][0].get("value"))
                if r.get("id") == n: return r.get("result", r)
        ev = lambda e: cmd("Runtime.evaluate", expression=e, returnByValue=True)["result"].get("value")
        cmd("Runtime.enable")
        cmd("Emulation.setDeviceMetricsOverride", width=520, height=1000, deviceScaleFactor=2, mobile=False)
        cmd("Page.enable"); cmd("Page.navigate", url=f"http://127.0.0.1:{hp}/mockups/r39/index.html?{os.environ.get('R39Q', 'still=1')}")
        for _ in range(200):
            time.sleep(0.3)
            if ev("window.__ready===true"): break
        else: print("not ready")
        print("scrollWidth", ev("document.documentElement.scrollWidth"), "broken imgs", ev("[...document.images].filter(i=>!i.naturalWidth).map(i=>i.src)"))
        # text that is cut off inside a phone (nowrap wider than its box)
        print("overflow", ev("""[...document.querySelectorAll('.phone *')].filter(e=>e.children.length==0&&e.scrollWidth>e.clientWidth+1&&getComputedStyle(e).display!='inline'&&!e.closest('.fs,.chips')).map(e=>e.closest('.shot').id+':'+e.textContent.slice(0,14))"""))
        def snap(sel_js: str, out: str, scale: float) -> None:
            r = ev(f"(()=>{{const r=({sel_js}).getBoundingClientRect();return [r.x+scrollX,r.y+scrollY,r.width,r.height]}})()")
            d = cmd("Page.captureScreenshot", format="png", captureBeyondViewport=True, clip=dict(x=r[0], y=r[1], width=r[2], height=r[3], scale=scale))
            (HERE / out).write_bytes(base64.b64decode(d["data"]))
        if not ONLY: snap("document.body", "index.png", 0.5)
        for sid in ev("[...document.querySelectorAll('.shot')].map(e=>e.id)"):
            if ONLY and sid not in ONLY: continue
            snap(f"document.querySelector('#{sid} .phone')", f"{sid}{os.environ.get('R39SUF', '')}.png", 1)
    finally:
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(ch.pid)], capture_output=True)
        srv.kill()

with render_slot():
    main()
