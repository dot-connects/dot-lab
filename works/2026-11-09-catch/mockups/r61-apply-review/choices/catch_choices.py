"""리얼뽑기 r61 choice pictures (Q1-Q7) -> catch/*.png (1233x2673, the screenshots' own size).

Method (as r60 catch_screens.py, but on the real r61 screenshots in ../after2-catch, taken with the bundled fonts): the real screen is the
background; a change is drawn by cloning real pixels (cl), covering old text with the flat felt colour (flat) and
retyping in the app's fonts (Jua = buttons and titles, Gowun Dodum = notes; the share card is drawn in the system font).
After a new set of base screenshots: run `cal` first and re-measure the coordinates that ghost.
Q7 is made with the store's own framer (store/shots/frame.py), no browser.

Run: python catch_choices.py [id ...]     ids: Q1-now ... Q7-after-b (Q4 a = new card, b = met again), cal (alignment check -> ./cal/*.png)
All coordinates are screenshot pixels (3 px = 1 dp).
"""
import base64, ctypes, json, pathlib, shutil, socket, socketserver, subprocess, sys, tempfile, threading, time, urllib.request, http.server

HERE = pathlib.Path(__file__).resolve().parent
WORK, ROOT, OUT = HERE.parents[2], HERE.parents[4], HERE / "catch"
W = "/works/2026-11-09-catch/"
A = W + "mockups/r61-apply-review/after2-catch/"
MADE, MAKING, PREV, FIRST = (A + f"flow/detail-{n}.png" for n in ("made", "making", "preview", "first-free"))
DONE, FUR, AGAIN, INTRO, BLK, YARD = A + "flow/home-done.png", A + "flow/card-fur.png", A + "flow/card-again.png", A + "flow/intro.png", A + "flow/camera-blocked.png", A + "store/catch.png"
FONTS = WORK / "app/app/src/main/res/font"
PAPER, INK, MUTED, SUN, CREAM = "#FFFAF0", "#3B2E22", "#7A6A58", "#F6C744", "#FBF3E2"


def d(v: float) -> str: return f"{v / 3:.3f}px"
def bg(src: str) -> str: return f'<img src="{src}" style="left:0;top:0;width:411px">'
def box(x: float, y: float, w: float, h: float) -> str: return f"left:{d(x)};top:{d(y)};width:{d(w)};height:{d(h)};"


def cl(src: str, x: float, y: float, w: float, h: float, dx: float | None = None, dy: float | None = None, st: str = "") -> str:
    """Real pixels of src (x, y, w, h), drawn at (dx, dy) or in place."""
    return f'<i class="c" style="{box(x if dx is None else dx, y if dy is None else dy, w, h)}background-image:url({src});background-position:-{x / 3:.3f}px -{y / 3:.3f}px;{st}"></i>'


def flat(x: float, y: float, w: float, h: float, c: str = PAPER, st: str = "") -> str: return f'<i style="{box(x, y, w, h)}background:{c};{st}"></i>'


def tx(t: str, cx: float, cy: float, size: float, c: str = INK, st: str = "", left: bool = False, fit: str = "", f: str = "") -> str:
    """One line of text centred on (cx, cy); left=True anchors its left edge at cx (st can re-anchor). fit="original text|its width in dp"
    sets the size. f: "" Gowun Dodum (body), "j" Jua (display), "sy" system font (the share card is a bitmap drawn in it)."""
    return f'<span class="{"tl" if left else "t"} {f}" {f"data-fit={json.dumps(fit, ensure_ascii=False)}" if fit else ""} style="left:{d(cx)};top:{d(cy)};font-size:{size}px;color:{c};{st}">{t}</span>'


def pill(t: str, st: str, c: str = CREAM) -> str: return f'<div class="felt ip" style="background:{c};{st}">{t}<svg><rect/></svg></div>'


# ---- detail screen: panel x 48-1185, tiles 96-601 / 631-1137 (picture box 464 px at y 1106), big button 96-1137 x 1684-1816 ----
NOTE = "털뭉치·피규어 초코가 왔어요! 홈에 띄울 쪽은 펫 설정에서 골라요|321.33"   # a real 12 sp note and its width: sizes every retyped note


def note(t: str, y: float = 1874.5) -> str: return flat(120, y - 30, 995, 60) + tx(t, 616.5, y, 12, MUTED, fit=NOTE)


