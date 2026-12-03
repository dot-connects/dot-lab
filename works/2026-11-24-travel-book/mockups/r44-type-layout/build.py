"""r44: writes specs.json (for shot.py) and index.html. Run: python build.py && python shot.py && python shot_index.py"""
import json, pathlib
from pages import TYPE, PAIR, LAYOUTS, NAMES
H = pathlib.Path(__file__).parent
ORDER = ["photo", "b", "mag", "a", "album", "diary"]
WMOD = {"album": "palbum"}  # the weight steps need SUIT as one variable file (today: four fixed files, nothing under 400 or over 800)

# ---------------- specs ----------------
specs = []
for t in ORDER:
    m = [PAIR[t]] if PAIR[t] else []
    wm = m or ([WMOD[t]] if t in WMOD else [])
    specs.append({"name": f"type-{t}-now", "theme": t, "pages": TYPE[t]})
    if m: specs.append({"name": f"type-{t}-new", "theme": t, "mods": m, "pages": TYPE[t]})
    specs.append({"name": f"type-{t}-thin", "theme": t, "mods": wm, "weight": -1, "pages": TYPE[t]})
    specs.append({"name": f"type-{t}-bold", "theme": t, "mods": wm, "weight": 1, "pages": TYPE[t]})
    specs.append({"name": f"lay-{t}", "theme": t, "mods": ["lay"] + m, "pages": LAYOUTS[t]})
for k, w in (("thin", -1), ("norm", 0), ("bold", 1)):
    specs.append({"name": f"step-{k}", "theme": "a", "mods": [], "font": "MaruBuri", "weight": w, "pages": [TYPE["a"][1]]})
specs.append({"name": "step-wait", "theme": "a", "mods": ["pa"], "pages": [TYPE["a"][1]]})  # the picked pen has not arrived: the theme's own font stays
(H / "specs.json").write_text(json.dumps(specs, ensure_ascii=False), encoding="utf-8")

# ---------------- (a) fonts ----------------
# name, css family, kind, licence, weights, download, the three steps as (body, title) weights, where it is the default
FONTS = [
    ("프리텐다드", "sp-pre", "고딕", "SIL OFL 1.1", "가변 100–900", "앱에 들어 있음 · 426 KB (지금 1,132 KB TTF)", [(300, 700), (400, 800), (550, 900)], "사진만 · 기록 카드 기본, 잡지 · 여백의 책 제목"),
    ("수트", "sp-suit", "고딕 · 둥근 편", "SIL OFL 1.1", "가변 100–900", "앱에 들어 있음 · 573 KB (지금 4개 651 KB)", [(300, 700), (400, 800), (550, 900)], "앨범 인쇄 글자"),
    ("본명조", "sp-noto", "명조", "SIL OFL 1.1", "가변 200–900", "앱에 넣음 · 679 KB", [(350, 600), (450, 700), (600, 850)], "여백의 책 · 잡지 본문 (지금 함렛)"),
    ("마루부리", "sp-maru", "명조 · 부드러움", "SIL OFL 1.1 (네이버)", "Light · Regular · SemiBold · Bold", "앱에 넣음 · 4개 681 KB", [(300, 600), (400, 700), (600, 700)], "일기 제목 · 본문 (지금 함렛)"),
    ("나눔손글씨 펜", "sp-pen", "손글씨", "SIL OFL 1.1 (네이버)", "한 가지", "내려받음 · 474 KB", [(400, 400)] * 3, "앨범 펜 메모. 굵기 단계는 이 글꼴에서 안 바뀜"),
    ("개구", "sp-gaegu", "손글씨 · 또박또박", "SIL OFL 1.1", "Light · Regular · Bold", "내려받음 · 3개 491 KB", [(300, 400), (400, 700), (700, 700)], "고를 수 있는 손글씨 (굵기 3단)"),
]
BODY = "두 시에 구시가에 도착했다. 평일이라 그런지 골목에 사람이 거의 없었다. 지도는 한 번 펴 보고 접었다. 저녁은 야시장에서 먹었다. 꼬치 다섯 개에 만 원, 세 번 사 먹었다."
STEP = ["가늘게", "보통", "굵게"]


