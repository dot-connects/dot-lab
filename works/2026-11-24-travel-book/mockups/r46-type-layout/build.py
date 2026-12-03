"""r46: writes specs.json (for shot.py) and index.html. Run: python build.py && python shot.py && python shot_index.py
(1) nine fonts: the 글자 step with a 3x3 picker + specimens, (2) per theme the page layouts that stay, (3) per theme a
five-page preview (cover + 4) from those layouts. 함렛 -> 마루부리 in a / mag / diary, the album's pen -> 개구 (next/pmaru.css, palbum.css)."""
import json, pathlib
from common import catalogue, BODY, FIX
H = pathlib.Path(__file__).parent
ORDER = ["photo", "b", "mag", "a", "album", "diary"]
NAMES = {"photo": "사진만", "b": "기록 카드", "mag": "잡지", "a": "여백의 책", "album": "앨범", "diary": "일기"}
MODS = {"photo": ["lay"], "b": ["lay"], "mag": ["lay", "pmaru"], "a": ["lay", "pmaru"], "album": ["lay", "palbum"], "diary": ["lay", "pmaru"]}
P = lambda layout, ids="", **text: {"layout": layout, "ids": ids.split(), "text": text}

# layouts no new book may choose (operator 12-03: too many photos on a page). Their CSS / templates / json entries stay.
RETIRE = {"photo": "six last ix12 ix20", "b": "e-specimen trio", "mag": "", "a": "grid6 pair", "album": "", "diary": "bleed grid4 seq-hero"}
RETIRED = {f"{t}/{x}" for t, v in RETIRE.items() for x in v.split()}
# the new layouts that stay (r45 had 25; the operator took 12 out)
NEW = {
    "a/hero5": ("LPPPP", {"cap": 40}, "가로 1 + 작은 4"), "a/step2": ("PL", {"cap": 30}, "세로 1 + 가로 1"), "a/mix4": ("PLLL", {"cap": 40}, "세로 1 + 가로 3"), "a/hero6": ("APPSSS", {"cap": 40}, "큰 1 + 옆 2 + 아래 3"),
    "photo/op3": ("LSS", {"day": 16}, "날 여는 쪽 3장"), "photo/mix4": ("LPLL", {}, "가로 1 + 세로 1 + 가로 2"),
    "b/e-five": ("LSSSS", {"no": 2, "place": 12, "meta": 28, "cap": 40}, "머리 + 가로 1 + 작은 4"), "b/e-scene": ("PLL", {"no": 2, "place": 10, "meta": 28, "memo": 64, "cap": 30}, "세로 1 + 머리 + 가로 2"),
    "b/e-hero6": ("APPSSS", {"place": 10, "cap": 30}, "큰 1 + 옆 2 + 아래 3"),
    "mag/pinwheel": ("LPPL", {"cap": 30, "body": 110}, "엇갈린 4 + 짧은 기사"), "mag/step2": ("PL", {"cap": 36}, "세로 1 + 가로 1"),
    "album/five": ("PSSLL", {"memo": 44}, "세로 1 + 정사각 2 + 가로 2"), "album/tall-wide": ("PL", {"memo": 24}, "세로 1 + 가로 1"),
}

