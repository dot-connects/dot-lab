"""r45: writes specs.json (for shot.py) and index.html. Run: python build.py && python shot.py && python shot_index.py
(1) ten fonts, (2) the first six pages of a sample book per theme, (3) every page layout of every theme (the app's own
layouts.json + NEW below; the map pages are left out: they are drawn from the trip's GPS, not from photos)."""
import json, pathlib
H = pathlib.Path(__file__).parent
THEMES = H.parents[1] / "app" / "assets" / "book" / "themes"
ORDER = ["photo", "b", "mag", "a", "album", "diary"]
NAMES = {"photo": "사진만", "b": "기록 카드", "mag": "잡지", "a": "여백의 책", "album": "앨범", "diary": "일기"}
P = lambda layout, ids="", **text: {"layout": layout, "ids": ids.split(), "text": text}

# ---------------- the 25 new layouts: what goes into each theme's layouts.json ----------------
NEW = {
    "a/hero5": ("LPPPP", {"cap": 40}, "가로 1 + 작은 4"), "a/step2": ("PL", {"cap": 30}, "세로 1 + 가로 1"), "a/tall-side": ("PLL", {"cap": 24}, "세로 1 + 옆 가로 2"),
    "a/mix4": ("PLLL", {"cap": 40}, "세로 1 + 가로 3"), "a/hero6": ("APPSSS", {"cap": 40}, "큰 1 + 옆 2 + 아래 3"),
    "photo/op3": ("LSS", {"day": 16}, "날 여는 쪽 3장"), "photo/mix4": ("LPLL", {}, "가로 1 + 세로 1 + 가로 2"), "photo/five": ("PPPPP", {}, "세로 2 + 세로 3"), "photo/hero6": ("APPPPP", {}, "큰 1 + 작은 5"),
    "b/e-five": ("LSSSS", {"no": 2, "place": 12, "meta": 28, "cap": 40}, "머리 + 가로 1 + 작은 4"), "b/e-scene": ("PLL", {"no": 2, "place": 10, "meta": 28, "memo": 64, "cap": 30}, "세로 1 + 머리 + 가로 2"),
    "b/e-list5": ("SSSSS", {"no": 2, "place": 12, "meta": 28, **{f"{k}{i}": n for i in range(5) for k, n in (("n", 10), ("t", 28))}}, "들른 곳 다섯 줄"), "b/e-hero6": ("APPSSS", {"place": 10, "cap": 30}, "큰 1 + 옆 2 + 아래 3"),
    "mag/pinwheel": ("LPPL", {"cap": 30, "body": 110}, "엇갈린 4 + 짧은 기사"), "mag/side-notes": ("PLL", {"cap1": 16, "cap2": 16, "deck": 48}, "세로 1 + 옆 단 가로 2"),
    "mag/step2": ("PL", {"cap": 36}, "세로 1 + 가로 1"), "mag/hero5": ("LPPPP", {"cap": 40}, "가로 1 + 세로 4"),
    "album/five": ("PSSLL", {"memo": 44}, "세로 1 + 정사각 2 + 가로 2"), "album/tall-wide": ("PL", {"memo": 24}, "세로 1 + 가로 1"), "album/pocket6": ("LLLLLL", {"memo": 60}, "가로 6"),
    "diary/margin3": ("SSS", {"body": 220}, "일기 + 여백 사진 3"), "diary/hero5": ("LSSSS", {"body": 110}, "가로 1 + 작은 4 + 일기"), "diary/side2": ("PL", {"cap": 40}, "세로 1 + 가로 1 + 메모"),
    "diary/row4": ("PPPP", {"body": 200}, "작은 세로 4 + 일기"), "diary/sheet6": ("AAAAAA", {"w1": 4, "b1": 85}, "모음 6 + 짧은 일기"),
}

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


