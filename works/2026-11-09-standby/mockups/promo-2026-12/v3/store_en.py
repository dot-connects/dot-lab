"""English Play store set (T-0191): the eight store frames and feature graphic B of draft.py, with English copy and
the app rendered on an English phone (build/shots-en, `-Pshot.locale=en`).

    gradlew :standby:testPublicDebugUnitTest -Proborazzi.test.record=true -Pshot.locale=en -Pshot.themes=IPHONE \
        --tests kr.dot.sb.board.StoreShots --tests kr.dot.sb.board.BoardShots --tests kr.dot.sb.clock.ClockShots \
        --tests kr.dot.sb.clock.ReliefShots --tests kr.dot.sb.clock.HomeShots
    python store_en.py          -> store-en.html (+ en/i/*.jpg)
    python store_en.py export   -> en/shot-1..8-1920x1080.png, en/feature-b-1024x500.png
"""
import io, os, re, subprocess, sys
from PIL import Image

import draft

HERE = os.path.dirname(os.path.abspath(__file__))
SHOTS = draft.SHOTS.replace(os.sep + "shots", os.sep + "shots-en")
OUT = os.path.join(HERE, "en")
I = os.path.join(OUT, "i")
os.makedirs(I, exist_ok=True)
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
SRC = dict(draft.SRC, digital="iphone/store/e01-one-digital-bagel-bar-land.png")  # the Korean emulator still -> its English render


def im(k: str) -> str:
    out = os.path.join(I, k + ".jpg")
    if not os.path.exists(out):
        a = Image.open(os.path.join(SHOTS, SRC[k])).convert("RGB")
        a.thumbnail((1200, 1200), Image.LANCZOS)
        a.save(out, quality=86)
    return f"en/i/{k}.jpg"


draft.im = im  # ph() and rig() look it up at call time

CARDS = [("weather", "Weather"), ("agenda", "Today's events"), ("calendar", "Calendar"), ("dday", "Countdown"), ("timer", "Focus timer"),
         ("sleep", "Sleep sounds"), ("memories", "Memories"), ("music", "Media"), ("notif", "Notifications"), ("alarm", "Alarm")]


def card(n: str) -> str:
    out = os.path.join(I, f"card_{n}.jpg")
    if not os.path.exists(out):
        a = Image.open(os.path.join(SHOTS, "iphone", "board", f"card-{n}-M-fold-cover-land.png")).convert("RGB").crop((48, 52, 734, 892))
        a.thumbnail((520, 640), Image.LANCZOS); a.save(out, quality=88)
    return f"en/i/card_{n}.jpg"


