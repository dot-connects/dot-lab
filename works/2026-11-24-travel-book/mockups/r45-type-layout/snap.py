"""Full-page PNG of a local html: python snap.py page.html out.png width [scale]"""
import base64, json, pathlib, socket, subprocess, sys, tempfile, time, urllib.request
import websocket
HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "r5"))
from renderlock import render_slot
def snap(page, out, w, scale=1):
    s = socket.socket(); s.bind(("127.0.0.1", 0)); port = s.getsockname()[1]; s.close()
    ch = subprocess.Popen([r"C:\Program Files\Google\Chrome\Application\chrome.exe", "--headless=new", f"--remote-debugging-port={port}", "--remote-allow-origins=*", "--allow-file-access-from-files",
                           "--no-first-run", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={tempfile.mkdtemp()}", "about:blank"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        for _ in range(60):
            try: tabs = json.load(urllib.request.urlopen(f"http://127.0.0.1:{port}/json")); break
            except Exception: time.sleep(0.25)
        ws = websocket.create_connection([t for t in tabs if t["type"] == "page"][0]["webSocketDebuggerUrl"], timeout=120)
        n = [0]
        def cmd(m, **k):
            n[0] += 1; ws.send(json.dumps({"id": n[0], "method": m, "params": k}))
            while True:
                r = json.loads(ws.recv())
                if r.get("id") == n[0]: return r.get("result", r)
        cmd("Page.enable"); cmd("Emulation.setDeviceMetricsOverride", width=w, height=900, deviceScaleFactor=1, mobile=False)
        cmd("Page.navigate", url=pathlib.Path(page).resolve().as_uri()); time.sleep(1.2)
        ev = lambda e: cmd("Runtime.evaluate", expression=e, returnByValue=True, awaitPromise=True)["result"].get("value")
        ev("document.fonts.ready.then(()=>1)"); time.sleep(0.5)
        h = ev("document.documentElement.scrollHeight")
        d = cmd("Page.captureScreenshot", format="png", captureBeyondViewport=True, clip=dict(x=0, y=0, width=w, height=h, scale=scale))
        pathlib.Path(out).write_bytes(base64.b64decode(d["data"])); print("png", out, w, h)
    finally:
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(ch.pid)], capture_output=True)
if __name__ == "__main__":
    with render_slot(): snap(sys.argv[1], sys.argv[2], int(sys.argv[3]), float(sys.argv[4]) if len(sys.argv) > 4 else 1)