def font_card(name, fam, kind, lic, weights, dl, steps, use):
    big = ";--k:1.3" if fam in ("sp-pen", "sp-gaegu") else ""
    cols = "".join(f'<div class="w"><i>{STEP[i]} <em>본문 {b} · 제목 {t}</em></i><h4 style="font-weight:{t}">산과 바다</h4><p style="font-weight:{b}">{BODY}</p></div>' for i, (b, t) in enumerate(steps))
    return (f'<article class="fcard"><h3><span style="font-family:{fam};font-weight:{steps[1][1]}">{name}</span><small>{kind}</small></h3>'
            f'<p class="meta">{lic} · {weights} · {dl}<br>{use}</p><div class="spec" style="font-family:{fam},serif{big}">{cols}</div></article>')


fonts_html = "".join(font_card(*f) for f in FONTS)

# ---------------- (a) pairing per theme ----------------
PAIRTXT = {
    "photo": ("프리텐다드 800 제목 + 인터 타이트 숫자", "그대로", "글이 표지 제목과 날 줄뿐이라 바꿀 것이 없어요."),
    "b": ("프리텐다드 800 장소 이름 + 400 메모, 숫자 인터 타이트", "그대로", "번호와 장소 이름으로 읽는 도감 같은 쪽이라 고딕 하나가 맞아요."),
    "mag": ("제목 프리텐다드 + 본문 함렛", "제목 프리텐다드 + 본문 본명조", "기사 본문을 잡지에서 실제로 쓰는 명조 쪽으로. 함렛은 획이 굵고 납작해서 화면 글자처럼 보였어요."),
    "a": ("큰 제목 프리텐다드 800 + 캡션 · 글 함렛", "큰 제목 프리텐다드 800 + 캡션 · 글 본명조", "사진집 캡션처럼 가늘고 또렷하게. 큰 제목은 그대로예요."),
    "album": ("수트 + 나눔손글씨 펜", "그대로", "인쇄 글자와 펜 메모의 대비가 이 테마의 전부라 그대로 둬요. 굵기 단계는 인쇄 글자(제목 · 날짜)만 바꾸고 펜 메모는 그대로예요."),
    "diary": ("제목 · 본문 함렛 + 작은 글자 스포카", "제목 · 본문 마루부리 + 작은 글자 스포카", "산문집처럼. 마루부리는 화면에서 읽으라고 만든 명조라 긴 글이 편해요."),
}
fig = lambda src, cap: f'<figure><img src="img/{src}.jpg" alt="{cap}" loading="lazy" width="900" height="1200"><figcaption>{cap}</figcaption></figure>'
pair_html = ""
for t in ORDER:
    now, new, why = PAIRTXT[t]
    wp = 0 if t in ("photo", "album") else 1  # the page that shows the weight steps
    figs = fig(f"type-{t}-now-0", "지금 · 표지") + fig(f"type-{t}-now-1", "지금 · 본문")
    if PAIR[t]: figs += fig(f"type-{t}-new-0", "제안 · 표지") + fig(f"type-{t}-new-1", "제안 · 본문 (굵기 보통)")
    figs += fig(f"type-{t}-thin-{wp}", "굵기 가늘게") + fig(f"type-{t}-bold-{wp}", "굵기 굵게")
    pair_html += (f'<section class="band" id="pair-{t}"><h2>{NAMES[t]}</h2><p class="rec"><b>지금</b> {now}<br><b>제안</b> {new}</p>'
                  f'<p class="why">{why}</p><div class="strip">{figs}</div></section>')

