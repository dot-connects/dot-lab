"""PNG of every section of index.html (strips whole) + two phone-width checks. Run after shot.py."""
import base64, json, pathlib, socket, subprocess, sys, tempfile, time, urllib.request
import websocket
HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "r5"))
from renderlock import render_slot

def main():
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
        ev = lambda e: cmd("Runtime.evaluate", expression=e, returnByValue=True, awaitPromise=True)["result"].get("value")
        cmd("Page.enable")
        def load(w, h):
            cmd("Emulation.setDeviceMetricsOverride", width=w, height=h, deviceScaleFactor=1, mobile=False)
            cmd("Page.navigate", url=(HERE / "index.html").as_uri()); time.sleep(1)
            ev("(async()=>{for(const i of document.images){i.loading='eager'}await Promise.all([...document.images].map(i=>i.decode().catch(()=>{})));return 1})()")
        load(390, 800)
        print("phone: scrollWidth", ev("document.documentElement.scrollWidth"), "broken", ev("[...document.images].filter(i=>!i.naturalWidth).map(i=>i.src.split('/').pop())"))
        d = cmd("Page.captureScreenshot", format="png", clip=dict(x=0, y=0, width=390, height=2400, scale=2), captureBeyondViewport=True)
        (HERE / "phone-top.png").write_bytes(base64.b64decode(d["data"]))
        for w, pick in ((1000, lambda i: i == "step"), (1280, lambda i: i == "fonts"), (1700, lambda i: i == "pen" or i.startswith("cat-")), (1930, lambda i: i.startswith("pre-"))):
            load(w, 1200)
            ev("document.querySelectorAll('.band').forEach(b=>b.style.maxWidth='none');document.querySelectorAll('.grid').forEach(g=>g.style.gridTemplateColumns='repeat(6,1fr)')")
            for sid in ev("[...document.querySelectorAll('.band[id]')].map(e=>e.id)"):
                if not pick(sid): continue
                r = ev(f"(()=>{{const r=document.getElementById('{sid}').getBoundingClientRect();return [r.x+scrollX,r.y+scrollY,r.width,r.height]}})()")
                d = cmd("Page.captureScreenshot", format="png", captureBeyondViewport=True, clip=dict(x=r[0], y=r[1], width=r[2], height=r[3], scale=1))
                (HERE / f"{sid}.png").write_bytes(base64.b64decode(d["data"])); print("png", sid, int(r[2]), int(r[3]))
    finally:
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(ch.pid)], capture_output=True)

with render_slot():
    main()
