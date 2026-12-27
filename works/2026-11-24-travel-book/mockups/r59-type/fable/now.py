"""r59 fable: today's covers for the photos r58 did not render, from the app's real book runtime -> now/. Uses r43-themes/shot.py."""
import json, pathlib, shutil, sys, types
HERE = pathlib.Path(__file__).resolve().parent
R43 = HERE.parents[1] / "r43-themes"
sys.path.insert(0, str(R43))
shot = types.ModuleType("shot"); shot.__file__ = str(R43 / "shot.py")
exec(pathlib.Path(shot.__file__).read_text(encoding="utf-8").split("with render_slot():")[0], shot.__dict__)   # the file runs its own specs on import
B = [("kyoto-diary", "diary", "diary/c-window", "kyoto", dict(title="가을, 교토를 걷다", period="2025년 11월 21일 – 24일")),
     ("kyoto-mag", "mag", "mag/c-mast", "kyoto", dict(title="교토", mast="TRAVEL", period="2025년\n11월 21일 – 24일")),
     ("jeju-album", "album", "album/cover-board", "jeju", dict(title="제주", period="2026. 3. 6 – 3. 9")),
     ("udo-plate", "a", "a/c-plate", "udo", dict(title="제주 한 달 살기", period="2026년 3월 1일 – 30일"))]
specs = [{"theme": t, "name": n, "variant": "before", "pages": [{"layout": l, "ids": [p], "text": x}]} for n, t, l, p, x in B]
(HERE / "specs.json").write_text(json.dumps(specs, ensure_ascii=False), encoding="utf-8")
shot.HERE = HERE
get = shot.Handler.do_GET
def do_GET(self):
    f = HERE / "img" / self.path.split("?")[0].rsplit("/", 1)[-1]
    if "/samples/" in self.path and f.is_file():
        d = f.read_bytes(); self.send_response(200); self.send_header("content-type", "image/jpeg"); self.send_header("content-length", str(len(d))); self.end_headers(); self.wfile.write(d); return
    get(self)
shot.Handler.do_GET = do_GET
with shot.render_slot():
    shot.main(sys.argv[1:])
for n, *_ in B:   # shot.py writes img/<name>-0.jpg
    shutil.move(HERE / "img" / f"{n}-0.jpg", HERE / "now" / f"{n}.jpg")
