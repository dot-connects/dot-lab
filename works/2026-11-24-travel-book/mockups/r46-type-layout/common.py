"""r46: sample words and photos for the catalogue pages (taken from r45/build.py)."""
import json, pathlib
THEMES = pathlib.Path(__file__).resolve().parents[2] / "app" / "assets" / "book" / "themes"

# ---------------- sample words for every text key (catalogue pages) ----------------
BODY = ["전망 바위까지 한 시간 사십 분이 걸렸다. 물은 중간에 다 마셨다.",
        "전망 바위까지 한 시간 사십 분이 걸렸다. 물은 중간에 다 마셨다. 해가 넘어갈 때까지 바위에 앉아 있다가 헤드랜턴을 켜고 내려왔다.",
        "두 시에 구시가에 도착했다. 평일이라 그런지 골목에 사람이 거의 없었다. 지도는 한 번 펴 보고 접었다.\n\n저녁은 야시장에서 먹었다. 꼬치는 뭘 골라도 다섯 개에 만 원이라 서서 먹고 세 번을 더 사 먹었다. 숙소까지 걸어서 이십 분."]
TOC = json.dumps([{"r": "03–08", "t": "첫째 날", "s": ["구시가", "야시장"]}, {"r": "09–18", "t": "둘째 날", "s": ["언덕길", "전망 바위", "능선"]}, {"r": "19–26", "t": "셋째 날", "s": ["모래섬", "항구"]}], ensure_ascii=False)
FIX = {"period": "2026. 6. 12 – 6. 14", "count": "장소 아홉 곳, 사진 예순네 장", "times": "09:20  언덕길\n10:40  풀밭 언덕\n16:10  전망 바위\n19:30  능선", "place": "전망 바위", "meta": "능선 · 6월 13일 오후 4시",
       "quote": "여기서 보는 게 제일 좋아요", "who": "민박집 주인, 6월 13일", "line": "여기서 보는 게 제일 좋아요", "hd": "차례", "colophon": "사진과 글 우리 둘\n2026년 6월", "coltitle": "산과 바다",
       "credit": "6월 13일, 능선", "date": "6월 13일 토요일", "deck": "올라가는 데 한 시간 사십 분이 걸렸습니다.", "head": "둘째 날, 능선", "kicker": "Day Two", "last": "네 시 배로 돌아왔다.",
       "lines": "구시가에서 하루\n산에서 하루", "mast": "TRAVEL", "sign": "6월, 돌아와서", "stamp": "'26 6 13", "w1": "아침", "w2": "저녁", "b1": BODY[0], "b2": "내려와서 야시장에 갔다. 꼬치 다섯 개에 만 원.",
       "item1": "구시가", "item2": "능선", "item3": "모래섬", "item4": "돌아오는 길", "pg1": "04", "pg2": "10", "pg3": "18", "pg4": "24", "index": "",
       "l0": "한치 물회, 7천 원", "l4": "귤 한 봉지, 5천 원", "l5": "엽서 두 장", "capl": "꼬치 다섯 개에 만 원", "capr": "가게는 열 시까지", "capu": "언덕길, 오전 9시", "capd": "전망 바위, 오후 4시"}
for i, (n, t) in enumerate([("돌담 골목", "14:10 · 사람이 없었다"), ("야시장", "18:20 · 꼬치 다섯 개에 만 원"), ("저녁 거리", "19:40 · 절반은 문을 닫았다"), ("숙소 가는 길", "22:30 · 걸어서 이십 분"), ("아침 산책", "07:50 · 빵집은 여덟 시")]):
    FIX[f"n{i}"], FIX[f"t{i}"] = n, t


def txt(key, lim, lay, kind):
    seq = "/seq-" in lay
    if key == "toc": return TOC if kind == "toc" else "01 구시가\n02 야시장\n03 능선\n04 전망 바위\n05 모래섬\n06 항구"
    if key == "title": return ("여름" if lim <= 2 else "여름 섬" if lim <= 4 else "산과 바다") if kind == "cover" else ("능선" if lim < 8 else "능선에서 하루")
    if key == "no": return "03" if lim <= 2 else "26"
    if key == "dayline": return "둘째 날" if lim <= 8 else "둘째 날 · 능선"
    if key == "day": return "능선, 6월 13일" if lim <= 16 else "6월 13일 토요일, 능선"
    if key in ("l1", "l2", "l3"): return {"l1": "돌아보고", "l2": "웃다가", "l3": "뛰었다"}[key] if seq else {"l1": "꼬치, 만 원", "l2": "빵 두 개", "l3": "커피 한 잔"}[key]
    if key in ("cap", "cap1", "cap2", "cap3", "cap4"): return "전망 바위, 오후 네 시" if lim <= 30 else "해 질 때까지 바위에 앉아 있었다"
    if key == "memo": return "한 시간 사십 분 올라감" if lim <= 30 else "올라가는 데 한 시간 사십 분. 물은 중간에 다 마셨다." if lim <= 100 else BODY[1]
    if key == "body": return BODY[0] if lim <= 70 else BODY[1] if lim <= 150 else BODY[2]
    return FIX.get(key, "전망 바위")[:lim] if key not in ("times", "colophon", "lines") else FIX[key]


POOL = {"P": ["s07", "s08", "s03", "s06", "s10", "s09"], "L": ["s02", "s05", "s01", "s04", "s10", "s09", "s03", "s06"], "X": ["s04", "s01", "s06", "s09", "s02", "s05", "s03", "s10", "s07", "s08"]}


def pick(slots, n):
    """One photo per slot by its orientation; n rotates the pools so neighbouring pages differ."""
    out, k = [], {"P": n, "L": n, "X": n}
    for s in slots:
        p = s if s in "PL" else "X"
        for _ in range(12):
            c = POOL[p][k[p] % len(POOL[p])]; k[p] += 1
            if c not in out: break
        out.append(c)
    return out


def catalogue(t, NEW, RETIRED):
    lays = [(l["id"], "".join(l["slots"]), l["texts"], l["kind"], False) for l in json.loads((THEMES / t / "layouts.json").read_text(encoding="utf-8")) if l["kind"] != "map" and l["id"] not in RETIRED]
    news = [(i, s, x, "photo", True) for i, (s, x, _) in NEW.items() if i.startswith(t + "/")]
    # the new pages right after the theme's own photo pages, before its text / end pages
    cut = max(k for k, l in enumerate(lays) if l[3] in ("photo", "chapter", "cover")) + 1
    lays = lays[:cut] + news + lays[cut:]
    pages = [{"layout": i, "ids": pick(s, n), "text": {k: txt(k, v, i, kind) for k, v in x.items()}} for n, (i, s, x, kind, _) in enumerate(lays)]
    return lays, pages