def grow(src: str, cut: float, h: float) -> str:
    """Make the panel h px taller at row cut: the rest slides down, the gap gets the panel's own sides (h = n x 21, the stitch period)."""
    return (cl(src, 0, cut, 1233, 2673 - cut - h, 0, cut + h) + flat(96, cut, 1041, h)
            + cl(src, 30, cut - h, 66, h, 30, cut) + cl(src, 1137, cut - h, 66, h, 1137, cut))


COUNT = tx("털뭉치 7/16", 1005, 1696, 14, "#24331F", "font-weight:700;transform:translate(-100%,-50%)", f="sy")   # right end of the card's white strip

DLG = ('<i style="inset:0;background:rgba(0,0,0,.5)"></i><div class="dlg"><h2>사진 한 장을 보내요</h2>'
       '<p>진짜 강아지·고양이를 뽑으면 그 사진 한 장을 보내 한마디를 받아 와요. 카메라 영상은 폰 밖으로 나가지 않아요.</p>'
       f'<div class="bt">{pill("알겠어요", "position:relative", SUN)}</div></div>')

S: dict[str, str] = {
    "Q1-now": bg(MADE),
    # right tile = the not-picked look (the cream tile of detail-first-free) with this pet's own figure picture
    "Q1-after": bg(MADE) + cl(FIRST, 616, 1075, 540, 597) + cl(MADE, 652, 1106, 464, 464, st="border-radius:11px") + note("칸을 눌러 데려갈 모습을 골라요"),
    "Q2-now": bg(MAKING),
    # the big yellow button is the real one of detail-made, its words covered with its own felt
    "Q2-after": bg(MAKING) + grow(MAKING, 1930, 168) + cl(MADE, 80, 1672, 1075, 160, 80, 1930)
        + cl(MADE, 150, 1714, 206, 66, 410, 1972) + cl(MADE, 150, 1714, 206, 66, 616, 1972) + tx("그동안 더 뽑으러 가기", 616.5, 2004, 18, f="j"),
    "Q3-now": bg(DONE),
    # sheet 80 px taller; face, title and the yellow pill are the real ones moved up
    "Q3-after": bg(DONE) + flat(0, 2305, 1233, 368, PAPER, "border-radius:22px 22px 0 0") + cl(DONE, 60, 2440, 170, 178, 60, 2400) + cl(DONE, 255, 2462, 470, 70, 255, 2361)
        + tx("걷지 않고 옆 벽에 붙어 있어요", 267, 2461, 12.5, MUTED, left=True, fit="옆 벽 위쪽에 붙어 있어요|125") + pill("걷게 하기", "left:89px;top:838px")
        + cl(DONE, 880, 2470, 310, 125, 880, 2430),
    "Q4-now": bg(FUR),
    "Q4-after-a": bg(FUR) + COUNT,
    "Q4-after-b": bg(AGAIN) + COUNT,
    "Q5-now": bg(INTRO),
    "Q5-after": bg(YARD) + DLG,
    "Q6-now": bg(PREV),
    "Q6-after": bg(PREV) + grow(PREV, 1840, 42) + flat(340, 1888, 560, 56) + tx("그려 보는 건 그냥이에요 · 앞으로 5마리까지", 616.5, 1874.5, 12, MUTED, fit=NOTE)
        + tx("첫 한 마리는 펫으로 만드는 것도 그냥이에요", 616.5, 1925.5, 12, MUTED, fit=NOTE),
}
RED = "rgba(255,0,0,.6)"
CAL: dict[str, str] = {   # the original strings typed over themselves (any ghost = wrong size or place); drawn pills next to real ones
    "cal-made": bg(MADE) + tx("홈 화면에 데려가기", 615.5, 1746, 18, RED, f="j") + tx("털뭉치·피규어 초코가 왔어요! 홈에 띄울 쪽은 펫 설정에서 골라요", 616.5, 1874.5, 12, RED),
    "cal-done": bg(DONE) + tx("옆 벽 위쪽에 붙어 있어요", 267, 2562, 12.5, RED, left=True, fit="옆 벽 위쪽에 붙어 있어요|125") + tx("홈으로 가기", 1032, 2526, 15, RED, f="j") + pill("홈으로 가기", "left:297.7px;top:780px", SUN),
    "cal-fur": bg(FUR) + tx("리얼뽑기", 228, 1668.5, 15, RED, "font-weight:700", left=True, f="sy") + COUNT,
    "cal-blk": bg(BLK) + tx("카메라가 꺼져 있어요", 74, 1163, 24, RED, left=True, f="j") + tx("폰 설정의 '권한'에서 카메라를 허용하면 진짜 강아지·고양이를", 74, 1297, 14, RED, left=True)
        + pill("나중에", "left:231.7px;top:436px") + pill("설정 열기", "left:305.3px;top:436px", SUN),
}
CSS = """*{box-sizing:border-box;margin:0;padding:0}body{background:#fff;font-family:Gowun,Roboto,'Noto Sans KR',sans-serif;color:#3B2E22;word-break:keep-all}
.p{position:relative;width:411px;height:891px;overflow:hidden;margin-bottom:20px}.p>*,.abs>*{position:absolute}i,s{font-style:normal;text-decoration:none;display:block}
.c{background-repeat:no-repeat;background-size:411px auto}
.t,.tl{white-space:nowrap;line-height:1.2;transform:translate(-50%,-50%)}.tl{transform:translate(0,-50%)}.j,.ip,.dlg h2{font-family:Jua,Roboto,'Noto Sans KR',sans-serif}.sy{font-family:Roboto,'Noto Sans KR',sans-serif}
.felt{box-shadow:0 2px 0 #E2D9CD}.felt>svg{position:absolute;left:3.5px;top:3.5px;width:1px;height:1px;overflow:visible}.felt rect{rx:12.5px;fill:none;stroke:rgba(111,87,66,.544);stroke-width:1.33px;stroke-dasharray:3.3px 3px}
.ip{border-radius:99px;padding:0 14px;height:32px;display:flex;align-items:center;font-size:15px;white-space:nowrap}
.dlg{left:40px;width:331px;top:50%;transform:translateY(-50%);background:#FFFAF0;border-radius:28px;padding:24px;box-shadow:0 6px 18px rgba(0,0,0,.3)}
.dlg h2{font-size:24px;line-height:32px;font-weight:400}.dlg p{font-size:14px;line-height:20px;margin-top:16px}.bt{display:flex;justify-content:flex-end;margin-top:24px}"""
FIT = """(()=>{const o=[];document.querySelectorAll('.felt').forEach(e=>{const r=e.querySelector('rect');r.style.width=e.offsetWidth-7+'px';r.style.height=e.offsetHeight-7+'px'});document.querySelectorAll('[data-fit]').forEach(e=>{const [t,w]=e.dataset.fit.split('|'),s=document.createElement('span');
s.style.cssText='position:absolute;visibility:hidden;white-space:nowrap;font-size:100px;font-weight:'+getComputedStyle(e).fontWeight;s.textContent=t;document.body.appendChild(s);
const z=100*w/s.getBoundingClientRect().width;e.style.fontSize=z+'px';o.push(t+' -> '+z.toFixed(2)+'px');s.remove()});return JSON.stringify(o)})()"""
OVER = """JSON.stringify([...document.querySelectorAll('.p')].flatMap(p=>{const q=p.getBoundingClientRect();
return [...p.querySelectorAll('.t,.tl,.ip,.dlg')].filter(e=>{const r=e.getBoundingClientRect();return r.left<q.left+8||r.right>q.right-8||r.bottom>q.bottom}).map(e=>p.id+': '+e.textContent.slice(0,14))}))"""


