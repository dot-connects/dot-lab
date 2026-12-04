"""v2 review page: stills from the recorded clips -> v2/img, promo.html rebuilt from the v1 page, real-size PNGs -> v2/export.

    python page.py stills | page | export | all
"""
import glob, io, os, re, subprocess, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
V2 = os.path.dirname(HERE)
P = os.path.dirname(V2)
A, REC, IMG, EXP = os.path.join(V2, "reel", "a"), os.path.join(V2, "rec"), os.path.join(V2, "img"), os.path.join(V2, "export")
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
LAST = {"sw0": "p1", "sw1": "p2", "sw2": "p3", "sw3": "p4", "x_cal": "x_cal"}  # clip -> still of its last frame
# v1 image -> v2 still (no 파스텔 / 공 숫자 / 한글 시계; the operator's digital clock in front)
MAP = {"f-big": "f_big_analog", "f-mod": "f_modular", "f-fade": "f_fade", "f-glass": "f_glass_photo", "f-digital": "f_digital", "f-flip": "f_flip",
       "f-hangul": "f_split", "f-balls": "f_lcd", "f-block": "f_relief_square", "f-relief": "f_analog", "f-sticker": "f_sticker", "f-solar": "th_daypaper",
       "b-paper": "th_daypaper", "b-main": "p1", "b-l01": "p3", "b-sky": "th_sky", "b-neon": "th_neon", "b-radio": "th_radio", "b-night": "night",
       "b-cal": "x_cal", "p-mod": "s_port", "d-fold": "s_fold", "d-flip": "s_flip"}


def stills() -> None:
    os.makedirs(IMG, exist_ok=True)
    for d in sorted(glob.glob(os.path.join(A, "*", ""))):
        name = os.path.basename(os.path.dirname(d))
        fs = sorted(glob.glob(os.path.join(d, "*.jpg")))
        if name == "t" or not fs:
            continue
        im = Image.open(fs[-1] if name in LAST else fs[min(len(fs) - 1, 20)]).convert("RGB")
        if name == "s_port":
            im = im.rotate(90, expand=True)   # stored turned clockwise for the rotated 3D phone
        im.save(os.path.join(IMG, LAST.get(name, name) + ".jpg"), quality=88)
    for png in glob.glob(os.path.join(REC, "*.png")):
        im = Image.open(png).convert("RGB")
        im.thumbnail((1400, 1700), Image.LANCZOS)
        im.save(os.path.join(IMG, os.path.splitext(os.path.basename(png))[0] + ".jpg"), quality=88)
    # the night screen never switched on in the emulator: the app's own screenshot-test render stands in (default theme night)
    shots = os.path.join(P, "..", "..", "app", "standby", "build", "shots")
    im = Image.open(os.path.join(shots, "iphone", "store", "s11-two-night-sleep-bar-land.png")).convert("RGB"); im.thumbnail((1400, 1400), Image.LANCZOS)
    im.save(os.path.join(IMG, "night.jpg"), quality=88)
    Image.open(os.path.join(P, "img", "icon.png")).save(os.path.join(IMG, "icon.png"))
    print(len(os.listdir(IMG)), "stills")


def sub(s: str, a: str, b: str, count: int = 0) -> str:
    assert a in s, a[:70]
    return s.replace(a, b, count) if count else s.replace(a, b)