def catalogue(t):
    lays = [(l["id"], "".join(l["slots"]), l["texts"], l["kind"], False) for l in json.loads((THEMES / t / "layouts.json").read_text(encoding="utf-8")) if l["kind"] != "map"]
    news = [(i, s, x, "photo", True) for i, (s, x, _) in NEW.items() if i.startswith(t + "/")]
    # the new pages right after the theme's own photo pages, before its text / end pages
    cut = max(k for k, l in enumerate(lays) if l[3] in ("photo", "chapter", "cover")) + 1
    lays = lays[:cut] + news + lays[cut:]
    pages = [{"layout": i, "ids": pick(s, n), "text": {k: txt(k, v, i, kind) for k, v in x.items()}} for n, (i, s, x, kind, _) in enumerate(lays)]
    return lays, pages


# ---------------- (2) the first six pages of a sample book ----------------
FIRST = {
    "photo": [P("photo/c1", "s07", title="산과 바다", period="2026. 6. 12 – 6. 14"), P("photo/op3", "s03 s04 s05", day="구시가, 6월 12일"), P("photo/five", "s08 s03 s04 s05 s09"),
              P("photo/op", "s09", day="능선, 6월 13일"), P("photo/hero6", "s07 s06 s10 s03 s02 s01"), P("photo/mix4", "s02 s08 s10 s06")],
    "b": [P("b/c-window", "s07", title="산과 바다", period="2026년 6월 12일 – 14일", count="장소 아홉 곳, 사진 예순네 장"),
          P("b/op-times", "s03", dayline="첫째 날", day="6월 12일 금요일", times="14:10  구시가 골목\n18:20  야시장\n19:40  저녁 거리\n22:30  숙소 가는 길"),
          P("b/e-five", "s05 s04 s03 s08 s09", no="01", place="구시가", meta="6월 12일 · 오후 2시 – 밤 10시", cap="골목, 야시장, 저녁 거리, 숙소 가는 길"),
          P("b/e-list5", "s03 s04 s05 s08 s09", no="02", place="구시가 한 바퀴", meta="6월 12일 · 다섯 곳", **{k: FIX[k] for i in range(5) for k in (f"n{i}", f"t{i}")}),
          P("b/e-scene", "s07 s02 s10", no="04", place="전망 바위", meta="능선 · 6월 13일 오후 4시 10분", memo="올라가는 데 한 시간 사십 분. 물은 중간에 다 마셨다.", cap="해 질 때까지 바위에 앉아 있었다"),
          P("b/e-hero6", "s01 s06 s10 s09 s02 s03", place="모래섬", cap="배로 십오 분. 물이 차서 발만 담갔다")],
    "mag": [P("mag/c-mast", "s07", mast="TRAVEL", period="6. 12 – 6. 14", title="산과 바다", lines="구시가에서 하루\n산에서 하루\n섬에서 반나절"),
            P("mag/op-spread", "s08", kicker="Day One", title="구시가", deck="두 시에 도착해서 밤 열 시까지 걸었습니다.", credit="6월 12일, 구시가"),
            P("mag/pinwheel", "s05 s08 s07 s03", cap="6월 12일, 구시가", body="평일이라 골목에는 사람이 거의 없었습니다. 가게는 절반쯤 문을 닫았습니다.\n\n꼬치는 뭘 골라도 다섯 개에 만 원이었습니다."),
            P("mag/wide-text", "s04", cap="야시장, 오후 6시 20분", body="해가 지자 야시장 쪽에서 연기가 올라왔습니다. 우리는 서서 먹고 세 번을 더 사 먹었습니다.\n\n숙소까지는 걸어서 이십 분이 걸렸습니다. 돌아와서 바로 잤습니다."),
            P("mag/side-notes", "s07 s02 s10", cap1="전망 바위, 오후 4시", cap2="내려오기 전", deck="올라가는 데 한 시간 사십 분. 해가 넘어갈 때까지 바위에 앉아 있었습니다."),
            P("mag/hero5", "s01 s06 s09 s03 s10", cap="모래섬. 배로 십오 분, 물이 차서 발만 담갔습니다.")],
    "a": [P("a/c-band", "s07", title="산과 바다", period="2026년 6월 12일 – 14일"), P("a/op-bleed", "s03", dayline="첫째 날", day="6월 12일 금요일, 구시가로"),
          P("a/hero5", "s05 s04 s03 s08 s09", cap="구시가에서 하루. 두 시에 도착해서 밤 열 시까지."), P("a/step2", "s08 s05", cap="숙소까지 걸어서 이십 분"),
          P("a/op-bleed", "s09", dayline="둘째 날", day="6월 13일 토요일, 능선"), P("a/mix4", "s06 s10 s09 s02", cap="올라가는 길에 세 번 쉬었다")],
    "album": [P("album/cover-board", "s07", title="산과 바다", period="2026. 6. 12 – 6. 14", memo="둘이서, 버스로"), P("album/day-road", "s03 s04", dayline="첫날 · 구시가", stamp="'26 6 12", memo="도착하자마자 시장부터"),
              P("album/five", "s08 s04 s03 s05 s09", memo="구시가 한 바퀴. 꼬치 다섯 개에 만 원, 세 번 사 먹음"), P("album/tall-wide", "s07 s02", memo="전망 바위까지 한 시간 사십 분"),
              P("album/pocket6", "s01 s06 s09 s10 s02 s05", memo="섬에서 반나절. 물이 차서 발만 담갔다. 돌아오는 배는 네 시"), P("album/full", "s08")],
    "diary": [P("diary/c-window", "s07", title="산과 바다 일기", period="2026년 6월 12일 – 14일"),
              P("diary/op-photo", "s03", date="6월 12일 금요일", place="구시가, 야시장", body="두 시에 구시가에 도착했다. 평일이라 그런지 골목에 사람이 거의 없었다. 지도는 한 번 펴 보고 접었다."),
              P("diary/margin3", "s04 s05 s08", body=BODY[2] + "\n\n가게 절반은 문을 닫았는데 골목은 그게 더 좋았다."),
              P("diary/side2", "s08 s05", cap="숙소 가는 길. 걸어서 이십 분이라더니 삼십 분 걸렸다."),
              P("diary/hero5", "s02 s09 s06 s10 s07", body=BODY[1]),
              P("diary/row4", "s03 s09 s06 s10", body="아침 여덟 시에 빵집이 열어서 빵을 사 들고 언덕길로 갔다. 올라가는 동안 세 번 쉬었다.\n\n풀밭 언덕에서 점심을 먹었다. 바람이 세게 불어서 모자를 두 번 놓쳤다.")],
}

