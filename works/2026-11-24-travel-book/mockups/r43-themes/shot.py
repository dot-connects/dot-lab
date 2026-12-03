"""r43: renders book pages with the REAL runtime (app/assets/book) to JPEG.
"before" = the app's themes untouched. "after" = the same runtime, with next/<theme>.css appended to theme.css and
next/<theme>.html appended to layouts.html (the proposal, nothing in app/ is changed).
Run: python shot.py [theme ...]   (reads specs.json written by build.py; writes img/<theme>-<before|after>-<n>.jpg)"""
import base64, functools, http.server, json, pathlib, socket, socketserver, subprocess, sys, tempfile, threading, time, urllib.request
import websocket

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parents[1]
ASSETS, FONTS, NEXT = ROOT / "app" / "assets", ROOT / "worker" / "public", HERE / "next"
sys.path.insert(0, str(HERE.parent / "r5"))
from renderlock import render_slot


class Handler(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a, **k): pass

    def do_HEAD(self):
        f = FONTS / self.path.split('?')[0].lstrip('/')
        self.send_response(200 if f.is_file() else 404); self.end_headers()

    def do_GET(self):
        path = self.path.split("?")[0]
        after = path.startswith("/after/")
        if after: path = path[6:]
        if path.startswith("/fonts/"): f = FONTS / path.lstrip("/")
        else: f = ASSETS / path.lstrip("/")
        if not f.is_file(): self.send_error(404); return
        data = f.read_bytes()
        if after and f.parent.parent.name == "themes" and f.name in ("theme.css", "layouts.html"):
            extra = NEXT / f"{f.parent.name}.{'css' if f.name.endswith('css') else 'html'}"
            common = NEXT / f"_common.{'css' if f.name.endswith('css') else 'html'}"
            for e in (common, extra):
                if e.is_file(): data += b"\n" + e.read_bytes().replace(b"__T__", f.parent.name.encode())
        ctype = {"css": "text/css", "html": "text/html", "js": "text/javascript", "jpg": "image/jpeg", "woff2": "font/woff2", "ttf": "font/ttf"}.get(f.suffix[1:], "application/octet-stream")
        self.send_response(200); self.send_header("content-type", ctype + ("; charset=utf-8" if ctype.startswith("text") else ""))
        self.send_header("content-length", str(len(data))); self.send_header("cache-control", "no-store"); self.end_headers(); self.wfile.write(data)


def book_json(spec):
    ids = {i for p in spec["pages"] for i in p.get("ids", [])}
    return {"id": "t", "theme": spec["theme"], "format": "phone", "toneMatch": False,
            "pages": [{"layout": p["layout"], "ids": p.get("ids", []), "crop": p.get("crop") or ["50% 50%"] * len(p.get("ids", [])), "text": p.get("text", {})} for p in spec["pages"]],
            "style": {"font": None, "size": 1.0, "cover": None},
            "media": {i: {"src": f"/samples/{i}.jpg"} for i in ids}}


def main(only):
    specs = json.loads((HERE / "specs.json").read_text(encoding="utf-8"))
    srv = socketserver.ThreadingTCPServer(("127.0.0.1", 0), Handler); sport = srv.server_address[1]
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    s = socket.socket(); s.bind(("127.0.0.1", 0)); port = s.getsockname()[1]; s.close()
    chrome = subprocess.Popen([r"C:\Program Files\Google\Chrome\Application\chrome.exe", "--headless=new", f"--remote-debugging-port={port}", "--remote-allow-origins=*",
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
                if r.get("method") == "Runtime.consoleAPICalled" and r["params"]["type"] == "error": print("console:", r["params"]["args"][0].get("value"))
                if r.get("id") == n[0]: return r.get("result", r)
        cmd("Page.enable"); cmd("Runtime.enable")
        cmd("Emulation.setDeviceMetricsOverride", width=450, height=600, deviceScaleFactor=2, mobile=False)
        for spec in specs:
            if only and spec["theme"] not in only and spec["name"] not in only: continue
            book = book_json(spec)
            cmd("Page.navigate", url=f"http://127.0.0.1:{sport}{'/after' if spec['variant'] == 'after' else ''}/book/index.html"); time.sleep(0.8)
            for t in range(len(book["pages"])):
                r = cmd("Runtime.evaluate", expression=f"window.renderBook({json.dumps(book)}, {{exportMode:true,page:{t}}}).then(()=>document.fonts.ready).then(async()=>{{const vis=()=>[...document.querySelectorAll('.sheet')].filter(x=>x.style.display!=='none').flatMap(x=>[...x.querySelectorAll('img')]);for(let k=0;k<60&&!vis().every(i=>i.complete&&i.naturalWidth>0);k++)await new Promise(r=>setTimeout(r,100));if(!vis().every(i=>i.naturalWidth>0))console.error('image not loaded')}}).then(()=>new Promise(r=>setTimeout(r,350))).then(()=>'ok')", awaitPromise=True, returnByValue=True)
                if r.get("result", {}).get("value") != "ok": print("render:", spec["name"], t, json.dumps(r)[:300])
                # words that spill out of their box or off the page
                bad = cmd("Runtime.evaluate", returnByValue=True, expression="""(()=>{const pg=document.querySelector('.pg[data-page]:not([style*="display: none"])');const s=[...document.querySelectorAll('.sheet')].find(x=>x.style.display!=='none');const p=s&&s.querySelector('.pg');if(!p)return 'no page';const pr=p.getBoundingClientRect();return [...p.querySelectorAll('[data-text]')].filter(e=>e.textContent&&(()=>{const r=e.getBoundingClientRect();return r.right>pr.right+1||r.bottom>pr.bottom+1||r.left<pr.left-1||e.scrollHeight>e.clientHeight+3||e.scrollWidth>e.clientWidth+3})()).map(e=>e.dataset.text+':'+e.textContent.slice(0,12))})()""")["result"].get("value")
                if bad: print("overflow", spec["name"], t, bad)
                d = cmd("Page.captureScreenshot", format="jpeg", quality=86)
                (HERE / "img" / f"{spec['name']}-{t}.jpg").write_bytes(base64.b64decode(d["data"]))
            print("ok", spec["name"])
    finally:
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(chrome.pid)], capture_output=True); srv.shutdown()


with render_slot():
    main(sys.argv[1:])
