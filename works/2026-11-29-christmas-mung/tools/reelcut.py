"""Cut the Mung Village reel v5 (design/plan-v5.md, DECISIONS D53-D55; v4 = plan-v4.md A "the dark star") from reelcap.mjs takes.

v5: a line of the story under the counter in every shot (six lines, the third in gold), the two takes dissolve into
each other on the dark star (8 frames: the same close-up in both), 3-2-1, the gold wave with the rockets already
rising, black two frames before the star.

python tools/reelcut.py <scratch dir with takes> <out.mp4> <play take> <count take> [frames past the star, default 0]
One through-line, four lines of text: the dark star -> me by the fire, my minute flies to the tree -> the tree grows
(a time-lapse: the counter shows everyone's hours and the tree's real height, both from the take's grow.json) while
Santa, an ornament and a snowball fight pass without a word -> a dissolve into the 12-24 night, 5..1, the gold wave
climbs -> black one frame before the star lights, 0.6 s of silence -> the closing line, the logo, one chime.
Text sits between y 270 and 1250 (Reels covers the top ~14% and bottom ~35%); the sound is the game's own, re-rendered
once over the whole cut (tools/sndmix.mjs) and stopped dead at the black.
"""
import json
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

FPS = 30
W, H = 1080, 1920
FONT = r"C:\Windows\Fonts\NotoSansKR-VF.ttf"
CREAM, GOLD = (250, 244, 232), (255, 205, 80)
HERE = Path(__file__).resolve().parent


def font(size: int, weight: int) -> ImageFont.FreeTypeFont:
    f = ImageFont.truetype(FONT, size)
    f.set_variation_by_axes([weight])
    return f


def caption(lines: list[tuple[str, int, tuple]], y: int = 360) -> Image.Image:
    """Centred lines with a soft dark glow so they read over snow and sky."""
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    boxes, d = [], ImageDraw.Draw(layer)
    for text, size, colour in lines:
        f = font(size, 800 if size >= 64 else 600)
        boxes.append(((W - d.textlength(text, font=f)) / 2, y, text, f, colour))
        y += int(size * 1.3)
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    g = ImageDraw.Draw(glow)
    for x, yy, text, f, _ in boxes:
        g.text((x, yy), text, font=f, fill=(8, 12, 28, 220))
    layer.alpha_composite(glow.filter(ImageFilter.GaussianBlur(16)))
    for x, yy, text, f, colour in boxes:
        d.text((x, yy), text, font=f, fill=colour + (255,))
    return layer


