"""r57: today's covers (6 themes x 3 hard photos) from the app's real book runtime -> now/img/. Uses r43-themes/shot.py."""
import json, pathlib, sys
HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "r43-themes"))
import types
shot = types.ModuleType("shot"); shot.__file__ = str(HERE.parent / "r43-themes" / "shot.py")
exec(pathlib.Path(shot.__file__).read_text(encoding="utf-8").split("with render_slot():")[0], shot.__dict__)   # the file runs its own specs on import
PH = HERE / "opus" / "img"
P1, P2 = "2026년 5월 1일 – 8일", "2026. 5. 1 – 5. 8"
L = {"photo": ("photo/c1", dict(period=P2)), "a": ("a/c-plate", dict(period=P1)),
     "mag": ("mag/c-mast", dict(mast="TRAVEL", period="2026년\n5월 1일 – 8일")), "b": ("b/c-window", dict(period=P1, count="장소 열두 곳, 사진 마흔한 장")),
     "album": ("album/cover-board", dict(period=P2)), "diary": ("diary/c-window", dict(period=P1))}
T = {"blue": "발리", "black": "캐나다", "group": "스위스"}
specs = [{"theme": t, "name": f"{t}-now", "variant": "before", "pages": [{"layout": l, "ids": [p], "text": {**x, "title": T[p]}} for p in T]} for t, (l, x) in L.items()]
(HERE / "now" / "specs.json").write_text(json.dumps(specs, ensure_ascii=False), encoding="utf-8")
shot.HERE = HERE / "now"
get = shot.Handler.do_GET
def do_GET(self):
    n = self.path.split("?")[0]
    f = PH / n.rsplit("/", 1)[-1]
    if "/samples/" in n and f.is_file():
        d = f.read_bytes(); self.send_response(200); self.send_header("content-type", "image/jpeg"); self.send_header("content-length", str(len(d))); self.end_headers(); self.wfile.write(d); return
    get(self)
shot.Handler.do_GET = do_GET
with shot.render_slot():
    shot.main(sys.argv[1:])
