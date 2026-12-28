"""어디댔어 r61 choices: now/after pictures P1-P5 -> P<n>-now.png, P<n>-after.png (978 px wide) + items.json.

The real 1.6.0 shots (app-v2/shots) are the base. Only the changed part is redrawn: pixels are moved with PIL,
new words are set in the fonts the shots use (Roboto + Noto Sans KR) by headless Chrome at the shots' own 2x,
then the whole picture is enlarged 1.5x so old and new parts stay equally sharp.
Run (heavy-job window permitting): python where_choices.py [id ...]"""
import base64, glob, json, pathlib, shutil, socket, subprocess, sys, tempfile, threading, time, urllib.request, zipfile, http.server, socketserver
import websocket
from PIL import Image, ImageDraw

HERE = pathlib.Path(__file__).resolve().parent
APP = HERE.parents[4] / "2026-11-02-parking-floor" / "app-v2"
BUILD = pathlib.Path(tempfile.gettempdir()) / "where-choices-build"
BG, SF, ACC = (233, 231, 227), (246, 245, 242), (255, 106, 19)
W = 652


def shot(name: str) -> Image.Image:
    return Image.open(APP / "shots" / name).convert("RGB")


def stack(h: int, parts: list[tuple[Image.Image, int, int, int]]) -> Image.Image:
    """Rows y0..y1 of each source pasted at dst_y (full width)."""
    im = Image.new("RGB", (W, h), BG)
    for src, y0, y1, dy in parts:
        im.paste(src.crop((0, y0, W, y1)), (0, dy))
    return im


def base_p1(after: bool) -> Image.Image:
    """차 상세 in the 내림 state: the who/when line is redrawn; LEFT shows only [새 자리 말하기] (CarScreens.kt:71)."""
    im = shot("app/detail-mock.png"); d = ImageDraw.Draw(im)
    d.rectangle((60, 490, 392, 604), fill=SF)
    if after:
        d.rectangle((180, 1300, 470, 1356), fill=BG)             # the ghost button keeps its outline, gets a new label
    else:
        btn = im.crop((0, 1140, W, 1262)); d.rectangle((0, 1140, W - 1, 1395), fill=BG); im.paste(btn, (0, 1268))
    return im


def base_p2(after: bool) -> Image.Image:
    """The 4x2 widget shot on the same plain wallpaper store/make_store.py uses."""
    h = 1412; im = Image.new("RGB", (W, h)); d = ImageDraw.Draw(im); top, bot = (150, 168, 176), (58, 66, 74)
    for y in range(h):
        d.line((0, y, W, y), fill=tuple(round(a + (b - a) * y / h) for a, b in zip(top, bot)))
    wg = Image.open(APP / "shots" / "widget" / ("p-a-4x2-light-100-2car.png" if after else "p-a-4x2-light-100.png")).convert("RGBA")
    wg = wg.crop((25, 25, wg.width - 25, wg.height - 25))        # drop the preview wallpaper around the widget
    cut = Image.new("L", wg.size, 0); ImageDraw.Draw(cut).rounded_rectangle((0, 0, wg.width - 1, wg.height - 1), 44, fill=255); wg.putalpha(cut)
    ww = W - 80; wg = wg.resize((ww, round(wg.height * ww / wg.width)), Image.LANCZOS); im.paste(wg, (40, P2_TOP), wg)
    return im


P2_TOP = 300


def base_p3(after: bool) -> Image.Image:
    """첫 실행 연습: after = one orange button (the real pill, label cleared) over a two-line caption."""
    im = shot("app/ob3-practice-mock.png")
    if after:
        btn = im.crop((0, 1076, W, 1192)); ImageDraw.Draw(btn).rectangle((200, 30, 452, 86), fill=ACC)
        ImageDraw.Draw(im).rectangle((0, 1070, W - 1, 1411), fill=BG); im.paste(btn, (0, 1163))   # pill rows 1169..1272
    return im


def home_plain() -> Image.Image:
    """home-mock with the "2시간 4분째" tag cleared (the card is a gradient there, so the clean columns beside it are stretched over it)."""
    im = shot("app/home-mock.png")
    im.paste(im.crop((420, 194, 424, 250)).resize((172, 56)), (424, 194))
    return im