# ---------------- (1) fonts ----------------
# label, css family in the book, specimen family, kind, licence + where verified, weights [(name, css weight, file)], note
G = "google/fonts ofl/"
FONTS = [
    ("프리텐다드", "Pretendard", "고딕 · 기본", "SIL OFL 1.1 (orioncactus/pretendard LICENSE)", [("가늘게", 300, "Pretendard-var"), ("보통", 400, "Pretendard-var"), ("굵게", 600, "Pretendard-var")], "가변 100–900 · 426 KB · 앱에 들어 있음", "유지"),
    ("마루부리", "MaruBuri", "명조 · 부드러움", "SIL OFL 1.1 (hangeul.naver.com/font)", [("가늘게", 300, "MaruBuri-Light"), ("보통", 400, "MaruBuri-Regular"), ("굵게", 600, "MaruBuri-SemiBold")], "Light · Regular · SemiBold · Bold · 4개 681 KB", "유지"),
    ("나눔손글씨 펜", "Nanum Pen Script", "손글씨 · 펜", "SIL OFL 1.1 (" + G + "nanumpenscript)", [("한 가지", 400, None)], "1개 474 KB · 앨범 펜 메모", "유지"),
    ("개구", "Gaegu", "손글씨 · 또박또박", "SIL OFL 1.1 (" + G + "gaegu)", [("가늘게", 300, "Gaegu-Light"), ("보통", 400, "Gaegu-Regular"), ("굵게", 700, "Gaegu-Bold")], "Light · Regular · Bold · 3개 491 KB", "유지"),
    ("디필레이아", "Diphylleia", "제목용 명조 · 가늘고 또렷", "SIL OFL 1.1 (" + G + "diphylleia)", [("한 가지", 400, "Diphylleia-Regular")], "1개 197 KB · JAMO 2022", "새로"),
    ("나눔스퀘어 네오", "NanumSquare Neo", "고딕 · 네모 반듯", "네이버 나눔 글꼴 라이선스 = SIL OFL 1.1 (hangeul.naver.com/font, 전용 문서는 zip 에 없음)", [("가늘게", 300, "NanumSquareNeo-aLt"), ("보통", 400, "NanumSquareNeo-bRg"), ("굵게", 700, "NanumSquareNeo-cBd")], "Light · Regular · Bold · ExtraBold · Heavy · 4개 447 KB", "새로"),
    ("라인 시드", "LINE Seed KR", "고딕 · 둥글고 기하학적", "SIL OFL 1.1 (github.com/line/seed OFL.txt, 파일은 seed.line.me)", [("가늘게", 300, "LINESeedKR-Th"), ("보통", 400, "LINESeedKR-Rg"), ("굵게", 700, "LINESeedKR-Bd")], "Thin · Regular · Bold · 3개 411 KB", "새로"),
    ("해바라기", "Sunflower", "좁은 제목용 · 포스터", "SIL OFL 1.1 (" + G + "sunflower)", [("가늘게", 300, "Sunflower-Light"), ("보통", 500, "Sunflower-Medium"), ("굵게", 700, "Sunflower-Bold")], "Light · Medium · Bold · 3개 160 KB", "새로"),
    ("오르빗", "Orbit", "타자기풍 · 고른 획", "SIL OFL 1.1 (" + G + "orbit)", [("한 가지", 400, "Orbit-Regular")], "1개 106 KB · JAMO 2022", "새로"),
    ("연성", "Yeon Sung", "붓펜 · 가벼운 붓글씨", "SIL OFL 1.1 (" + G + "yeonsung)", [("한 가지", 400, "YeonSung-Regular")], "1개 313 KB · 배달의민족 연성", "새로"),
]
SPBODY = "두 시에 구시가에 도착했다. 평일이라 그런지 골목에 사람이 거의 없었다. 지도는 한 번 펴 보고 접었다. 저녁은 야시장에서 먹었다. 꼬치 다섯 개에 만 원, 세 번 사 먹었다."
face, cards = "", ""
for n, (label, fam, kind, lic, ws, size, tag) in enumerate(FONTS):
    cols = ""
    for i, (wn, w, f) in enumerate(ws):
        sf = f"sp{n}-{i}"
        src = f"fonts/{f}.woff2" if f else "../../worker/public/fonts/NanumPenScript-Regular.woff2"
        face += f'@font-face{{font-family:"{sf}";font-weight:100 900;src:url({src})}}\n'
        big = 1.25 if fam in ("Nanum Pen Script", "Gaegu", "Yeon Sung") else 1
        cols += (f'<div class="w" style="font-family:{sf};font-weight:{w};--k:{big}"><i>{wn}</i><b class="brand">여행 한 권</b><h4>산과 바다</h4><p>{SPBODY}</p></div>')
    cards += (f'<article class="fcard"><h3>{n + 1}. {label}<small>{kind}</small><em class="{"nw" if tag == "새로" else ""}">{tag}</em></h3>'
              f'<p class="meta">{lic}<br>{size}</p><div class="spec c{len(ws)}">{cols}</div></article>')