# ---------------- (b) new layouts ----------------
# id -> (what it is, slots, when)
INFO = {
    "a/hero5": ("가로 1 + 작은 4", "L PPPP", "한 장소를 넓게 한 장, 그 안의 것 넷. 「석 장」 쪽의 다섯 장 판"),
    "a/step2": ("세로 1 + 가로 1", "P L", "세로와 가로를 한 쪽에. 가로 한 장으로 한 쪽을 쓰던 자리"),
    "a/tall-side": ("세로 1 + 옆에 작은 가로 2", "P L L", "세로 주인공 + 같은 곳의 다른 두 순간"),
    "a/mix4": ("세로 1 + 가로 3", "P L L L", "한 장면을 네 장으로. 가로가 많은 날"),
    "a/hero6": ("큰 1 + 옆 2 + 아래 3", "A PP SSS", "장소 하나를 통째로. 하루에 한 번"),
    "a/sheet9": ("그날 모음 9", "A×9", "그날 남은 사진을 밀착 인화처럼. 날마다 끝에 한 번"),
    "photo/op3": ("날 여는 쪽 3장", "L SS", "날 여는 쪽에 사진 셋. 아래 종이와 날 줄은 그대로"),
    "photo/mix4": ("가로 1 + 세로 1 + 가로 2", "L P LL", "가로와 세로가 섞인 장면"),
    "photo/five": ("세로 2 + 세로 3", "PP PPP", "사람 · 골목처럼 세로가 많은 장면"),
    "photo/hero6": ("큰 1 + 작은 5", "A PPPPP", "장소 하나를 통째로. 하루에 한 번"),
    "photo/nine": ("그날 모음 9", "A×9", "그날 남은 사진. 날마다 끝에 한 번"),
    "b/e-five": ("머리 + 가로 1 + 작은 4", "L SSSS", "장소 기록 첫 쪽에 디테일 넷까지"),
    "b/e-scene": ("세로 1 + 머리 · 메모 + 가로 2", "P L L", "세로가 대표인 장소 + 가로 두 장"),
    "b/e-list5": ("들른 곳 다섯 줄", "S×5", "한 동네에서 짧게 들른 곳 다섯. 줄마다 사진 · 이름 · 시각 한 줄"),
    "b/e-hero6": ("큰 1 + 옆 2 + 아래 3", "A PP SSS", "한 장소의 여섯 장을 밀착"),
    "b/e-sheet9": ("머리 + 그날 모음 9", "A×9", "그날 남은 사진. 번호 · 날짜 머리 아래"),
    "mag/pinwheel": ("가로 · 세로 엇갈린 4 + 짧은 기사", "L P P L", "두 장소를 한 지면에. 기사 쪽 대신 쓸 수 있음"),
    "mag/side-notes": ("세로 1 + 옆 단 작은 가로 2", "P L L", "세로 주인공, 옆 단에 작은 사진과 캡션 둘, 아래 리드"),
    "mag/step2": ("세로 1 + 가로 1", "P L", "세로와 가로를 계단처럼"),
    "mag/hero5": ("가로 1 + 세로 4", "L PPPP", "장소 한 컷 + 그 안의 넷"),
    "mag/index9": ("머리말 + 그날 모음 9", "A×9", "꼭지 끝에 남은 사진"),
    "album/five": ("세로 1 + 정사각 2 + 가로 2", "P SS LL", "인화 다섯 장을 한 대지에"),
    "album/tall-wide": ("세로 1 + 가로 1", "P L", "세로 인화 아래로 가로 인화가 살짝 기울어 걸침"),
    "album/pocket6": ("가로 6", "L×6", "포켓 앨범처럼 가로 인화 여섯 장 + 아래 메모"),
    "album/day9": ("그날 모음 9", "A×9", "작은 정사각 인화 아홉 장. 날마다 끝에 한 번"),
    "diary/margin3": ("일기 + 바깥 여백 사진 3", "S S S", "글이 주인공, 사진은 옆에 작게 셋"),
    "diary/hero5": ("가로 1 + 작은 4 + 일기", "L SSSS", "사진이 많은 장면 + 짧은 일기"),
    "diary/side2": ("세로 1 + 가로 1 + 메모", "P L", "세로 사진 옆 짧은 메모, 아래 가로 한 장"),
    "diary/row4": ("작은 세로 4 + 일기", "PPPP", "사진 넷을 한 줄로 놓고 그 아래 일기"),
    "diary/sheet6": ("그날 모음 6 + 짧은 일기", "A×6", "그날 남은 사진 여섯 + 「그리고」로 시작하는 두세 줄"),
}
lay_html = ""
for t in ORDER:
    figs = "".join(fig(f"lay-{t}-{i}", f'{p["layout"]} · {INFO[p["layout"]][0]}') for i, p in enumerate(LAYOUTS[t]))
    rows = "".join(f'<tr><td><code>{p["layout"]}</code></td><td>{INFO[p["layout"]][1]}</td><td>{INFO[p["layout"]][2]}</td></tr>' for p in LAYOUTS[t])
    lay_html += (f'<section class="band" id="lay-{t}"><h2>{NAMES[t]}</h2><div class="strip">{figs}</div>'
                 f'<div class="tw"><table><tr><th>틀</th><th>칸</th><th>언제</th></tr>{rows}</table></div></section>')

