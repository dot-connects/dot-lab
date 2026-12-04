"""Cut the Mung Village reel v9 (design/plan-v6.md, DECISIONS D53-D58; v4 = plan-v4.md A "the dark star") from reelcap.mjs takes.

v9 (operator 12-04): after the snowball fight a short walk among the fluffs (its own shot, dissolved in and out), the
lines "눈싸움도 하다가," / "산책도 하다 보면,". The carol is no longer cut at the 3: it plays from the sound-on tap and its last
note (27.82 s in: 0.1 s + 66 beats of 0.42 s, site/js/sound.js) lands on the 1, as the game does at midnight (D59). The
walk's tail is trimmed so the 1 lands there.

v7: no camera swings. Every shot of the play take is still or drifts; the take jumps the camera off record and the cut
dissolves (12 frames) across each jump: star -> seat -> Santa -> the tree -> the snowball fight seen from far out.
v6: no star between the takes. The snowball shot, still after the last ball, dissolves (20 frames) into the seated view
of the 12-24 night; the line and the counter stay through it, then half a second of nothing, then the 3. The swing
from the stocking to the snowball field is dropped for a 10-frame dissolve. The sound follows the frames that are shown.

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
import bisect
import json
import os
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
    shot_end = dict(pm)   # where the shot before each mark ends in the take
    pm["walk"] += int(os.environ.get("WALK_SKIP", "0"))   # v9 P9: the first 1.4 s of the walk pass a lamp post and a villager close to the camera
    ptimes, ktimes, grow = load(play, "times.json"), load(count, "times.json"), load(play, "grow.json")
    psnd, ksnd = load(play, "sound.json")["snd"], load(count, "sound.json")["snd"]
    # v8: the snowball shot is cropped a little (1.2x, from the top left: the star, both throwers and I stay in), because
    # 11 m back read too small (operator 12-03). A crop of the v7 take, not a new take
    ZOOM = float(os.environ.get("SNOW_ZOOM", "1"))   # v8/v9: 1.2 (v7 rig 11 m back); v10 shot at 8 m: 1
    def pframe(i: int) -> Image.Image:
        im = Image.open(play / "f" / f"{i:05d}.jpg").convert("RGB")
        if pm["snow"] <= i < pm["walk"]:
            im = im.crop((0, 0, round(im.width / ZOOM), round(im.height / ZOOM)))
        return im.resize((W, H), Image.LANCZOS)
    kframe = lambda i: Image.open(count / "f" / f"{i:05d}.jpg").convert("RGB").resize((W, H))

    # the play take is five shots, the camera jumping between them off record (marks seat, santa, tree, snow = the first
    # frame of a shot): the last J frames of a shot dissolve into the first J of the next. It ends still after the last
    # ball and dissolves (D frames) into the count take, which then sits for 15 frames before its 3 (and the 3's chime)
    D, J, BLACK, TITLE, LOGO = 20, 12, 18, 90, 24
    LESS = {"seat": 0, "santa": 0, "tree": 0, "snow": 0, "walk": int(os.environ.get("SNOW_TAIL_CUT", "0"))}   # frames taken off the end of the shot before that join (the reel stays under 35 s)
    a0, k0 = pm["star"], km["three"] - 15
    assert k0 - D >= 1, "the count take starts too late for the dissolve"
    k_end = km["lit"] - 2 + past   # the last frame before the star lights: the mark is the frame after the first lit one (+ past: an alternative ending)
    N_K0 = round(27.82 * FPS) - 15 - 60 - 1   # the 1 (60 frames after the 3) chimes at (n + 1) / FPS: the carol's last note

    def play_part(end: int) -> tuple[list, dict]:
        src, nj, at = [], {}, a0
        for name in LESS:
            c, a = pm[name], shot_end[name] - J - LESS[name]
            src += [("p", i) for i in range(at, a)]
            nj[name] = len(src)   # the reel frame where this dissolve starts
            src += [("y", a + k, c + k, (k + 1) / (J + 1)) for k in range(J)]
            at = c + J
        src += [("p", i) for i in range(at, end - D)]
        src += [("x", end - D + k, k0 - D + k, (k + 1) / (D + 1)) for k in range(D)]
        return src, nj
    end = pm["end"] - 1
    tail = len(play_part(end)[0]) - N_K0
    assert tail >= 0 and end - tail - D > pm["walk"] + J, f"the walk is {-tail} frames too short for the carol"
    end -= tail
    src, nj = play_part(end)
    n_k0 = len(src)   # the first frame that is the count take alone
    print("walk trimmed by", tail, "frames")
    src += [("k", i) for i in range(k0, k_end + 1)]
    n_black = len(src)
    src += [("b",)] * BLACK + [("t", k) for k in range(TITLE)]
    pw, kw = {}, {}   # play / count frame -> reel frame (0-based): where a mark is on the reel, and where a sound goes
    for n, sp in enumerate(src):
        if sp[0] in "pyx":
            pw.setdefault(sp[1], n)
        if sp[0] == "y":
            pw.setdefault(sp[2], n)
        if sp[0] == "k":
            kw[sp[1]] = n
    print("joins:", nj, "play -> count at", n_k0 - D, "black at", n_black, "of", len(src))

    one = lambda text, colour=CREAM: caption([(text, 68, colour)], 392)
    m = lambda name: pw[pm[name]]
    caps = [  # (first reel frame, last, layer): each line comes with its shot and leaves 0.3 s before the next
        (3, m("push") - 9, one("멍빌리지에서는요,")),
        (m("push"), m("grow") - 9, one("가만히 앉아 멍때리고 있으면,")),
        (m("grow"), nj["santa"] - 18, one("트리가 자라요.", GOLD)),
        (nj["santa"] - 9, nj["tree"] + 3, one("산타한테 장식도 받아서")),
        (nj["tree"] + 8, nj["snow"] + 2, one("트리를 꾸밀 수도 있고요.")),   # on the tree, not on Santa's back
        (nj["snow"] + 8, nj["walk"] + 2, one("눈싸움도 하다가,")),
        (nj["walk"] + 8, n_k0 + 10, one("산책도 하다 보면,")),   # across the dissolve: the comma is the time that passes
    ]
    # the time-lapse counter: everyone's hours as the take set them, the tree's height as the game drew it
    c0, c1, cf = m("grow"), n_k0 + 10, font(54, 600)   # it stays through the dissolve: 50 h over the grown tree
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
        elif sp[0] in "xy":
            u = sp[3] * sp[3] * (3 - 2 * sp[3])
            im = Image.blend(pframe(sp[1]), (kframe if sp[0] == "x" else pframe)(sp[2]), u)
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
        if c0 <= n < c1:
            im.alpha_composite(counter({"p": sp[1], "x": sp[1], "y": sp[-2]}.get(sp[0], end), max(0.0, min(1.0, (n - c0) / 10, (c1 - n) / 10))), (0, 270))
        im.convert("RGB").save(frames / f"{n + 1:05d}.jpg", quality=93)
    dur, tb, tl = len(src) / FPS, n_black / FPS, (n_black + BLACK + LOGO) / FPS
    # the sound calls of what is on screen, moved onto the reel clock frame by frame (a call belongs to the frame it was
    # made in; calls of frames the cut dropped are dropped): the play take up to the end of the dissolve, the count
    # take after it, one toggle at 0 (so the carol never restarts). It stops dead at the black; the logo gets one chime
    # (the game's chime: 1568 Hz, then 2093 Hz 0.09 s later, set here because the page's sound has no off-and-one-note)
    def onto(snd: list, times: list, where: dict) -> list:
        out = []
        for e in snd:
            f = bisect.bisect_left(times, e[0]) + 1
            if e[1] not in ("toggle", "hush", "finale") and (e[1] != "fire" or where.get(f, 0) < n_k0 + 15) and f in where and f <= len(times):
                out.append([max(0.0, (where[f] + 1) / FPS - (times[f - 1] - e[0]))] + e[1:])
        return out
    # v8: when the 3 appears the fire drops to its floor. v9: the carol runs on from the toggle and ends on the 1 by itself
    # (the takes' own finale and hush calls are dropped)
    t3 = (n_k0 + 15) / FPS
    events = [[0.0, "toggle"]] + sorted(onto(psnd, ptimes, pw) + onto(ksnd, ktimes, kw) + [[t3, "fire", 0]], key=lambda e: e[0])
    (scratch / "cut-events.json").write_text(json.dumps(events))
    subprocess.run(["node", str(HERE / "sndmix.mjs"), str(scratch / "cut-events.json"), str(tb + 0.5), str(scratch / "cut.wav")] + ([os.environ["REEL_ORIGIN"]] if "REEL_ORIGIN" in os.environ else []), check=True)
    tz = kw[km["zero"]] / FPS   # the wave starts: 2.5 dB down from here, so it is never louder than the 3-2-1 chimes (loudnorm lifts it when the play take is quiet)
    chime = "0.22*sin(2*PI*1568*t)*exp(-6.2*t)+0.22*gt(t,0.09)*sin(2*PI*2093*(t-0.09))*exp(-6.2*(t-0.09))"
    af = (f"[1:a]atrim=0:{tb:.4f},loudnorm=I=-16:TP=-1.5,volume='1-0.25*clip((t-{tz:.3f})/0.4,0,1)':eval=frame,aresample=48000,afade=t=in:d=0.3,afade=t=out:st={tb - 0.02:.4f}:d=0.02[a];"
          f"aevalsrc='{chime}':d=1.3:s=48000:c=stereo,adelay={round(tl * 1000)}:all=1[c];[a][c]amix=inputs=2:normalize=0:duration=longest,apad[o]")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-threads", "2", "-framerate", str(FPS), "-i", str(frames / "%05d.jpg"),
                    "-i", str(scratch / "cut.wav"), "-filter_complex", af, "-map", "0:v", "-map", "[o]",
                    "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "160k",
                    "-t", f"{dur}", "-movflags", "+faststart", str(out)], check=True)
    print(out, round(dur, 2), "s", "black at", round(tb, 2), "logo at", round(tl, 2), "counter ends", grow[end - 1], "tallest shown", round(tall, 2))


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 0)