def q7(ids: list[str]) -> None:
    """Store picture 2: now = the live one; after = the camera screen kept in store/shots/act-camera.png (a: today's caption, b: as it is)."""
    from PIL import Image
    sys.path.insert(0, str(WORK / "store/shots")); import frame as fr
    act = WORK / "store/shots/act-camera.png"
    if "Q7-now" in ids: shutil.copy(WORK / "mockups/r61-apply-review/after2-catch/shot2.png", OUT / "Q7-now.png")
    if "Q7-after-b" in ids: shutil.copy(act, OUT / "Q7-after-b.png")
    if "Q7-after-a" in ids:
        raw = pathlib.Path(tempfile.mkdtemp()) / "cam.png"
        Image.open(act).crop((210, 400, 870, 1866)).save(raw)   # the phone screen inside the framed picture
        fr.frame(raw, "집게를 맞추고", "쏙 뽑아요!", fr.PAPER, OUT / "Q7-after-a.png")


class Q(http.server.SimpleHTTPRequestHandler):
    def __init__(s, *a, **k): super().__init__(*a, directory=str(ROOT), **k)
    def log_message(s, *a): pass


def main() -> None:
    import websocket
    ids = sys.argv[1:] or list(S) + ["Q7-now", "Q7-after-a", "Q7-after-b"]
    pages = CAL if ids == ["cal"] else {k: S[k] for k in ids if k in S}
    out = HERE / "cal" if ids == ["cal"] else OUT
    out.mkdir(exist_ok=True)
    q7(ids)
    if not pages: return
    k32 = ctypes.windll.kernel32   # heavy-jobs.md rule 8: BelowNormal, two logical threads (Chrome inherits both)
    k32.SetPriorityClass(k32.GetCurrentProcess(), 0x4000); k32.SetProcessAffinityMask(k32.GetCurrentProcess(), 0x30)
    face = "".join(f"@font-face{{font-family:{n};src:url(data:font/ttf;base64,{base64.b64encode((FONTS / f).read_bytes()).decode()})}}" for n, f in (("Jua", "jua.ttf"), ("Gowun", "gowun_dodum.ttf")))
    (HERE / "catch.src.html").write_text('<!doctype html><meta charset=utf-8><link rel=stylesheet href="https://fonts.googleapis.com/css2?family=Roboto:wght@400;700&family=Noto+Sans+KR:wght@400;700&display=block"><style>'
                                         + face + CSS + "</style>" + "".join(f'<div class="p" id="{k}">{v}</div>' for k, v in pages.items()), encoding="utf-8")
    srv = socketserver.ThreadingTCPServer(("127.0.0.1", 0), Q); threading.Thread(target=srv.serve_forever, daemon=True).start()
    s = socket.socket(); s.bind(("127.0.0.1", 0)); port = s.getsockname()[1]; s.close()
    ch = subprocess.Popen([r"C:\Program Files\Google\Chrome\Application\chrome.exe", "--headless=new", f"--remote-debugging-port={port}", "--remote-allow-origins=*",
                           "--no-first-run", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={tempfile.mkdtemp()}", "about:blank"])
    try:
        for _ in range(80):
            try: tabs = json.load(urllib.request.urlopen(f"http://127.0.0.1:{port}/json")); break
            except Exception: time.sleep(.5)
        ws = websocket.create_connection([t for t in tabs if t["type"] == "page"][0]["webSocketDebuggerUrl"], timeout=120); c = [0]
        def cmd(m: str, **k):
            c[0] += 1; ws.send(json.dumps({"id": c[0], "method": m, "params": k}))
            while True:
                r = json.loads(ws.recv())
                if r.get("id") == c[0]: return r.get("result", r)
        ev = lambda e: cmd("Runtime.evaluate", expression=e, returnByValue=True, awaitPromise=True)["result"].get("value")
        cmd("Page.enable"); cmd("Emulation.setDeviceMetricsOverride", width=411, height=900, deviceScaleFactor=3, mobile=False)
        cmd("Page.navigate", url=f"http://127.0.0.1:{srv.server_address[1]}{W}mockups/r61-apply-review/choices/catch.src.html"); time.sleep(3)
        ev("document.fonts.ready.then(()=>1)"); time.sleep(1)
        print("fonts", ev("JSON.stringify(['Jua','Gowun','Roboto'].map(f=>f+':'+document.fonts.check('12px '+f,'가1')))"))
        print("broken", ev("JSON.stringify([...document.images].filter(i=>!i.naturalWidth).map(i=>i.src))"))
        print("fit", ev(FIT)); print("over", ev(OVER))
        for k in pages:
            r = json.loads(ev(f"(()=>{{const r=document.getElementById('{k}').getBoundingClientRect();return JSON.stringify([r.x+scrollX,r.y+scrollY,r.width,r.height])}})()"))
            dd = cmd("Page.captureScreenshot", format="png", captureBeyondViewport=True, clip=dict(x=r[0], y=r[1], width=r[2], height=r[3], scale=1))
            (out / f"{k}.png").write_bytes(base64.b64decode(dd["data"]))
            print("wrote", k)
    finally:
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(ch.pid)], capture_output=True); srv.shutdown()


if __name__ == "__main__": main()