# ---------------- (3) cover + 4 pages, only from layouts that stay ----------------
PREVIEW = {
    "photo": [P("photo/c1", "s07", title="산과 바다", period="2026. 6. 12 – 6. 14"), P("photo/op3", "s03 s04 s05", day="구시가, 6월 12일"), P("photo/mix4", "s02 s08 s10 s06"), P("photo/top2", "s01 s06 s09")],
    "b": [P("b/c-window", "s07", title="산과 바다", period="2026년 6월 12일 – 14일", count="장소 아홉 곳, 사진 예순 장"),
          P("b/op-times", "s03", dayline="첫째 날", day="6월 12일 금요일", times="14:10  구시가 골목\n18:20  야시장\n19:40  저녁 거리\n22:30  숙소 가는 길"),
          P("b/e-five", "s05 s04 s03 s08 s09", no="01", place="구시가", meta="6월 12일 · 오후 2시 – 밤 10시", cap="골목, 야시장, 저녁 거리, 숙소 가는 길"),
          P("b/e-scene", "s07 s02 s10", no="04", place="전망 바위", meta="능선 · 6월 13일 오후 4시 10분", memo="올라가는 데 한 시간 사십 분. 물은 중간에 다 마셨다.", cap="해 질 때까지 바위에 앉아 있었다")],
    "mag": [P("mag/c-mast", "s07", mast="TRAVEL", period="6. 12 – 6. 14", title="산과 바다", lines="구시가에서 하루\n산에서 하루\n섬에서 반나절"),
            P("mag/op-half", "s05", credit="6월 12일, 구시가", title="구시가에서 하루", deck="두 시에 도착해서 밤 열 시까지 걸었습니다.", body="평일이라 골목에는 사람이 거의 없었습니다. 가게는 절반쯤 문을 닫았습니다."),
            P("mag/pinwheel", "s04 s08 s07 s03", cap="6월 12일, 야시장과 골목", body="꼬치는 뭘 골라도 다섯 개에 만 원이었습니다. 우리는 서서 먹고 세 번을 더 사 먹었습니다.\n\n숙소까지는 걸어서 이십 분이 걸렸습니다."),
            P("mag/mosaic", "s02 s06 s10", cap="6월 13일, 능선. 전망 바위까지 한 시간 사십 분.")],
    "a": [P("a/c-band", "s07", title="산과 바다", period="2026년 6월 12일 – 14일"), P("a/op-bleed", "s03", dayline="첫째 날", day="6월 12일 금요일, 구시가로"),
          P("a/hero5", "s05 s04 s03 s08 s09", cap="구시가에서 하루. 두 시에 도착해서 밤 열 시까지."), P("a/plate-text", "s02", cap="둘째 날 · 능선", body=BODY[1])],
    "album": [P("album/cover-board", "s07", title="산과 바다", period="2026. 6. 12 – 6. 14", memo="둘이서, 버스로"), P("album/day-road", "s03 s04", dayline="첫날 · 구시가", stamp="'26 6 12", memo="도착하자마자 시장부터"),
              P("album/five", "s08 s04 s03 s05 s09", memo="구시가 한 바퀴. 꼬치 다섯 개에 만 원, 세 번 사 먹음"), P("album/tall-wide", "s07 s02", memo="전망 바위까지 한 시간 사십 분")],
    "diary": [P("diary/c-window", "s07", title="산과 바다 일기", period="2026년 6월 12일 – 14일"),
              P("diary/op-photo", "s03", date="6월 12일 금요일", place="구시가, 야시장", body="두 시에 구시가에 도착했다. 평일이라 그런지 골목에 사람이 거의 없었다. 지도는 한 번 펴 보고 접었다."),
              P("diary/lead3", "s05 s04 s08", body="저녁은 야시장에서 먹었다. 꼬치 다섯 개에 만 원, 세 번 사 먹었다."),
              P("diary/text-photo", "s02", body="이튿날은 능선에 올랐다. 전망 바위까지 한 시간 사십 분이 걸렸고 물은 중간에 다 마셨다.\n\n해가 넘어갈 때까지 바위에 앉아 있다가 헤드랜턴을 켜고 내려왔다.")],
}
ALBUM_PEN = [P("album/satellite", "s02 s08 s04", memo="능선에서 노을 보고 내려와서 야시장. 꼬치 진짜 맛있었음"), P("album/note", "s01", dayline="둘째 날 밤", body="섬에서 나오는 배를 놓칠 뻔했다. 아이스크림 줄이 그렇게 길 줄 몰랐다. 셋이 뛰어서 겨우 탔다.")]

# the fifth page (operator 12-03: cover + 4, like the app's theme-picker sample in theme_preview.dart)
PREVIEW["photo"].append(P("photo/n2", "s05 s08"))
PREVIEW["b"].append(P("b/e-hero6", "s01 s06 s10 s09 s02 s03", place="모래섬", cap="배로 십오 분. 물이 차서 발만 담갔다"))
PREVIEW["mag"].append(P("mag/quote", "s01", quote="여기서 보는 게 제일 좋아요", who="민박집 주인, 6월 14일"))
PREVIEW["a"].append(P("a/step2", "s08 s05", cap="숙소까지 걸어서 이십 분"))
PREVIEW["album"].append(P("album/satellite", "s01 s06 s09", memo="섬에서 반나절. 물이 차서 발만 담갔다"))
PREVIEW["diary"].append(P("diary/notes", "s09", w1="아침", b1="여덟 시에 빵집이 열어서 빵을 사 들고 언덕길로 갔다.", w2="저녁", b2="내려와서 야시장에 갔다. 꼬치 다섯 개에 만 원."))