# ---------------- (c) the 글자 step ----------------
STEPS = ["표지", "색", "글자", "문구", "사진", "확인"]
PICK = [("테마 기본", "sp-pre", 500), ("프리텐다드", "sp-pre", 400), ("수트", "sp-suit", 400), ("본명조", "sp-noto", 450), ("마루부리", "sp-maru", 400), ("나눔펜", "sp-pen", 400), ("개구", "sp-gaegu", 400)]
ICON = {"x": "M6 6l12 12M18 6L6 18", "l": "M14.5 6l-6 6 6 6", "r": "M9.5 6l6 6-6 6"}
ic = lambda k, s=22: f'<svg width="{s}" height="{s}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="{ICON[k]}"/></svg>'


def phone(img, sel, wt, cap, one=False, wait=False):
    tabs = "".join(f'<span class="{"on" if j == 2 else "dn" if j < 2 else ""}">{s}</span>' for j, s in enumerate(STEPS))
    rail = "".join(f'<span class="{"on" if i == sel else ""}" style="font-family:{f};font-weight:{w};font-size:{21 if f in ("sp-pen", "sp-gaegu") else 17}px">여행 한 권{"<em>기본</em>" if i == 0 else ""}</span>' for i, (n, f, w) in enumerate(PICK) if abs(i - sel) <= 1 or i == sel + 2 or i == sel - 2)
    fam = PICK[sel][1]
    ws = [(300, "가늘게"), (400, "보통"), (600, "굵게")]
    seg = "".join(f'<span class="{"on" if i == wt and not one else ""}"><b style="font-family:{fam};font-weight:{w}">가</b>{n}</span>' for i, (w, n) in enumerate(ws))
    note = '<p class="one">이 글꼴은 굵기가 하나예요</p>' if one else ""
    if wait: note = '<p class="one wt">이 글꼴을 받는 중이에요 · 받으면 바로 바뀌어요</p>'
    return f'''<div class="shot"><div class="phone">
<div class="sb"><span>9:41</span><i></i></div>
<div class="tb"><div class="x">{ic("x")}</div><div class="t">다듬기</div><div class="sv">바로 저장</div></div>
<div class="steps">{tabs}</div>
<div class="pv"><img src="img/{img}.jpg" alt=""><div class="nv l">{ic("l")}</div><div class="nv r">{ic("r")}</div><div class="pc">3쪽 / 28</div></div>
<div class="pn"><div class="lb">글꼴<span class="rt">{sel + 1} / {len(PICK)}</span></div><div class="rail">{rail}</div>{note}
<div class="rw{" off" if one else ""}"><label>굵기</label><div class="seg">{seg}</div></div>
<div class="rw"><label>크기</label><div class="sld"><b style="font-size:13px">가</b><div class="trk"><u style="left:0" class="f"></u><u style="left:100%"></u><s></s></div><b style="font-size:23px">가</b></div></div></div>
<div class="bb"><div class="bk2">이전</div><div class="nx">다음<small>문구</small></div></div></div><p class="cap">{cap}</p></div>'''


phones = (phone("step-norm-0", 4, 1, "<b>보통</b>글꼴 띠 아래에 굵기 세 칸을 한 줄로 넣었어요. 글꼴 띠에는 글꼴 이름 대신 「여행 한 권」을 그 글꼴로 써요. 맨 앞 칸만 작게 「기본」.")
          + phone("step-bold-0", 4, 2, "<b>굵게</b>누르면 책 전체의 글이 한 단계 굵어져요(제목도 같이). 쪽은 바로 다시 그려요.")
          + phone("step-thin-0", 4, 0, "<b>가늘게</b>본문은 한 단계 가늘게. 너무 가늘어 안 읽히는 굵기(300 아래)로는 내려가지 않아요.")
          + phone("step-wait-0", 5, 1, "<b>아직 안 받은 글꼴</b>띠의 「여행 한 권」은 앱에 넣어 둔 네 글자짜리 조각 파일로 바로 그려요. 쪽은 파일이 올 때까지 테마 글꼴로 두고 한 줄로 알려요. 굵기가 하나인 글꼴은 굵기 줄이 흐려져요.", one=True, wait=True))

