"""r58: the four shelf books with today's covers from the app's real runtime -> img/."""
import json, pathlib, sys
HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "r43-themes"))
import types
shot = types.ModuleType("shot"); shot.__file__ = str(HERE.parent / "r43-themes" / "shot.py")
exec(pathlib.Path(shot.__file__).read_text(encoding="utf-8").split("with render_slot():")[0], shot.__dict__)   # the file runs its own specs on import
PH = HERE.parent / "r57-warm" / "opus" / "img"
B = [("bali","a/c-band","a",dict(title="발리",period="5월 1일 – 8일")),("bali2","a/c-paper","a",dict(title="발리",period="5월 1일 – 8일")),
     ("canada","a/c-band","a",dict(title="캐나다",period="12월 18일 – 27일")),("canada2","a/c-paper","a",dict(title="캐나다",period="12월 18일 – 27일")),
     ("italy","b/c-window","b",dict(title="이탈리아",period="2024.9.28–10.4",count="장소 열두 곳, 사진 마흔한 장")),
     ("cebu","photo/c1","photo",dict(title="세부",period="4월 27일 – 5월 4일"))]
specs = [{"theme": t, "name": n, "variant": "before", "pages": [{"layout": l, "ids": [n.rstrip("2")], "text": x}]} for n, l, t, x in B]
(HERE / "specs.json").write_text(json.dumps(specs, ensure_ascii=False), encoding="utf-8")
shot.HERE = HERE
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