# ---------------- (1) fonts ----------------
G = "google/fonts ofl/"
FONTS = [  # label, css family, kind, licence, [(step, weight, file)], size
    ("프리텐다드", "Pretendard", "고딕 · 기본", "SIL OFL 1.1 (orioncactus/pretendard LICENSE)", [("가늘게", 300, "Pretendard-var"), ("보통", 400, "Pretendard-var"), ("굵게", 600, "Pretendard-var")], "가변 100–900 · 426 KB"),
    ("마루부리", "MaruBuri", "명조 · 부드러움", "SIL OFL 1.1 (hangeul.naver.com/font)", [("가늘게", 300, "MaruBuri-Light"), ("보통", 400, "MaruBuri-Regular"), ("굵게", 600, "MaruBuri-SemiBold")], "4개 681 KB · 일기 · 잡지 · 여백의 책 본문"),
    ("개구", "Gaegu", "손글씨 · 또박또박", "SIL OFL 1.1 (" + G + "gaegu)", [("가늘게", 300, "Gaegu-Light"), ("보통", 400, "Gaegu-Regular"), ("굵게", 700, "Gaegu-Bold")], "3개 491 KB · 앨범 펜 메모"),
    ("디필레이아", "Diphylleia", "제목용 명조 · 가늘고 또렷", "SIL OFL 1.1 (" + G + "diphylleia)", [("한 가지", 400, "Diphylleia-Regular")], "1개 197 KB"),
    ("나눔스퀘어 네오", "NanumSquare Neo", "고딕 · 네모 반듯", "네이버 나눔 글꼴 라이선스 = SIL OFL 1.1 (hangeul.naver.com/font, 전용 문서는 zip 에 없음)", [("가늘게", 300, "NanumSquareNeo-aLt"), ("보통", 400, "NanumSquareNeo-bRg"), ("굵게", 700, "NanumSquareNeo-cBd")], "4개 447 KB"),
    ("라인 시드", "LINE Seed KR", "고딕 · 둥글고 기하학적", "SIL OFL 1.1 (github.com/line/seed OFL.txt, 파일은 seed.line.me)", [("가늘게", 300, "LINESeedKR-Th"), ("보통", 400, "LINESeedKR-Rg"), ("굵게", 700, "LINESeedKR-Bd")], "3개 411 KB"),
    ("해바라기", "Sunflower", "좁은 제목용 · 포스터", "SIL OFL 1.1 (" + G + "sunflower)", [("가늘게", 300, "Sunflower-Light"), ("보통", 500, "Sunflower-Medium"), ("굵게", 700, "Sunflower-Bold")], "3개 160 KB"),
    ("오르빗", "Orbit", "타자기풍 · 고른 획", "SIL OFL 1.1 (" + G + "orbit)", [("한 가지", 400, "Orbit-Regular")], "1개 106 KB"),
    ("연성", "Yeon Sung", "붓펜 · 가벼운 붓글씨", "SIL OFL 1.1 (" + G + "yeonsung)", [("한 가지", 400, "YeonSung-Regular")], "1개 313 KB"),
]
BIG = ("Gaegu", "Yeon Sung")
SPBODY = "두 시에 구시가에 도착했다. 평일이라 그런지 골목에 사람이 거의 없었다. 지도는 한 번 펴 보고 접었다. 저녁은 야시장에서 먹었다. 꼬치 다섯 개에 만 원, 세 번 사 먹었다."
face, cards = "", ""
for n, (label, fam, kind, lic, ws, size) in enumerate(FONTS):
    cols = ""
    for i, (wn, w, f) in enumerate(ws):
        face += f'@font-face{{font-family:"sp{n}-{i}";font-weight:100 900;src:url(fonts/{f}.woff2)}}\n'
        cols += f'<div class="w" style="font-family:sp{n}-{i};font-weight:{w};--k:{1.25 if fam in BIG else 1}"><i>{wn}</i><b class="brand">여행 한 권</b><h4>산과 바다</h4><p>{SPBODY}</p></div>'
    cards += f'<article class="fcard"><h3>{n + 1}. {label}<small>{kind}</small></h3><p class="meta">{lic}<br>{size}</p><div class="spec c{len(ws)}">{cols}</div></article>'

