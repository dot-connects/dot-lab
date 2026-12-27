"""today's covers of the six trips, from the app's real runtime -> now/img (as r58-shape/covers.py)."""
import json, pathlib, sys, types
HERE = pathlib.Path(__file__).resolve().parent; M = HERE.parents[1]
shot = types.ModuleType("shot"); shot.__file__ = str(M / "r43-themes" / "shot.py"); sys.path.insert(0, str(M / "r43-themes"))
exec(pathlib.Path(shot.__file__).read_text(encoding="utf-8").split("with render_slot():")[0], shot.__dict__)
B = [("bali","a/c-paper","a",dict(title="발리",period="5월 1일 – 8일")),("canada","a/c-paper","a",dict(title="캐나다",period="12월 18일 – 27일")),
     ("italy","b/c-window","b",dict(title="이탈리아",period="2024년 9월 28일 – 10월 4일",count="장소 열두 곳, 사진 마흔한 장")),("cebu","photo/c1","photo",dict(title="세부",period="2024. 4. 27 – 5. 4")),
     ("kyoto","diary/c-window","diary",dict(title="교토",period="2025년 11월 21일 – 24일")),("jeju","mag/c-mast","mag",dict(mast="TRAVEL",title="제주",period="2026년\n6월 12일 – 14일"))]
specs = [{"theme": t, "name": n, "variant": "before", "pages": [{"layout": l, "ids": [n], "text": x}]} for n, l, t, x in B]
OUT = HERE / "now"; (OUT / "specs.json").write_text(json.dumps(specs, ensure_ascii=False), encoding="utf-8"); shot.HERE = OUT
get = shot.Handler.do_GET
def do_GET(self):
    n = self.path.split("?")[0]; f = HERE / "img" / n.rsplit("/", 1)[-1]
    if "/samples/" in n and f.is_file():
        d = f.read_bytes(); self.send_response(200); self.send_header("content-type", "image/jpeg"); self.send_header("content-length", str(len(d))); self.end_headers(); self.wfile.write(d); return
    get(self)
shot.Handler.do_GET = do_GET
with shot.render_slot(): shot.main(sys.argv[1:])
