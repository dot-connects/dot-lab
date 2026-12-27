"""r59: today's covers and the new lettering, both from the app's real book runtime (app/assets/book) -> real/img/<name>-<now|new>-0.jpg.
python real.py [name ...]"""
import json, pathlib, sys, types
HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "r43-themes"))
shot = types.ModuleType("shot"); shot.__file__ = str(HERE.parent / "r43-themes" / "shot.py")
exec(pathlib.Path(shot.__file__).read_text(encoding="utf-8").split("with render_slot():")[0], shot.__dict__)
PH = HERE.parent / "r57-warm" / "opus" / "img"
C = [  # name, layout, photo, title, period, more words, crop
    ("cebu", "photo/c1", "cebu", "세부", "2024. 4. 27 – 5. 4", {}, None),
    ("group", "photo/c1", "group", "스위스", "2026. 5. 1 – 5. 8", {}, None),
    ("night", "photo/c1", "black", "옐로나이프", "2025. 12. 18 – 12. 27", {}, None),
    ("bali", "a/c-plate", "bali", "발리", "2026년 5월 1일 – 8일", {}, "38% 50%"),
    ("canada", "a/c-plate", "canada", "캐나다", "2025년 12월 18일 – 27일", {}, "20% 50%"),
    ("month", "a/c-plate", "making", "제주 한 달 살기", "2026년 3월 1일 – 30일", {}, None),
    ("kyoto", "mag/c-mast", "tall", "교토", "2025년 11월 21일 – 24일", {"mast": "TRAVEL"}, None),
    ("magsea", "mag/c-mast", "cebu", "세부", "2024년 4월 27일 – 5월 4일", {"mast": "TRAVEL"}, None),
    ("frame", "mag/c-frame", "group", "스위스", "2026년 5월 1일 – 8일", {"mast": "TRAVEL", "lines": "빙하 앞에서"}, None),
    ("italy", "b/c-window", "italy", "이탈리아", "2024년 9월 28일 – 10월 4일", {"count": "장소 열두 곳, 사진 마흔한 장"}, None),
    ("coast", "b/c-window", "blue", "제주", "2026년 5월 1일 – 8일", {"count": "장소 아홉 곳, 사진 서른 장"}, None),
    ("album", "album/cover-board", "group", "스위스", "2026. 5. 1 – 5. 8", {}, None),
    ("diary", "diary/c-window", "italy", "이탈리아 일기", "2024년 9월 28일 – 10월 4일", {}, None),
    ("summer", "diary/c-window", "making", "초록이 좋았던 여름", "2026년 6월 12일 – 14일", {}, None),
    ("over", "diary/c-over", "making", "초여름", "2026년 6월 12일 – 14일", {}, None),
    ("paper", "diary/c-paper", "tall", "교토 일기", "2025년 11월 21일 – 24일", {}, None),
    ("bleed", "a/c-bleed", "tall", "교토", "2025년 11월 21일 – 24일", {}, None),
    ("strip", "photo/c2", "group", "스위스", "2026. 5. 1 – 5. 8", {}, None),
]

T=[("photo/c1","cebu"),("photo/c2","group"),("photo/c3","group"),("a/c-plate","bali"),("a/c-bleed","tall"),("a/c-paper","group"),("a/c-band","bali"),("mag/c-mast","tall"),("mag/c-window","tall"),("mag/c-frame","group"),("b/c-window","italy"),("b/c-bleed","tall"),("b/c-index","italy"),("album/cover-board","group"),("album/cover-side","tall"),("album/cover-cloth","bali"),("diary/c-window","italy"),("diary/c-paper","tall"),("diary/c-over","making")]
specs=[]
for fmt in ("phone",):
  for title in ("발리","제주 한 달 살기","부모님과 함께한 첫 제주"):
    for l,p in T:
      specs.append({"theme":l.split("/")[0],"name":f"{fmt}-{len(title)}-{l.replace('/','_')}","variant":"before","fmt":fmt,"type":2,"pages":[{"layout":l,"ids":[p],"text":{"title":title,"period":"2025년 12월 28일 – 2026년 1월 4일","mast":"TRAVEL","lines":"빙하 앞에서","count":"장소 열두 곳, 사진 마흔한 장","toc":"첫째 날\n둘째 날","memo":"둘이서"}}]})
shot.HERE = HERE / "chk"
(shot.HERE / "specs.json").write_text(json.dumps(specs, ensure_ascii=False), encoding="utf-8")
bj = shot.book_json
shot.__dict__["book_json"] = lambda s: {**bj(s), "coverType": s["type"], "format": s["fmt"]}
get = shot.Handler.do_GET
def do_GET(self):
    n = self.path.split("?")[0]; f = PH / n.rsplit("/", 1)[-1]
    if "/samples/" in n and f.is_file():
        d = f.read_bytes(); self.send_response(200); self.send_header("content-type", "image/jpeg"); self.send_header("content-length", str(len(d))); self.end_headers(); self.wfile.write(d); return
    get(self)
shot.Handler.do_GET = do_GET
with shot.render_slot():
    shot.main([])