# ---------------- specs ----------------
specs, CAT = [], {}
for t in ORDER:
    specs.append({"name": f"pre-{t}", "theme": t, "mods": MODS[t], "pages": PREVIEW[t]})
    lays, pages = catalogue(t, NEW, RETIRED); CAT[t] = lays
    specs.append({"name": f"cat-{t}", "theme": t, "mods": MODS[t], "pages": pages})
for k, m in (("now", []), ("gaegu", ["palbum"]), ("ys", ["palbum-ys"])): specs.append({"name": f"pen-{k}", "theme": "album", "mods": m, "pages": ALBUM_PEN})
STEP = [P("a/plate-text", "s02", cap="둘째 날 · 능선", body=BODY[1])]
specs.append({"name": "step-base", "theme": "a", "mods": ["pmaru"], "pages": STEP})
specs.append({"name": "step-diph", "theme": "a", "mods": [], "font": "Diphylleia", "pages": STEP})
(H / "specs.json").write_text(json.dumps(specs, ensure_ascii=False), encoding="utf-8")
(H / "new-layouts.json").write_text(json.dumps([{"id": i, "kind": "chapter" if i == "photo/op3" else "photo", "slots": list(s), "texts": x, "what": w} for i, (s, x, w) in NEW.items()], ensure_ascii=False, indent=1), encoding="utf-8")
(H / "retired.json").write_text(json.dumps(sorted(RETIRED), indent=1), encoding="utf-8")

# ---------------- the 글자 step: 3 x 3 ----------------
STEPS = ["표지", "색", "글자", "문구", "사진", "확인"]
ICON = {"x": "M6 6l12 12M18 6L6 18", "l": "M14.5 6l-6 6 6 6", "r": "M9.5 6l6 6-6 6"}
ic = lambda k, s=22: f'<svg width="{s}" height="{s}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="{ICON[k]}"/></svg>'


def phone(img, sel, wt, cap):
    tabs = "".join(f'<span class="{"on" if j == 2 else "dn" if j < 2 else ""}">{s}</span>' for j, s in enumerate(STEPS))
    cells = "".join(f'<span class="{"on" if i == sel else ""}" style="font-family:sp{i}-{min(1, len(f[4]) - 1)};font-weight:{f[4][min(1, len(f[4]) - 1)][1]};font-size:{20 if f[1] in BIG else 16.5}px">여행 한 권</span>' for i, f in enumerate(FONTS))
    one = sel is not None and len(FONTS[sel][4]) == 1
    fam = f"sp{sel}-" if sel is not None else "sp0-"
    seg = "".join(f'<span class="{"on" if i == wt and not one else ""}"><b style="font-family:{fam}{0 if one else i};font-weight:{w}">가</b>{n}</span>' for i, (w, n) in enumerate([(300, "가늘게"), (400, "보통"), (650, "굵게")]))
    rt = '<span class="rt on">테마 기본</span>' if sel is None else '<span class="rt btn">테마 기본으로</span>'
    return f'''<div class="shot"><div class="phone">
<div class="sb"><span>9:41</span><i></i></div>
<div class="tb"><div class="x">{ic("x")}</div><div class="t">다듬기</div><div class="sv">바로 저장</div></div>
<div class="steps">{tabs}</div>
<div class="pv"><img src="img/{img}.jpg" alt=""><div class="nv l">{ic("l")}</div><div class="nv r">{ic("r")}</div><div class="pc">3쪽 / 28</div></div>
<div class="pn"><div class="lb">글꼴{rt}</div><div class="g9">{cells}</div>
<div class="rw{" off" if one else ""}"><label>굵기</label><div class="seg">{seg}</div></div>
<div class="rw"><label>크기</label><div class="sld"><b style="font-size:13px">가</b><div class="trk"><u style="left:0" class="f"></u><u style="left:100%"></u><s></s></div><b style="font-size:23px">가</b></div></div></div>
<div class="bb"><div class="bk2">이전</div><div class="nx">다음<small>문구</small></div></div></div><p class="cap">{cap}</p></div>'''