# ---------------- specs ----------------
specs = [{"name": f"first-{t}", "theme": t, "mods": ["lay"], "pages": FIRST[t]} for t in ORDER]
CAT = {}
for t in ORDER:
    lays, pages = catalogue(t); CAT[t] = lays
    specs.append({"name": f"cat-{t}", "theme": t, "mods": ["lay"], "pages": pages})
FPAGE = [P("a/c-plate", "s07", title="산과 바다", period="2026년 6월 12일 – 14일"), P("a/plate-text", "s02", cap="둘째 날 · 능선", body=BODY[1])]
for n, f in enumerate(FONTS): specs.append({"name": f"font-{n}", "theme": "a", "mods": [], "font": f[1], "pages": FPAGE})
(H / "specs.json").write_text(json.dumps(specs, ensure_ascii=False), encoding="utf-8")
(H / "new-layouts.json").write_text(json.dumps([{"id": i, "kind": "chapter" if i == "photo/op3" else "photo", "slots": list(s), "texts": x, "what": w} for i, (s, x, w) in NEW.items()], ensure_ascii=False, indent=1), encoding="utf-8")

# ---------------- index.html ----------------
fig = lambda src, cap, new=False: f'<figure class="{"nw" if new else ""}"><img src="img/{src}.jpg" alt="{cap}" loading="lazy" width="900" height="1200"><figcaption>{cap}</figcaption></figure>'
fontpages = "".join(f'<div class="fp"><b>{n + 1}. {f[0]}</b><div>{fig(f"font-{n}-0", "표지")}{fig(f"font-{n}-1", "본문")}</div></div>' for n, f in enumerate(FONTS))
themes = ""
for t in ORDER:
    first = "".join(fig(f"first-{t}-{i}", f'{i + 1}쪽 · {p["layout"].split("/")[1]}' + (" · 새 틀" if p["layout"] in NEW else ""), p["layout"] in NEW) for i, p in enumerate(FIRST[t]))
    cat = "".join(fig(f"cat-{t}-{i}", f'{lid.split("/")[1]} · {" ".join(s) or "사진 없음"}', new) for i, (lid, s, x, kind, new) in enumerate(CAT[t]))
    nn = sum(1 for l in CAT[t] if l[4])
    themes += (f'<section class="band" id="first-{t}"><p class="part">{NAMES[t]}</p><h2>처음 6쪽</h2><div class="strip">{first}</div></section>'
               f'<section class="band" id="cat-{t}"><h2>{NAMES[t]} · 쪽 틀 전부 {len(CAT[t])}개 <small>(새 틀 {nn}개는 갈색 이름)</small></h2><div class="grid">{cat}</div></section>')