def page() -> None:
    ph, rig, shot = draft.ph, draft.rig, draft.shot
    v1 = io.open(os.path.join(draft.P, "v2", "tools", "promo-v1.html"), encoding="utf-8").read()
    css = re.search(r"<style>(.*?)</style>", v1, re.S).group(1)
    grid2 = '<div style="position:absolute;left:5cqw;right:5cqw;top:16.4cqw;display:grid;grid-template-columns:repeat(4,1fr);gap:1.9cqw 2cqw">' + \
            "".join(ph(k, 21, "position:relative;width:auto") for k in ["mod", "rsq", "sticker", "big", "fade", "digital", "glass", "lcd", "split", "relief", "flip", "analog"]) + "</div>"
    grid6 = '<div style="position:absolute;left:14cqw;right:14cqw;top:17cqw;display:grid;grid-template-columns:1fr 1fr;gap:2cqw 3cqw">' + \
            "".join(ph(k, 34, "position:relative;width:auto") for k in ["pg_sky", "pg_mem", "pg_radio", "pg_mood"]) + "</div>"
    cards = '<div style="position:absolute;left:14cqw;right:14cqw;top:16.4cqw;display:grid;grid-template-columns:repeat(5,1fr);gap:1.3cqw 2.2cqw">' + \
            "".join(f'<div style="text-align:center"><img src="{card(n)}" alt="" style="display:block;width:100%;border-radius:1.5cqw;box-shadow:0 .6cqw 1.6cqw rgba(27,34,56,.28)">'
                    f'<div style="font-size:1.45cqw;font-weight:700;margin-top:.35cqw">{en}</div></div>' for n, en in CARDS) + "</div>"
    lays = '<div style="position:absolute;left:6cqw;right:6cqw;top:17.4cqw;display:grid;grid-template-columns:repeat(3,1fr);gap:2.6cqw 2.4cqw">' + \
           "".join(ph(k, 27, "position:relative;width:auto") for k in ["big", "ly_two", "ly_big2", "ly_two2", "ly_three", "ly_four"]) + "</div>"
    frames = [
        shot(1, "Plug it in. <em>It's a desk clock.</em>", "Stand your phone up and it turns on by itself", rig("digital", 62, "top:18.6cqw", "cx")),
        shot(2, "<em>28</em> clocks", "Flip · 3D · LCD · glass numbers over your photo", grid2),
        shot(3, "Your screen, <em>made of cards</em>", "Weather, events, timer, sleep sounds and more", cards),
        shot(4, "Clock + <em>weather · events · music</em>", "Pick only the cards you need, all on one screen", rig("pg_paper", 62, "top:18.6cqw", "cx")),
        shot(5, "Pages <em>your way</em>", "One to four slots · put cards wherever you like", lays),
        shot(6, "7 themes, <em>or make your own</em>", "Paper · Radio · Mood light · Sky", grid6),
        shot(7, "Lights off, <em>screen dims</em>", "With rain · waves · fireplace · white noise", rig("pg_night", 62, "top:18.6cqw", "cx"), dusk=True),
        shot(8, "Landscape · portrait · <em>Fold · Flip</em>", "Redrawn for every screen shape",
             rig("port2", 15.5, "left:9cqw;top:17cqw", "tall") + rig("fold2", 36, "left:33cqw;top:22cqw") + rig("flipc", 22, "left:74cqw;top:29cqw")),
    ]
    fg = ('<div class="fr fg day" id="fg-b" data-w="1024"><div class="wall" style="grid-template-columns:repeat(4,1fr)">'
          + "".join(ph(k, 30) for k in draft.WALL12) +
          '</div><div class="pill" style="font-size:3.6cqw;padding:1.6cqw 3.6cqw 1.6cqw 1.8cqw;gap:1.6cqw"><img src="../img/icon.png" alt="" style="width:6cqw;border-radius:1.4cqw">'
          'Stand Screen&nbsp;<em>28 clocks</em></div></div>')
    o = [f"""<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Stand Screen — English store set</title><style>{css}
.rig::before{{display:none}}.rig::after{{width:64%;height:calc(var(--w)*.042cqw);margin-top:calc(var(--w)*-.012cqw);background:linear-gradient(#fff,#d6cfc1);box-shadow:0 calc(var(--w)*.012cqw) calc(var(--w)*.05cqw) rgba(27,34,56,.28)}}.rig.tall::after{{width:96%}}
.stack>div{{margin-bottom:18px}}
</style></head><body><div class="wrap">
<h1>Stand Screen — English store set</h1>
<h2>Feature graphic</h2><div class="stack"><div>{fg}</div></div>
<h2>Phone screenshots</h2><div class="g2 stack">"""]
    o += [f"<div>{f}</div>" for f in frames]
    o.append("""</div></div>
<script>const only=new URLSearchParams(location.search).get('only');if(only){const el=document.getElementById(only);document.body.className='x';document.body.replaceChildren(el);el.style.width=el.dataset.w+'px'}</script>
</body></html>""")
    io.open(os.path.join(HERE, "store-en.html"), "w", encoding="utf-8", newline="\n").write("\n".join(o))
    print("store-en.html", len(os.listdir(I)), "images")


def export(page_file: str = "store-en.html", dest: str = OUT) -> None:
    url = "file:///" + os.path.join(HERE, page_file).replace("\\", "/")
    jobs = [("fg-b", 1024, 500, "feature-b-1024x500")] + [(f"ss-{i}", 1920, 1080, f"shot-{i}-1920x1080") for i in range(1, 9)]
    for el, w, h, name in jobs:
        out = os.path.join(dest, name + ".png")
        subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1", f"--window-size={w + 200},{h + 300}",
                        "--virtual-time-budget=6000", f"--screenshot={out}", f"{url}?only={el}"], capture_output=True)
        im_ = Image.open(out).convert("RGB").crop((0, 0, w, h)); im_.save(out)   # new headless draws a smaller viewport than the window
        print(name, im_.size)


if __name__ == "__main__":
    export() if sys.argv[1:] == ["export"] else page()