phones = (phone("step-base-0", None, 1, "<b>아무것도 안 고름 = 테마 기본</b>글꼴 아홉을 3×3으로, 칸마다 「여행 한 권」을 그 글꼴로 써요. 이름은 없어요. 아무 칸도 안 고르면 테마가 정한 짝(여백의 책은 큰 제목 프리텐다드 + 글 마루부리)이에요.")
          + phone("step-diph-0", 3, 1, "<b>한 칸을 고름</b>책의 모든 글이 그 글꼴로 바뀌어요. 고른 칸을 다시 누르거나 「테마 기본으로」를 누르면 돌아가요. 굵기가 하나인 글꼴(디필레이아 · 오르빗 · 연성)은 굵기 줄이 흐려져요."))

# ---------------- index.html ----------------
fig = lambda src, cap, new=False: f'<figure class="{"nw" if new else ""}"><img src="img/{src}.jpg" alt="{cap}" loading="lazy" width="900" height="1200"><figcaption>{cap}</figcaption></figure>'
themes = ""
for t in ORDER:
    pre = "".join(fig(f"pre-{t}-{i}", f'{i + 1}쪽 · {p["layout"].split("/")[1]}' + (" · 새 틀" if p["layout"] in NEW else ""), p["layout"] in NEW) for i, p in enumerate(PREVIEW[t]))
    cat = "".join(fig(f"cat-{t}-{i}", f'{lid.split("/")[1]} · {" ".join(s) or "사진 없음"}', new) for i, (lid, s, x, kind, new) in enumerate(CAT[t]))
    gone = " · ".join(x for x in RETIRE[t].split()) or "없음"
    mx = max(len(s) for lid, s, x, kind, new in CAT[t] if "/seq-" not in lid)
    themes += (f'<section class="band" id="pre-{t}"><p class="part">{NAMES[t]}</p><h2>미리 보기 5쪽</h2><div class="strip">{pre}</div></section>'
               f'<section class="band" id="cat-{t}"><h2>{NAMES[t]} · 남는 쪽 틀 {len(CAT[t])}개 <small>(새 틀은 갈색 이름 · 한 쪽 최대 {mx}장 · 새 책에서 빠지는 기존 틀: {gone})</small></h2><div class="grid">{cat}</div></section>')
pen = "".join(f'<div class="fp"><b>{n}</b><div>{fig(f"pen-{k}-0", "사진 옆 메모")}{fig(f"pen-{k}-1", "글 쪽")}</div></div>' for k, n in (("now", "지금 · 나눔손글씨 펜"), ("gaegu", "제안 · 개구 굵게"), ("ys", "다른 안 · 연성")))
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
.fcard h3{margin:0;font-size:19px;line-height:1.3;display:flex;flex-wrap:wrap;align-items:baseline;gap:4px 10px}.fcard h3 small{font-size:13px;font-weight:500;color:var(--sub)}
.meta{font-size:12.5px;line-height:1.55;color:var(--sub);margin:5px 0 12px}
.spec{display:grid;grid-template-columns:repeat(3,1fr);gap:12px}.spec.c1{grid-template-columns:minmax(0,520px)}
.spec .w{background:#F4F3EF;color:#141414;padding:16px 16px 14px;border-radius:3px;--k:1}
.spec i{display:block;font:600 11.5px "sp0-1";font-style:normal;color:#8a5a34;margin-bottom:8px}
.spec .brand{display:block;font-weight:inherit;font-size:calc(19px*var(--k));line-height:1.3;margin-bottom:10px;padding-bottom:9px;border-bottom:1px solid #d8d4cb}
.spec h4{margin:0 0 8px;font-weight:inherit;font-size:calc(30px*var(--k));line-height:1.15;letter-spacing:-.03em}
.spec p{margin:0;font-size:calc(13.5px*var(--k));line-height:1.8;letter-spacing:-.02em}
.fps{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,420px),1fr));gap:18px 24px}
.fp b{display:block;font-size:14px;margin-bottom:6px}.fp>div{display:grid;grid-template-columns:1fr 1fr;gap:8px}
@media(max-width:760px){.spec{grid-template-columns:1fr}}
.phones{display:flex;gap:28px;overflow-x:auto;padding-bottom:10px}
.shot{flex:none;width:412px}.shot .cap{font-size:14px;line-height:1.6;color:var(--sub);margin:12px 0 0}.shot .cap b{display:block;color:var(--ink);font-size:15.5px}
.phone{--paper:#F4EFE7;--pink:#2B2621;--ink3:#655C51;--tonal:#E9E1D4;--hair:#E0D8CB;--pcard:#F9F5EE;--edge:rgba(90,70,48,.14);position:relative;width:412px;height:915px;overflow:hidden;background:var(--paper);color:var(--pink);border-radius:30px;
 box-shadow:0 0 0 1px rgba(60,40,20,.10),0 18px 40px -22px rgba(60,40,20,.45);font-family:"sp0-1",sans-serif;line-height:1.3}