FACE = '''
@font-face{font-family:"sp-pre";font-weight:100 900;src:url(fonts/Pretendard-var.woff2)}
@font-face{font-family:"sp-suit";font-weight:100 900;src:url(fonts/SUIT-var.woff2)}
@font-face{font-family:"sp-noto";font-weight:200 900;src:url(fonts/NotoSerifKR-var.woff2)}
@font-face{font-family:"sp-maru";font-weight:300;src:url(fonts/MaruBuri-Light.woff2)}
@font-face{font-family:"sp-maru";font-weight:400;src:url(fonts/MaruBuri-Regular.woff2)}
@font-face{font-family:"sp-maru";font-weight:600;src:url(fonts/MaruBuri-SemiBold.woff2)}
@font-face{font-family:"sp-maru";font-weight:700;src:url(fonts/MaruBuri-Bold.woff2)}
@font-face{font-family:"sp-gaegu";font-weight:300;src:url(fonts/Gaegu-Light.woff2)}
@font-face{font-family:"sp-gaegu";font-weight:400;src:url(fonts/Gaegu-Regular.woff2)}
@font-face{font-family:"sp-gaegu";font-weight:700;src:url(fonts/Gaegu-Bold.woff2)}
@font-face{font-family:"sp-pen";src:url(../../worker/public/fonts/NanumPenScript-Regular.woff2)}
@font-face{font-family:"Inter Tight";font-weight:100 900;src:url(../../app/assets/book/fonts/InterTightwght.ttf)}
'''
CSS = '''
:root{color-scheme:light dark;--bg:light-dark(#f3efe8,#1c1916);--ink:light-dark(#2a2420,#eee8e0);--sub:light-dark(#6b625a,#b3aa9f);--acc:light-dark(#8a5a34,#d9a878);--line:light-dark(#d9d1c5,#3a342e);--card:light-dark(#fbf8f2,#26221e)}
*{box-sizing:border-box;min-width:0}
body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.6 "sp-pre",system-ui,sans-serif;overflow-x:clip;word-break:keep-all}
.band{padding:22px max(5vw,16px);max-width:1500px;margin:0 auto}
h1{font-size:30px;line-height:1.15;margin:0 0 10px}
.part{font-size:13px;font-weight:700;letter-spacing:.08em;color:var(--acc);margin:26px 0 0;padding-top:20px;border-top:2px solid var(--ink)}
.part+h2{border:0;padding-top:2px;font-size:26px}
h2{font-size:22px;margin:0 0 6px;padding-top:14px;border-top:1px solid var(--line)}
.rec{margin:0 0 4px;max-width:66ch}.rec b{display:inline-block;width:2.6em;color:var(--sub);font-weight:600}
.why,.lead{color:var(--sub);margin:0 0 12px;max-width:66ch}
.lead{color:var(--ink)}
ul{margin:0 0 8px;padding-left:20px;max-width:68ch}li{margin-bottom:5px}
.strip{display:flex;gap:12px;overflow-x:auto;scroll-snap-type:x mandatory;padding-bottom:10px}
figure{margin:0;flex:0 0 min(78vw,330px);scroll-snap-align:start}
figure img{width:100%;height:auto;display:block;border-radius:3px;box-shadow:0 2px 10px rgba(0,0,0,.16)}
figcaption{font-size:13px;color:var(--sub);margin-top:6px}
.tw{overflow-x:auto;margin-top:6px}table{border-collapse:collapse;font-size:14px;width:100%;max-width:900px}
td,th{border-bottom:1px solid var(--line);padding:7px 12px 7px 0;text-align:left;vertical-align:top}
th{color:var(--sub);font-weight:600}td:nth-child(2){white-space:nowrap;color:var(--sub)}code{font:600 13px "Inter Tight",monospace;white-space:nowrap}
/* font specimens: set on book paper, in ink, at the size the page shows on a phone */
.fcard{margin:0 0 18px;padding:16px 16px 6px;background:var(--card);border-radius:10px;border:1px solid var(--line)}
.fcard h3{margin:0;font-size:26px;line-height:1.2;display:flex;align-items:baseline;gap:10px;font-weight:400}
.fcard h3 small{font:600 13px "sp-pre";color:var(--sub)}
.meta{font-size:13px;line-height:1.55;color:var(--sub);margin:6px 0 12px}
.spec{display:grid;grid-template-columns:repeat(3,1fr);gap:12px;--k:1}
.spec .w{background:#F4F3EF;color:#141414;padding:16px 16px 14px;border-radius:3px}
.spec i{display:block;font:600 11.5px "sp-pre";font-style:normal;color:#8a5a34;margin-bottom:10px}.spec i em{font-style:normal;font-weight:400;color:#77706a}
.spec h4{margin:0 0 8px;font-size:calc(27px*var(--k));line-height:1.15;letter-spacing:-.04em}
.spec p{margin:0;font-size:calc(13.5px*var(--k));line-height:1.8;letter-spacing:-.025em}
@media(max-width:760px){.spec{grid-template-columns:1fr}}
/* the 글자 step (r38 v3 B look) */
.phones{display:flex;gap:28px;overflow-x:auto;padding-bottom:10px}
.shot{flex:none;width:412px}.shot .cap{font-size:14px;line-height:1.6;color:var(--sub);margin:12px 0 0}.shot .cap b{display:block;color:var(--ink);font-size:15.5px}
.phone{--paper:#F4EFE7;--pink:#2B2621;--ink3:#655C51;--tonal:#E9E1D4;--hair:#E0D8CB;--pcard:#F9F5EE;--edge:rgba(90,70,48,.14);position:relative;width:412px;height:915px;overflow:hidden;background:var(--paper);color:var(--pink);border-radius:30px;
 box-shadow:0 0 0 1px rgba(60,40,20,.10),0 18px 40px -22px rgba(60,40,20,.45);font-family:"sp-pre",sans-serif;line-height:1.3}
.sb{height:30px;display:flex;align-items:center;justify-content:space-between;padding:0 22px 0 26px;font:600 13px "Inter Tight"}
.sb i{display:block;width:16px;height:9px;border:1.5px solid var(--pink);border-radius:2px}
.tb{height:44px;display:flex;align-items:center;padding:0 16px 0 2px}.tb .x{width:48px;height:44px;display:grid;place-items:center}
.tb .t{flex:1;font-size:16px;font-weight:700;letter-spacing:-.2px}.tb .sv{height:32px;padding:0 13px;border-radius:16px;border:1px solid #B5AA99;font-size:13px;font-weight:600;display:flex;align-items:center}
.steps{display:flex;padding:0 10px;height:38px;border-bottom:1px solid var(--hair)}
.steps span{flex:1;display:grid;place-items:center;font-size:14px;color:var(--ink3);position:relative;font-weight:500;padding-bottom:2px}
.steps .dn{color:var(--pink)}.steps .on{color:var(--pink);font-weight:800}
.steps .on::after{content:"";position:absolute;left:50%;bottom:-1px;width:30px;margin-left:-15px;height:3px;border-radius:2px 2px 0 0;background:var(--pink)}
.pv{position:relative;height:500px;background:#DDD3C4;display:grid;place-items:center}
.pv img{height:468px;width:351px;display:block;box-shadow:0 1px 6px rgba(60,40,20,.18)}
.nv{position:absolute;top:50%;width:36px;height:36px;margin-top:-18px;border-radius:18px;background:rgba(249,245,238,.92);display:grid;place-items:center;box-shadow:0 1px 3px rgba(60,40,20,.2)}
.nv.l{left:4px}.nv.r{right:4px}
.pc{position:absolute;bottom:-11px;left:50%;transform:translateX(-50%);padding:4px 11px;border-radius:12px;background:rgba(43,38,33,.84);color:#fff;font:500 12px "Inter Tight","sp-pre";white-space:nowrap}
.pn{padding:18px 20px 0}
.lb{font-size:13px;font-weight:700;display:flex;align-items:center;margin:0 0 8px;height:18px}.lb .rt{margin-left:auto;font-weight:500;color:var(--ink3);font-size:12.5px}
.rail{display:flex;gap:8px;justify-content:center;margin:0 -20px;overflow:hidden;position:relative}
.rail span{flex:none;height:48px;padding:0 18px;border-radius:24px;background:var(--pcard);border:.8px solid var(--edge);display:flex;align-items:center;font-size:17px;white-space:nowrap}
.rail span.on{background:var(--pink);color:var(--paper);border-color:var(--pink);padding:0 22px}
.rail span em{font:600 11px "sp-pre";font-style:normal;margin-left:7px;opacity:.6}
.rail::before,.rail::after{content:"";position:absolute;top:0;bottom:0;width:34px;z-index:1}
.rail::before{left:0;background:linear-gradient(90deg,var(--paper),rgba(244,239,231,0))}.rail::after{right:0;background:linear-gradient(270deg,var(--paper),rgba(244,239,231,0))}
.rw{display:flex;align-items:center;gap:14px;margin-top:12px}.rw label{flex:none;width:30px;font-size:13px;font-weight:700}
.seg{flex:1;display:flex;height:46px;padding:3px;border-radius:14px;background:var(--tonal);gap:3px}
.seg span{flex:1;border-radius:11px;display:flex;align-items:center;justify-content:center;gap:7px;font-size:13.5px;font-weight:600}
.seg span b{font-size:18px;line-height:1}.seg span.on{background:var(--pink);color:var(--paper)}
.rw.off{opacity:.45}.one{margin:7px 0 -4px;font-size:12px;color:var(--ink3)}
.sld{flex:1;display:flex;align-items:center;gap:14px;height:44px}.sld>b{font-weight:500;line-height:1;width:24px;text-align:center}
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
<title>여행 한 권 글꼴과 여러 장 쪽</title>
<style>{FACE}{CSS}</style>
<div class="band"><h1>글꼴 여섯, 굵기 세 단계, 여러 장 쪽 서른</h1>
<p class="lead">테마의 생김새는 그대로 두고 세 가지만 바꾸는 안이에요. 쪽 그림은 모두 앱의 책 그리는 코드로 그렸고(앱 파일은 안 건드림), 옆으로 넘겨 보세요.</p>
<ul><li><b>글꼴</b> — 고르는 글꼴을 12개에서 6개로(+ 테마 기본). 모두 SIL OFL이라 앱에 넣고 잘라 써도 돼요.</li>
<li><b>굵기</b> — 다듬기 「글자」에 가늘게 · 보통 · 굵게 한 줄. 책 전체에 한 번에 적용.</li>
<li><b>여러 장 쪽</b> — 테마마다 4~6개. 두 장부터 아홉 장까지, 세로와 가로가 섞여도 놓을 자리가 있어요. 한 권 60~70장이 28쪽 안팎에 들어가요.</li></ul></div>

<div class="band" id="fonts"><p class="part">1 · 글꼴</p><h2>글꼴 여섯 개 — 실제 파일, 책에 찍히는 크기</h2>
<p class="why">제목 27px · 본문 13.5px는 폰에서 책 한 쪽을 볼 때의 크기예요. 세 칸은 굵기 단계. 손글씨 둘 중 앨범의 펜 메모는 나눔손글씨 펜 그대로, 고르는 손글씨는 굵기가 셋인 개구예요.</p>
{fonts_html}</div>

<div class="band"><p class="part">2 · 테마와 글꼴 짝</p><h2>테마마다 지금과 제안, 그리고 굵기 단계</h2>
<p class="why">바꾸는 곳은 셋(잡지 · 여백의 책 · 일기)이고 모두 본문의 함렛을 책에서 쓰는 명조로 바꾸는 거예요. 나머지 셋은 그대로. 「가늘게 / 굵게」는 제안 짝에 굵기 단계를 건 모습이에요.</p></div>
{pair_html}

<div class="band"><p class="part">3 · 여러 장 쪽</p><h2>테마마다 새 틀</h2>
<p class="why">「석 장」 쪽(큰 한 장 + 아래 둘)과 같은 생각으로 넷 · 다섯 · 여섯 · 아홉 장까지 늘렸어요. 여백 · 테두리 · 글 자리는 각 테마의 규칙 그대로예요. 글자는 2의 제안 짝으로 그렸어요.</p></div>
{lay_html}

<div class="band" id="step"><p class="part">4 · 다듬기 「글자」</p><h2>글꼴은 「여행 한 권」으로, 굵기 한 줄 추가</h2>
<p class="why">승인된 모양(쪽 크게 + 글꼴 띠 + 크기 슬라이더)에 굵기 세 칸을 한 줄 넣고, 「굵기」「크기」 이름을 줄 왼쪽으로 옮겨 쪽 미리 보기 높이를 지켰어요.</p>
<div class="phones">{phones}</div></div>
</html>'''
(H / "index.html").write_text(html, encoding="utf-8")
print(len(specs), "specs; index.html", len(html) // 1024, "KB")