def base_p4(after: bool) -> Image.Image:
    """Home a few minutes after the first real save; after = the real band (home-asks-mock) back on top, cards pushed down."""
    h = home_plain()
    if not after: return h
    a = shot("app/home-asks-mock.png")
    return stack(1472, [(h, 0, 162, 0), (a, 162, 432, 162), (h, 162, 918, 432), (h, 1188, 1472, 1188)])


P5_H = 168   # the two-line ask: 36 dp question + 48 dp answers (BtAsk's big-font layout, question row tightened)


def base_p5(after: bool) -> Image.Image:
    """Home without the top band: 흰 차 card from home-asks-mock (it has the Bluetooth ask), 회색 차 card from home-mock."""
    a, h = shot("app/home-asks-mock.png"), shot("app/home-mock.png")
    if not after:
        return stack(1472, [(a, 0, 162, 0), (a, 432, 1039, 162), (h, 657, 1076, 769), (a, 1188, 1472, 1188)])
    low = 527 + P5_H                                              # where the rest of the card (chips) continues
    im = stack(1472, [(a, 0, 162, 0), (a, 432, 797, 162), (a, 893, 1039, low), (h, 657, 657 + 1188 - (low + 146), low + 146), (a, 1188, 1472, 1188)])
    im.paste(a.crop((0, 790, W, 791)).resize((W, P5_H)), (0, 527))   # plain card rows behind the new ask
    return im


BT = '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#65635F" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M7.5 8l9 8-4.5 3.8V4.2L16.5 8l-9 8"/></svg>'
WHO = '<div class="who" style="left:32px;top:248.5px;width:158px"><b>아빠</b> <i>오늘 14:32 · 16:20<br>내림 · 위치 미입력</i></div>'
SB = '<div class="sb" style="left:22px;top:9px">14:36</div><div class="sb" style="right:22px;top:9px">82%</div>'
def tag(top: float) -> str: return f'<div class="tag" style="right:32px;top:{top}px">4분째</div>'
def cap(t: str) -> str: return f'<div class="cap" style="left:0;top:{(P2_TOP + 349) / 2 + 26}px;width:326px">{t}</div>'

# id -> (base picture, what is drawn over it; 1 CSS px = 1 dp = 2 shot px)
S = {
    "P1-now": (lambda: base_p1(False), WHO),
    "P1-after": (lambda: base_p1(True), WHO + '<div class="lbl" style="left:0;top:654.2px;width:326px">B2 C 37 그대로 있어요</div>'),
    "P2-now": (lambda: base_p2(False), SB + cap("우리 집 차는 두 대인데<br>내 차가 없는 가족 폰에는 한 대만 보여요")),
    "P2-after": (lambda: base_p2(True), SB + cap("내 차가 없는 가족 폰에도<br>두 대가 다 보여요")),
    "P3-now": (lambda: base_p3(False), ""),
    "P3-after": (lambda: base_p3(True), '<div class="lbl" style="left:0;top:600.2px;width:326px;color:#1A0F06">시작하기</div>'
                 '<div class="cp" style="left:0;top:648.5px;width:326px">연습이라 저장하지 않아요<br>말소리는 폰 밖으로 나가지 않아요</div>'),
    "P4-now": (lambda: base_p4(False), tag(100)),
    "P4-after": (lambda: base_p4(True), tag(235)),
    "P5-now": (lambda: base_p5(False), ""),
    "P5-after": (lambda: base_p5(True), f'<div class="ask" style="left:32px;top:263.5px;width:262px;height:{P5_H / 2}px"><div class="q">{BT}<span id="q5">차에서 내리면 어디 댔는지 물어볼까요?</span></div>'
                 '<div class="an"><b>블루투스 연결</b><i>괜찮아요</i></div></div>'),
}
CSS = """@font-face{font-family:Rb;src:url(Roboto-Regular.ttf);font-weight:400}@font-face{font-family:Rb;src:url(Roboto-Medium.ttf);font-weight:500 600}
@font-face{font-family:Rb;src:url(Roboto-Bold.ttf);font-weight:700}@font-face{font-family:NK;src:url(NotoSansKR-VF.ttf);font-weight:100 900}
*{box-sizing:border-box;margin:0}body{background:#fff}i{font-style:normal}
.p{position:relative;width:326px;overflow:hidden;margin:0 0 24px;background-size:326px auto;background-repeat:no-repeat;font-family:Rb,NK,sans-serif;color:#161616;-webkit-font-smoothing:antialiased}
.p>*{position:absolute}
.who{font-size:14.5px;line-height:23.2px;white-space:nowrap}.who b{font-weight:700}.who i{color:#65635F}
.lbl{font-size:15.5px;line-height:20.15px;font-weight:600;text-align:center}
.cp{font-size:13px;line-height:20.8px;color:#65635F;text-align:center}
.tag{height:22px;border-radius:11px;background:#327D47;color:#fff;font-size:12px;font-weight:600;line-height:22px;padding:0 8px;white-space:nowrap}
.ask{background:#E9E7E3;border-radius:10px;padding-left:10px;display:flex;flex-direction:column;font-size:13.5px;line-height:21.6px}
.q{height:36px;padding-top:6px;display:flex;align-items:center;gap:6px}.q span{flex:1}
.an{align-self:flex-end;display:flex}.an>*{min-height:48px;display:flex;align-items:center}.an b{font-weight:700;padding:0 10px}.an i{color:#65635F;padding:0 8px}
.sb{color:#fff;font-size:12.5px;font-weight:600}
.cap{text-align:center;color:#fff;font-size:15px;font-weight:600;line-height:1.5;text-shadow:0 1px 4px rgba(0,0,0,.45)}"""