def main(scratch: Path, out: Path, pn: str, kn: str, past: int = 0) -> None:
    play, count = scratch / pn, scratch / kn
    load = lambda d, f: json.loads((d / f).read_text())
    pm, km = dict(load(play, "marks.json")), dict(load(count, "marks.json"))
    ptimes, ktimes, grow = load(play, "times.json"), load(count, "times.json"), load(play, "grow.json")
    psnd, ksnd = load(play, "sound.json")["snd"], load(count, "sound.json")["snd"]
    pframe = lambda i: Image.open(play / "f" / f"{i:05d}.jpg").convert("RGB").resize((W, H))
    kframe = lambda i: Image.open(count / "f" / f"{i:05d}.jpg").convert("RGB").resize((W, H))

    # the one cut: as the snowballs land, a dissolve into the 12-24 night just as the 5 comes up
    D, BLACK, TITLE, LOGO = 8, 18, 72, 24
    a0, cut, kcut = pm["star"] + 24, pm["top"] + 4, km["three"] - D // 2   # under 35 s: 0.2 s still on the star at the start   # both sides of the dissolve are the dark star; it ends on the frame before the 3 (and its chime)
    k_end = km["lit"] - 2 + past   # the last frame before the star lights: the mark is the frame after the first lit one (+ past: an alternative ending)
    src = [("p", i) for i in range(a0, cut - D // 2)]
    src += [("x", cut - D // 2 + k, kcut - D // 2 + k, (k + 1) / (D + 1)) for k in range(D)]
    n_cut = len(src) - D // 2   # the reel frame that shows count frame kcut
    src += [("k", i) for i in range(kcut + D // 2, k_end + 1)]
    n_black = len(src)
    src += [("b",)] * BLACK + [("t", k) for k in range(TITLE)]
    print("cut: play", cut, "-> count", kcut, "black at", n_black, "of", len(src))

    out_of = lambda mark: mark - a0   # play frame -> reel frame (0-based)
    one = lambda text, colour=CREAM: caption([(text, 68, colour)], 392)
    m = lambda name: out_of(pm[name])
    caps = [  # (first reel frame, last, layer): each line comes with its shot and leaves 0.3 s before the next
        (3, m("push") - 9, one("멍빌리지에서는요,")),
        (m("push"), m("grow") - 9, one("가만히 앉아 멍때리고 있으면,")),
        (m("grow"), m("santa") - 18, one("트리가 자라요.", GOLD)),
        (m("santa"), m("hang") - 9, one("산타한테 장식도 받아서")),
        (m("hang"), m("snow") - 12, one("트리를 꾸밀 수도 있고요.")),
        (m("snow"), m("up") + 12, one("눈싸움도 하면서 시간을 보내면,")),
    ]
    # the time-lapse counter: everyone's hours as the take set them, the tree's height as the game drew it
    c0, c1, cf = out_of(pm["grow"]), n_cut, font(54, 600)
    cx = (W - ImageDraw.Draw(Image.new("RGB", (8, 8))).textlength("모두의 멍 50시간 · 트리 9.4m", font=cf)) / 2
    tall = 0.0

    def counter(i: int, alpha: float) -> Image.Image:
        nonlocal tall
        hours, m = grow[i - 1]
        tall = max(tall, m)   # the squash when a minute lands is not growth
        strip = Image.new("RGBA", (W, 140), (0, 0, 0, 0))
        text = f"모두의 멍 {int(hours)}시간 · 트리 {tall:.1f}m"
        ImageDraw.Draw(strip).text((cx, 40), text, font=cf, fill=(8, 12, 28, 220))
        strip = strip.filter(ImageFilter.GaussianBlur(12))
        ImageDraw.Draw(strip).text((cx, 40), text, font=cf, fill=CREAM + (255,))
        return fade(strip, alpha)

    # the end card: the closing line first, then the logo mark (design/logo/mark.png) in a circle and the wordmark
    line = caption([("별은 12월 25일 0시에 켜져요", 64, CREAM)], 420)
    title = caption([("멍빌리지", 110, GOLD), ("mung.dotconnects.kr", 50, CREAM)], 930)
    S, MS, CY = 260, 4, 760   # the circle, how much bigger its mask is drawn (smooth edge), its centre
    mark = Image.open(HERE.parent / "design" / "logo" / "mark.png").convert("RGB").resize((S, S), Image.LANCZOS)
    mask = Image.new("L", (S * MS, S * MS), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, S * MS - 1, S * MS - 1), fill=255)
    ring = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(ring).ellipse(((W - S) // 2 - 5, CY - S // 2 - 5, (W + S) // 2 + 4, CY + S // 2 + 4), fill=CREAM + (255,))
    title.alpha_composite(ring)
    title.paste(mark, ((W - S) // 2, CY - S // 2), mask.resize((S, S), Image.LANCZOS))
    fade = lambda layer, alpha: (lambda lay: (lay.putalpha(lay.getchannel("A").point(lambda v: int(v * alpha))), lay)[1])(layer.copy())

    frames = scratch / "cut"
    frames.mkdir(exist_ok=True)
    for f in frames.glob("*.jpg"):
        f.unlink()
    for n, sp in enumerate(src):
        if sp[0] == "p":
            im = pframe(sp[1])
        elif sp[0] == "k":
            im = kframe(sp[1])
        elif sp[0] == "x":
            u = sp[3] * sp[3] * (3 - 2 * sp[3])
            im = Image.blend(pframe(sp[1]), kframe(sp[2]), u)
        else:
            im = Image.new("RGB", (W, H), (0, 0, 0))
            if sp[0] == "t":
                im = im.convert("RGBA")
                im.alpha_composite(fade(line, min(1.0, (sp[1] + 1) / 12)))
                if sp[1] >= LOGO:
                    im.alpha_composite(fade(title, min(1.0, (sp[1] - LOGO + 1) / 12)))
        im = im.convert("RGBA")
        for f0, f1, layer in caps:
            if f0 <= n <= f1:
                im.alpha_composite(fade(layer, max(0.0, min(1.0, (n - f0 + 1) / 9, (f1 - n + 1) / 9))))   # each line eases in and out, 0.3 s
        if c0 <= n < c1 and sp[0] in "px":
            im.alpha_composite(counter(sp[1], max(0.0, min(1.0, (n - c0) / 10, (c1 - n) / 10))), (0, 270))
        im.convert("RGB").save(frames / f"{n + 1:05d}.jpg", quality=93)
    dur, tb, tl = len(src) / FPS, n_black / FPS, (n_black + BLACK + LOGO) / FPS
    # the sound calls of what is on screen, moved onto the reel clock: the play take up to the cut, the count take after
    # it, one toggle at 0 (so the carol never restarts). It stops dead at the black; the logo gets one chime (the
    # game's chime: 1568 Hz, then 2093 Hz 0.09 s later, set here because the page's sound has no off-and-one-note)
    p0, pc, kc = ptimes[a0 - 1] - 1 / FPS, ptimes[cut - 1], ktimes[kcut - 1]
    events = [[e[0] - p0] + e[1:] for e in psnd if p0 <= e[0] < pc and e[1] != "toggle"]
    events += [[n_cut / FPS + e[0] - kc] + e[1:] for e in ksnd if kc <= e[0] <= ktimes[k_end - 1] and e[1] != "toggle"]
    events = [[0.0, "toggle"]] + sorted(events, key=lambda e: e[0])
    (scratch / "cut-events.json").write_text(json.dumps(events))
    subprocess.run(["node", str(HERE / "sndmix.mjs"), str(scratch / "cut-events.json"), str(tb + 0.5), str(scratch / "cut.wav")], check=True)
    chime = "0.22*sin(2*PI*1568*t)*exp(-6.2*t)+0.22*gt(t,0.09)*sin(2*PI*2093*(t-0.09))*exp(-6.2*(t-0.09))"
    af = (f"[1:a]atrim=0:{tb:.4f},loudnorm=I=-16:TP=-1.5,aresample=48000,afade=t=in:d=0.3,afade=t=out:st={tb - 0.02:.4f}:d=0.02[a];"
          f"aevalsrc='{chime}':d=1.3:s=48000:c=stereo,adelay={round(tl * 1000)}:all=1[c];[a][c]amix=inputs=2:normalize=0:duration=longest,apad[o]")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-threads", "2", "-framerate", str(FPS), "-i", str(frames / "%05d.jpg"),
                    "-i", str(scratch / "cut.wav"), "-filter_complex", af, "-map", "0:v", "-map", "[o]",
                    "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "160k",
                    "-t", f"{dur}", "-movflags", "+faststart", str(out)], check=True)
    print(out, round(dur, 2), "s", "black at", round(tb, 2), "logo at", round(tl, 2), "counter ends", grow[cut - 1], "tallest shown", round(tall, 2))


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 0)