def page() -> None:
    s = io.open(os.path.join(HERE, "promo-v1.html"), encoding="utf-8").read()
    extra = io.open(os.path.join(HERE, "page-v2.part.html"), encoding="utf-8").read()
    reel, music = extra.split("<!--MUSIC-->")
    # the storyboard gives way to the film itself
    a, b = s.index('<h2 id="sb">'), s.index('<h2 id="cp">')
    s = s[:a] + reel + music + s[b:]
    # two covers, not three
    a, b = s.index('<div><div class="fr rv day" id="cv-c"'), s.index('<h2 id="rl">')
    s = s[:a] + "</div>\n\n" + s[b:]
    s = sub(s, "릴스 표지 — 3안", "릴스 표지 — 2안")
    s = sub(s, "7번째", "5번째")
    for old, new in MAP.items():
        s = s.replace(f"img/{old}.jpg", f"v2/img/{new}.jpg")
    s = s.replace('src="img/icon.png"', 'src="v2/img/icon.png"')
    # the operator's own digital clock in front: feature A, screenshot 1, cover A
    for block in ('id="fg-a"', 'id="ss-1"', 'id="cv-a"'):
        i = s.index(block); j = s.index("</div>\n<div class=\"cap\">", i) if block != 'id="cv-a"' else s.index("</div><div class=\"cap\">", i)
        part = s[i:j]
        part = part.replace("v2/img/f_big_analog.jpg", "v2/img/f_digital.jpg").replace("v2/img/f_fade.jpg", "v2/img/f_big_analog.jpg")
        s = s[:i] + part + s[j:]
    s = sub(s, "<b>1</b> 큰 숫자 아날로그", "<b>1</b> 디지털 (운영자 설정: 스티커 글꼴 · 살구색)")
    s = sub(s, "밝은 배경에 새 시계 3종.", "가운데는 디지털, 뒤에 모듈 · 큰 숫자 아날로그.")
    s = sub(s, "<b>4</b> 큰 칸 + 작은 칸 2 (기본 테마)", "<b>4</b> 큰 칸 + 작은 칸 2 (기본 테마, 에뮬레이터 실제 화면)")
    s = sub(s, "디지털 · 아날로그 · 플립 · 한글 · 입체 · 사진 위 유리 숫자", "디지털 · 아날로그 · 플립 · 입체 · 액정 · 사진 위 유리 숫자")
    s = sub(s, '<div class="cap"><b>8</b> 세로 폰 · 폴드 안쪽 · 플립 바깥</div>', '<div class="cap"><b>8</b> 세로 폰 · 폴드 안쪽 · 플립 바깥 (같은 앱을 화면 크기만 바꿔 찍음)</div>')
    s = sub(s, "<p>2026-12-03 · 확정 전 시안. 화면은 전부 12-02 앱 실제 샷이고, 폰 틀·받침·배경·글자만 얹었다. 계획 전문은 <b>plan.md</b>.</p>",
            "<p>2026-12-03 · 초안 2판. 화면은 전부 에뮬레이터에서 돌린 실제 앱(0.7.0)이고, 폰 틀·받침·배경·글자만 얹었다. 5번째 그냥 시켜본 것.</p>")
    s = sub(s, '<a href="#sb">릴스 장면</a>', '<a href="#rl">릴스</a><a href="#mu">음악</a>')
    s = sub(s, "Play 그래픽 이미지 1024×500 — 2안", "Play 대표 이미지 1024×500 — 2안")
    s = sub(s, "시계 옆에 <em>날씨 · 일정 · 음악</em>", "시계 옆에 <em>날씨 · 일정</em>")
    s = sub(s, '<h2 id="cp"><small>05</small>글', '<h2 id="cp"><small>06</small>글')
    # the picked app name only
    a, b = s.index('<div class="copy"><h3>Play 앱 이름 (대안'), s.index('<div class="copy"><h3>간단한 설명')
    s = s[:a] + s[b:]
    s = sub(s, "['n1b','c1b'],", "")
    s = sub(s, "<h3>Threads 글 <span>링크는 Alpha 제출 뒤 테스터 안내 주소로 바꿈</span></h3>", "<h3>Threads 글 <span>테스터 안내 주소 넣음</span></h3>")
    io.open(os.path.join(P, "promo.html"), "w", encoding="utf-8", newline="\n").write(s)
    left = sorted(set(re.findall(r'src="(img/[^"]+)"', s)))
    missing = sorted({m for m in re.findall(r'src="(v2/[^"]+)"', s) if not os.path.exists(os.path.join(P, m))})
    print("page ok; v1 images still used:", left, "missing:", missing)


def export() -> None:
    os.makedirs(EXP, exist_ok=True)
    url = "file:///" + os.path.join(P, "promo.html").replace("\\", "/")
    jobs = [("fg-a", 1024, 500, "feature-a-1024x500"), ("fg-b", 1024, 500, "feature-b-1024x500")] + \
           [(f"ss-{i}", 1920, 1080, f"shot-{i}-1920x1080") for i in range(1, 9)] + [("cv-a", 1080, 1920, "cover-a-1080x1920"), ("cv-b", 1080, 1920, "cover-b-1080x1920")]
    only = sys.argv[2:]
    for el, w, h, name in jobs:
        if only and el not in only:
            continue
        out = os.path.join(EXP, name + ".png")
        subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1", f"--window-size={w + 200},{h + 300}", "--virtual-time-budget=6000",
                        f"--screenshot={out}", f"{url}?only={el}"], capture_output=True)
        im = Image.open(out).convert("RGB").crop((0, 0, w, h)); im.save(out)   # new headless draws a smaller viewport than the window
        print(name, im.size)


if __name__ == "__main__":
    c = sys.argv[1] if len(sys.argv) > 1 else "all"
    if c in ("stills", "all"): stills()
    if c in ("page", "all"): page()
    if c in ("export", "all"): export()