ITEMS = [
    {"id": "P1", "title": "잠깐 탔다 내렸을 때 [B2 C 37 그대로 있어요]",
     "why": "차를 옮기지 않고 내렸을 때 다시 말하지 않고 한 번만 눌러 앞 자리를 되살려요.",
     "now": "P1-now.png", "after": ["P1-after.png"], "pick": "after", "cost": "차 상세에 단추 하나. 서버는 그대로. 작음"},
    {"id": "P2", "title": "내 차가 없는 가족의 위젯에도 차를 다 보여 주기",
     "why": "초대받은 가족도 위젯 하나로 우리 집 차를 다 봐요(두 대면 두 줄, 셋부터는 한 대 + \"외 N대\").",
     "now": "P2-now.png", "after": ["P2-after.png"], "pick": "after", "cost": "위젯에 보일 차 고르는 한 줄 + 위젯 그림 다시 찍기. 작음"},
    {"id": "P3", "title": "연습에서 예문을 그대로 말했으면 [시작하기]만",
     "why": "연습으로 말한 \"지하 2층 C 37\"이 진짜 주차 기록으로 남지 않아요.",
     "now": "P3-now.png", "after": ["P3-after.png"], "pick": "after", "cost": "첫 실행 연습 화면의 단추와 글. 작음"},
    {"id": "P4", "title": "[나중에]를 눌렀어도 첫 저장 뒤 한 번 더 묻기",
     "why": "위젯이 왜 좋은지 알게 된 바로 그때 한 번 더 놓을 기회가 생겨요.",
     "now": "P4-now.png", "after": ["P4-after.png"], "pick": "after", "cost": "물어본 횟수를 기억하는 값 하나. 작음"},
    {"id": "P5", "title": "블루투스 권유를 무엇을 해 주는지 보이는 말로",
     "why": "\"연결\"이 무엇을 연결하는지, 누르면 무엇이 좋아지는지 한눈에 읽혀요.",
     "now": "P5-now.png", "after": ["P5-after.png"], "pick": "after", "cost": "글과 줄 배치만. 작음"},
]


def fonts() -> None:
    jar = sorted(glob.glob(str(pathlib.Path.home() / ".gradle/caches/modules-2/files-2.1/org.robolectric/nativeruntime-dist-compat/*/*/*.jar")))[-1]
    with zipfile.ZipFile(jar) as z:                               # the Roboto the shot tests themselves draw with
        for n in ("Roboto-Regular", "Roboto-Medium", "Roboto-Bold"): (BUILD / f"{n}.ttf").write_bytes(z.read(f"fonts/{n}.ttf"))
    shutil.copy(r"C:\Windows\Fonts\NotoSansKR-VF.ttf", BUILD / "NotoSansKR-VF.ttf")


