"""CDP screenshot/eval: python shot.py <url> <out.png|-> <width> <height> [--full] [--js EXPR] [--clip x,y,w,h]"""
import base64, json, subprocess, sys, time, urllib.request, tempfile, argparse
import websocket
ap = argparse.ArgumentParser(); ap.add_argument("url"); ap.add_argument("out"); ap.add_argument("w", type=int); ap.add_argument("h", type=int)
ap.add_argument("--full", action="store_true"); ap.add_argument("--js"); ap.add_argument("--clip"); ap.add_argument("--scale", type=float, default=1)
a = ap.parse_args()
import socket
_s = socket.socket(); _s.bind(('127.0.0.1', 0)); port = _s.getsockname()[1]; _s.close()
p = subprocess.Popen([r"C:\Program Files\Google\Chrome\Application\chrome.exe", "--headless=new", f"--remote-debugging-port={port}",
                      "--remote-allow-origins=*", "--no-first-run", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={tempfile.mkdtemp()}", "about:blank"],
                     stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
try:
    for _ in range(50):
        try:
            tabs = json.load(urllib.request.urlopen(f"http://127.0.0.1:{port}/json")); break
        except Exception: time.sleep(0.2)
    ws = websocket.create_connection([t for t in tabs if t["type"] == "page"][0]["webSocketDebuggerUrl"], timeout=120)
    n = 0
    def cmd(m, **k):
        global n; n += 1; ws.send(json.dumps({"id": n, "method": m, "params": k}))
        while True:
            r = json.loads(ws.recv())
            if r.get("id") == n: return r.get("result", r)
    cmd("Emulation.setDeviceMetricsOverride", width=a.w, height=a.h, deviceScaleFactor=a.scale, mobile=a.w < 600)
    cmd("Page.enable"); cmd("Page.navigate", url=a.url)
    for _ in range(100):
        time.sleep(0.3)
        r = cmd("Runtime.evaluate", expression="document.readyState==='complete' && document.fonts.status==='loaded' && [...document.images].every(i=>i.complete)", returnByValue=True)
        if r["result"].get("value"): break
    time.sleep(0.8)
    if a.js:
        r = cmd("Runtime.evaluate", expression=a.js, returnByValue=True, awaitPromise=True)
        sys.stdout.buffer.write((json.dumps(r["result"].get("value", r), ensure_ascii=False, indent=1) + "\n").encode("utf-8"))
    if a.out != "-":
        kw = {}
        if a.clip:
            x, y, w, h = map(float, a.clip.split(",")); kw["clip"] = dict(x=x, y=y, width=w, height=h, scale=1)
        d = cmd("Page.captureScreenshot", format="png", captureBeyondViewport=a.full or bool(a.clip), **kw)
        open(a.out, "wb").write(base64.b64decode(d["data"]))
finally:
    subprocess.run(['taskkill', '/F', '/T', '/PID', str(p.pid)], capture_output=True)