CSS = '''
:root{color-scheme:light dark;--bg:light-dark(#f3efe8,#1c1916);--ink:light-dark(#2a2420,#eee8e0);--sub:light-dark(#6b625a,#b3aa9f);--acc:light-dark(#8a5a34,#d9a878);--line:light-dark(#d9d1c5,#3a342e);--card:light-dark(#fbf8f2,#26221e)}
*{box-sizing:border-box;min-width:0}
body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.6 "sp0-1",system-ui,sans-serif;overflow-x:clip;word-break:keep-all}
.band{padding:18px max(5vw,16px);max-width:1500px;margin:0 auto}
h1{font-size:30px;line-height:1.15;margin:0 0 10px}
.part{font-size:14px;font-weight:700;letter-spacing:.06em;color:var(--acc);margin:22px 0 0;padding-top:18px;border-top:2px solid var(--ink)}
h2{font-size:22px;margin:0 0 8px}h2 small{font-size:13px;font-weight:400;color:var(--sub)}
.why,.lead{color:var(--sub);margin:0 0 12px;max-width:68ch}.lead{color:var(--ink)}
ul{margin:0 0 8px;padding-left:20px;max-width:68ch}li{margin-bottom:5px}
.strip{display:flex;gap:12px;overflow-x:auto;scroll-snap-type:x mandatory;padding-bottom:10px}
figure{margin:0}.strip figure{flex:0 0 min(78vw,330px);scroll-snap-align:start}
figure img{width:100%;height:auto;display:block;border-radius:3px;box-shadow:0 2px 10px rgba(0,0,0,.16)}
figcaption{font-size:12.5px;line-height:1.35;color:var(--sub);margin-top:6px;overflow-wrap:anywhere}
figure.nw figcaption{color:var(--acc);font-weight:700}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:16px 12px}
.fcard{margin:0 0 16px;padding:16px 16px 14px;background:var(--card);border-radius:10px;border:1px solid var(--line)}
.fcard h3{margin:0;font-size:19px;line-height:1.3;display:flex;flex-wrap:wrap;align-items:baseline;gap:4px 10px}
.fcard h3 small{font-size:13px;font-weight:500;color:var(--sub)}.fcard h3 em{font:600 11.5px/1 inherit;font-style:normal;padding:4px 7px;border-radius:6px;background:var(--line);color:var(--sub)}.fcard h3 em.nw{background:var(--acc);color:var(--bg)}
.meta{font-size:12.5px;line-height:1.55;color:var(--sub);margin:5px 0 12px}
.spec{display:grid;grid-template-columns:repeat(3,1fr);gap:12px}.spec.c1{grid-template-columns:minmax(0,520px)}
.spec .w{background:#F4F3EF;color:#141414;padding:16px 16px 14px;border-radius:3px;--k:1}
.spec i{display:block;font:600 11.5px "sp0-1";font-style:normal;color:#8a5a34;margin-bottom:8px}
.spec .brand{display:block;font-weight:inherit;font-size:calc(19px*var(--k));line-height:1.3;margin-bottom:10px;padding-bottom:9px;border-bottom:1px solid #d8d4cb}
.spec h4{margin:0 0 8px;font-weight:inherit;font-size:calc(30px*var(--k));line-height:1.15;letter-spacing:-.03em}
.spec p{margin:0;font-size:calc(13.5px*var(--k));line-height:1.8;letter-spacing:-.02em}
.fps{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,460px),1fr));gap:18px 24px}
.fp b{display:block;font-size:14px;margin-bottom:6px}.fp>div{display:grid;grid-template-columns:1fr 1fr;gap:8px}
@media(max-width:760px){.spec{grid-template-columns:1fr}}
'''
html = f'''<!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>여행 한 권 글꼴 열 개와 쪽 틀</title>
<style>{face}{CSS}</style>
<div class="band"><h1>글꼴 열 개, 테마별 처음 6쪽, 쪽 틀 전부</h1>
<p class="lead">2차 시안이에요. 쪽 그림은 모두 앱의 책 그리는 코드로 그렸고 앱 파일은 건드리지 않았어요. 테마의 글꼴 · 여백 · 색은 지금 그대로예요.</p>
<ul><li><b>글꼴</b> — 수트와 본명조를 빼고, 남긴 넷에 성격이 다른 여섯을 더했어요. 열 개 모두 SIL OFL(상업 이용 · 수정 · 앱에 넣기 가능). 여기서 여섯쯤 골라 주세요.</li>
<li><b>쪽 틀</b> — 아홉 장 「그날 모음」 다섯 개를 뺐어요. 새 틀은 25개.</li>
<li><b>테마마다</b> 처음 6쪽(표지 + 5쪽)과, 그 테마의 쪽 틀 전부(지도 쪽 셋은 사진이 아니라 다닌 길로 그리는 쪽이라 뺐어요).</li></ul></div>
<div class="band" id="fonts"><p class="part">1 · 글꼴 열 개</p><h2>「여행 한 권」, 제목, 본문 — 실제 파일, 책에 찍히는 크기</h2>
<p class="why">제목 30px · 본문 13.5px는 폰에서 책 한 쪽을 볼 때의 크기예요. 굵기가 여럿인 글꼴은 세 칸, 하나뿐인 글꼴은 한 칸이에요(굵기 단계가 안 먹어요).</p>{cards}</div>
<div class="band" id="fontpages"><h2>책에 얹으면 — 여백의 책 표지와 본문</h2>
<p class="why">다듬기에서 글꼴을 고르면 지금처럼 책의 모든 글이 그 글꼴로 바뀌어요. 같은 두 쪽을 열 글꼴로 그렸어요.</p><div class="fps">{fontpages}</div></div>
{themes}
</html>'''
(H / "index.html").write_text(html, encoding="utf-8")
print(len(specs), "specs;", {t: len(CAT[t]) for t in ORDER}, "index", len(html) // 1024, "KB")