class Q(http.server.SimpleHTTPRequestHandler):
    def __init__(s, *a, **k): super().__init__(*a, directory=str(BUILD), **k)
    def log_message(s, *a): pass


def main() -> None:
    ids = sys.argv[1:] or list(S)
    BUILD.mkdir(exist_ok=True); fonts(); divs = []
    for k in ids:
        im = S[k][0](); im.save(BUILD / f"{k}.base.png")
        divs.append(f'<div class=p id={k} style="height:{im.height / 2}px;background-image:url({k}.base.png)">{S[k][1]}</div>')
    (BUILD / "where.src.html").write_text("<!doctype html><meta charset=utf-8><style>" + CSS + "</style>" + "".join(divs), encoding="utf-8")
    srv = socketserver.ThreadingTCPServer(("127.0.0.1", 0), Q); threading.Thread(target=srv.serve_forever, daemon=True).start()
    s = socket.socket(); s.bind(("127.0.0.1", 0)); port = s.getsockname()[1]; s.close()
    ch = subprocess.Popen([r"C:\Program Files\Google\Chrome\Application\chrome.exe", "--headless=new", f"--remote-debugging-port={port}", "--remote-allow-origins=*", "--no-first-run", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={tempfile.mkdtemp()}", "about:blank"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        for _ in range(80):
            try: tabs = json.load(urllib.request.urlopen(f"http://127.0.0.1:{port}/json")); break
            except Exception: time.sleep(.5)
        ws = websocket.create_connection([t for t in tabs if t["type"] == "page"][0]["webSocketDebuggerUrl"], timeout=120); c = [0]
        def cmd(m, **k):
            c[0] += 1; ws.send(json.dumps({"id": c[0], "method": m, "params": k}))
            while True:
                r = json.loads(ws.recv())
                if r.get("id") == c[0]: return r.get("result", r)
        ev = lambda e: cmd("Runtime.evaluate", expression=e, returnByValue=True, awaitPromise=True)["result"].get("value")
        cmd("Page.enable"); cmd("Emulation.setDeviceMetricsOverride", width=326, height=900, deviceScaleFactor=2, mobile=False)
        cmd("Page.navigate", url=f"http://127.0.0.1:{srv.server_address[1]}/where.src.html"); time.sleep(2)
        ev("document.fonts.ready.then(()=>1)"); time.sleep(1)
        print("fonts", ev("JSON.stringify([...document.fonts].map(f=>f.family+' '+f.weight+' '+f.status))"))
        print("over", ev("""JSON.stringify([...document.querySelectorAll('.p *')].filter(e=>{const r=e.getBoundingClientRect(),q=e.closest('.p').getBoundingClientRect();return r.right>q.right+.5||r.left<q.left-.5||r.bottom>q.bottom+.5||e.scrollWidth>e.clientWidth+1&&getComputedStyle(e).display!='inline'}).map(e=>e.closest('.p').id+':'+e.textContent.slice(0,16)))"""))
        print("sizes", ev("""JSON.stringify([...document.querySelectorAll('.who,.lbl,.cp,.tag,.q span,.an,.cap')].map(e=>{const r=e.getBoundingClientRect(),q=e.closest('.p').getBoundingClientRect();return [e.closest('.p').id,e.className||e.id,Math.round(r.left-q.left),Math.round(r.width),Math.round(r.height)]}))"""))
        for k in ids:
            r = json.loads(ev(f"(()=>{{const r=document.getElementById('{k}').getBoundingClientRect();return JSON.stringify([r.x+scrollX,r.y+scrollY,r.width,r.height])}})()"))
            d = cmd("Page.captureScreenshot", format="png", captureBeyondViewport=True, clip=dict(x=r[0], y=r[1], width=r[2], height=r[3], scale=1))
            (BUILD / f"{k}.2x.png").write_bytes(base64.b64decode(d["data"]))
            im = Image.open(BUILD / f"{k}.2x.png").convert("RGB"); im = im.resize((im.width * 3 // 2, im.height * 3 // 2), Image.LANCZOS)
            im.save(HERE / f"{k}.png"); print(k, im.size)
    finally:
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(ch.pid)], capture_output=True); srv.shutdown()
    (HERE / "items.json").write_text(json.dumps(ITEMS, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__": main()