.sb{height:30px;display:flex;align-items:center;justify-content:space-between;padding:0 22px 0 26px;font:600 13px "sp0-1"}
.sb i{display:block;width:16px;height:9px;border:1.5px solid var(--pink);border-radius:2px}
.tb{height:44px;display:flex;align-items:center;padding:0 16px 0 2px}.tb .x{width:48px;height:44px;display:grid;place-items:center}
.tb .t{flex:1;font-size:16px;font-weight:700;letter-spacing:-.2px}.tb .sv{height:32px;padding:0 13px;border-radius:16px;border:1px solid #B5AA99;font-size:13px;font-weight:600;display:flex;align-items:center}
.steps{display:flex;padding:0 10px;height:38px;border-bottom:1px solid var(--hair)}
.steps span{flex:1;display:grid;place-items:center;font-size:14px;color:var(--ink3);position:relative;font-weight:500;padding-bottom:2px}
.steps .dn{color:var(--pink)}.steps .on{color:var(--pink);font-weight:800}
.steps .on::after{content:"";position:absolute;left:50%;bottom:-1px;width:30px;margin-left:-15px;height:3px;border-radius:2px 2px 0 0;background:var(--pink)}
.pv{position:relative;height:404px;background:#DDD3C4;display:grid;place-items:center}
.pv img{height:376px;width:282px;display:block;box-shadow:0 1px 6px rgba(60,40,20,.18)}
.nv{position:absolute;top:50%;width:36px;height:36px;margin-top:-18px;border-radius:18px;background:rgba(249,245,238,.92);display:grid;place-items:center;box-shadow:0 1px 3px rgba(60,40,20,.2)}
.nv.l{left:4px}.nv.r{right:4px}
.pc{position:absolute;bottom:-11px;left:50%;transform:translateX(-50%);padding:4px 11px;border-radius:12px;background:rgba(43,38,33,.84);color:#fff;font:500 12px "sp0-1";white-space:nowrap}
.pn{padding:18px 20px 0}
.lb{font-size:13px;font-weight:700;display:flex;align-items:center;margin:0 0 8px;height:22px}.lb .rt{margin-left:auto;font-weight:600;color:var(--ink3);font-size:12.5px}
.lb .rt.btn{height:26px;padding:0 10px;border-radius:13px;background:var(--tonal);color:var(--pink);display:flex;align-items:center}
.g9{display:grid;grid-template-columns:repeat(3,1fr);gap:6px}
.g9 span{height:48px;border-radius:12px;background:var(--pcard);border:.8px solid var(--edge);display:grid;place-items:center;white-space:nowrap;overflow:hidden}
.g9 span.on{background:var(--pink);color:var(--paper);border-color:var(--pink)}
.rw{display:flex;align-items:center;gap:14px;margin-top:10px}.rw label{flex:none;width:30px;font-size:13px;font-weight:700}
.seg{flex:1;display:flex;height:44px;padding:3px;border-radius:14px;background:var(--tonal);gap:3px}
.seg span{flex:1;border-radius:11px;display:flex;align-items:center;justify-content:center;gap:7px;font-size:13.5px;font-weight:600}
.seg span b{font-size:18px;line-height:1}.seg span.on{background:var(--pink);color:var(--paper)}
.rw.off{opacity:.4}
.sld{flex:1;display:flex;align-items:center;gap:14px;height:40px}.sld>b{font-weight:500;line-height:1;width:24px;text-align:center}
.trk{flex:1;height:4px;border-radius:2px;background:#D5CBBB;position:relative}
.trk::before{content:"";position:absolute;left:0;top:0;bottom:0;width:50%;border-radius:2px;background:var(--pink)}
.trk u{position:absolute;top:-3px;width:10px;height:10px;border-radius:5px;background:#D5CBBB;margin-left:-5px}.trk u.f{background:var(--pink)}
.trk s{position:absolute;left:50%;top:-12px;width:28px;height:28px;margin-left:-14px;border-radius:14px;background:var(--pink);box-shadow:0 0 0 3px var(--paper),0 2px 5px rgba(40,25,10,.3)}
.bb{position:absolute;left:0;right:0;bottom:0;height:80px;padding:10px 20px 18px;display:flex;gap:8px;background:var(--paper)}
.bb .bk2{width:80px;height:52px;border-radius:26px;background:var(--tonal);display:grid;place-items:center;font-size:15px;font-weight:600}
.bb .nx{flex:1;height:52px;border-radius:26px;background:var(--pink);color:var(--paper);display:flex;align-items:center;justify-content:center;gap:7px;font-size:16px;font-weight:700}
.bb .nx small{font-size:13.5px;font-weight:500;color:#D6CDC0}.bb .nx small::before{content:"·";margin-right:7px}
@media(max-width:480px){.shot{zoom:.8}}
'''
html = f'''<!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>여행 한 권 글꼴 아홉과 남는 쪽 틀</title>
<style>{face}{CSS}</style>
<div class="band"><h1>글꼴 아홉, 남는 쪽 틀, 테마별 5쪽</h1>
<p class="lead">3차 시안이에요. 쪽 그림은 모두 앱의 책 그리는 코드로 그렸고 앱 파일은 건드리지 않았어요.</p>
<ul><li><b>글꼴</b> — 나눔손글씨 펜을 빼고 아홉. 「글자」 단계의 글꼴 고르기는 3×3.</li>
<li><b>테마 글꼴</b> — 함렛을 쓰던 곳(일기 · 잡지 · 여백의 책)은 마루부리로. 앨범의 펜 메모는 개구로(아래 비교).</li>
<li><b>쪽 틀</b> — 한 쪽에 사진이 많다고 하신 틀을 뺐어요. 새 틀은 13개가 남고, 기존 틀 11개는 새 책에서만 안 쓰여요(이미 만든 책은 그대로 열려요).</li></ul></div>
<div class="band" id="step"><p class="part">1 · 글꼴 아홉</p><h2>「글자」 단계 — 3×3</h2>
<p class="why">칸이 아홉이라 「테마 기본」 칸은 따로 없어요. 아무 칸도 안 고른 상태가 테마 기본이에요.</p><div class="phones">{phones}</div></div>
<div class="band" id="fonts"><h2>견본 — 실제 파일, 책에 찍히는 크기</h2>{cards}</div>
<div class="band" id="pen"><h2>앨범의 펜 메모</h2>
<p class="why">나눔손글씨 펜이 빠져서 앨범의 메모 글꼴을 바꿔야 해요. 개구를 굵게, 자간을 좁혀 쓰는 것을 제안해요(보통 굵기는 가늘고 벌어져 펜 느낌이 안 났어요). 원래 펜에 더 가까워 보이는 연성도 같이 그렸어요. 아래 앨범 쪽들은 개구로 그렸어요.</p><div class="fps">{pen}</div></div>
{themes}
</html>'''
(H / "index.html").write_text(html, encoding="utf-8")
print(len(specs), "specs;", {t: len(CAT[t]) for t in ORDER}, "index", len(html) // 1024, "KB")
