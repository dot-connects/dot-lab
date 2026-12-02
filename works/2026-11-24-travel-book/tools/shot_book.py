"""Render pages of the real book runtime (app/assets/book) with sample photos, for design review.
python shot_book.py <out_dir> <spec.json>   spec = {"theme": "a", "pages": [{"layout","ids","text","crop"}], "style": {...}, "spread": false, "name": "a-cover"}
One headless Chrome at a time. Each page of a spec becomes <out_dir>/<name>-<n>.png (single page), or the whole book as spreads
when spread is true (<name>-spread.png)."""
import base64, json, os, socket, subprocess, sys, tempfile, threading, time, urllib.request, functools
import http.server, socketserver
import websocket

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "assets")


FONTS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "worker", "public")


class Handler(http.server.SimpleHTTPRequestHandler):
    """assets/ at the root; /fonts/ comes from worker/public/fonts (the app downloads those into its storage)."""
    def translate_path(self, path):
        if path.startswith("/fonts/"):
            return os.path.join(FONTS, path.lstrip("/").replace("/", os.sep))
        return super().translate_path(path)

    def log_message(self, *a, **k):
        pass


def serve():
    h = functools.partial(Handler, directory=ASSETS)
    s = socketserver.TCPServer(("127.0.0.1", 0), h)
    threading.Thread(target=s.serve_forever, daemon=True).start()
    return s, s.server_address[1]


def book_json(spec):
    ids = {i for p in spec["pages"] for i in p["ids"]}
    return {"id": "t", "theme": spec["theme"], "format": spec.get("format", "phone"), "toneMatch": False,
            "pages": [{"layout": p["layout"], "ids": p["ids"], "crop": p.get("crop") or ["50% 50%"] * len(p["ids"]), "text": p.get("text", {})} for p in spec["pages"]],
            "style": spec.get("style") or {"font": None, "size": 1.0, "cover": None},
            "media": {i: {"src": f"/samples/{i}.jpg"} for i in ids}}


def main(out, specs):
    srv, sport = serve()
    s = socket.socket(); s.bind(("127.0.0.1", 0)); port = s.getsockname()[1]; s.close()
    chrome = subprocess.Popen([r"C:\Program Files\Google\Chrome\Application\chrome.exe", "--headless=new", f"--remote-debugging-port={port}",
                               "--remote-allow-origins=*", "--no-first-run", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={tempfile.mkdtemp()}", "about:blank"],
                              stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        for _ in range(60):
            try:
                tabs = json.load(urllib.request.urlopen(f"http://127.0.0.1:{port}/json")); break
            except Exception:
                time.sleep(0.25)
        ws = websocket.create_connection([t for t in tabs if t["type"] == "page"][0]["webSocketDebuggerUrl"], timeout=120)
        n = [0]

        def cmd(m, **k):
            n[0] += 1; ws.send(json.dumps({"id": n[0], "method": m, "params": k}))
            while True:
                r = json.loads(ws.recv())
                if r.get("id") == n[0]: return r.get("result", r)

        cmd("Page.enable")
        os.makedirs(out, exist_ok=True)
        for spec in specs:
            book = book_json(spec)
            spread = spec.get("spread", False)
            w, h = (1100, 760) if spread else (spec.get("w", 450), spec.get("h", 600))
            cmd("Emulation.setDeviceMetricsOverride", width=w, height=h, deviceScaleFactor=2, mobile=False)
            cmd("Page.navigate", url=f"http://127.0.0.1:{sport}/book/index.html"); time.sleep(1.0)
            targets = [None] if spread else range(len(book["pages"]))
            for t in targets:
                opts = {"spread": True} if spread else {"exportMode": True, "page": t}
                r = cmd("Runtime.evaluate", expression=f"window.renderBook({json.dumps(book)}, {json.dumps(opts)}).then(()=>document.fonts.ready).then(()=>new Promise(r=>setTimeout(r,500))).then(()=>'ok')",
                        awaitPromise=True, returnByValue=True)
                if spread and spec.get("scroll") is not None:
                    cmd("Runtime.evaluate", expression=f"document.getElementById('book').scrollLeft = {spec['scroll']} * document.getElementById('book').clientWidth")
                    time.sleep(0.4)
                if r.get("result", {}).get("value") != "ok": print("render:", json.dumps(r)[:300])
                if spec.get("probe"):
                    pr = cmd("Runtime.evaluate", expression=spec["probe"].replace("{t}", str(t)), returnByValue=True, awaitPromise=True)
                    print("probe:", json.dumps(pr.get("result", {}).get("value"), ensure_ascii=False))
                d = cmd("Page.captureScreenshot", format="png")
                name = f"{spec['name']}-{'spread' if spread else t}.png"
                open(os.path.join(out, name), "wb").write(base64.b64decode(d["data"])); print(name)
    finally:
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(chrome.pid)], capture_output=True)
        srv.shutdown()


if __name__ == "__main__":
    main(sys.argv[1], json.load(open(sys.argv[2], encoding="utf8")))
