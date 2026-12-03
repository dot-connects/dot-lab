"""Cut the Mung Village reel from reelcap.mjs takes: clean frames, one line of text per shot, one unbroken sound track.

python tools/reelcut.py <scratch dir with takes> <out.mp4> <play take> <count take>
The play take is one unbroken shot (operator 12-03: the cuts were choppy), so its "shots" only change the caption:
wide village -> push in on the sitter -> back out to the one tree -> walk to Santa, the gift -> hang it -> a snowball
fight -> walk in among villagers and fluffs. The count take starts on a walk seen the same way (my back, the same
distance), so the one cut is a dissolve from me walking into me walking; then the countdown 10..1, and on 0 (no
lighting, no fireworks) the logo and the title over the opening view.
Text sits between y 270 and 1250 (Reels covers the top ~14% and bottom ~35%); the sound is the game's own, re-rendered
once over the whole cut (tools/sndmix.mjs) so the music-box carol does not restart at the cut.
"""
import json
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageEnhance, ImageFilter, ImageFont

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


def main(scratch: Path, out: Path, pn: str, kn: str) -> None:
    play, count = scratch / pn, scratch / kn
    load = lambda d, f: json.loads((d / f).read_text())
    pm, km = dict(load(play, "marks.json")), dict(load(count, "marks.json"))
    ptimes, ktimes = load(play, "times.json"), load(count, "times.json")
    psnd, ksnd = load(play, "sound.json")["snd"], load(count, "sound.json")["snd"]
    pframe = lambda i: Image.open(play / "f" / f"{i:05d}.jpg").convert("RGB").resize((W, H))
    kframe = lambda i: Image.open(count / "f" / f"{i:05d}.jpg").convert("RGB").resize((W, H))

    # the one cut: WALK_S into the play take's walk, dissolve into the start of the count take's walk
    WALK_S, D, DT, TITLE = 2.8, 14, 12, 72
    a0, cut = pm["wide"], min(pm["walk"] + round(WALK_S * FPS), len(ptimes) - D // 2)
    kcut = km["walk"] + D // 2 + 1
    print("cut: play", cut, "-> count", kcut)
    k_end = len(ktimes)   # the take stops as the 1 goes out: that is 0
    src = [("p", i) for i in range(a0, cut - D // 2)]
    src += [("x", cut - D // 2 + k, kcut - D // 2 + k, (k + 1) / (D + 1)) for k in range(D)]
    n_cut = len(src) - D // 2   # the reel frame that shows count frame kcut
    src += [("k", i) for i in range(kcut + D // 2, k_end - DT // 2 + 1)]
    n_zero = len(src) + DT // 2
    src += [("t", min(k_end, k_end - DT // 2 + 1 + k), k) for k in range(TITLE)]   # the title, over the opening view dimmed

    out_of = lambda mark: mark - a0   # play frame -> reel frame (0-based)
    T = (lambda a, b, size=76: [(a, size, CREAM)] + ([(b, size, GOLD)] if b else []))
    caps = [  # (first reel frame, caption); each runs to the next
        (0, [("멍", 170, GOLD), ("아무것도 안 하고 가만히", 60, CREAM)]),
        (out_of(pm["push"]), T("가만히 있으면", "내 1분이 트리로 가요")),
        (out_of(pm["crowd"]), T("모두의 멍이 모여", "트리 한 그루가 자라요")),
        (out_of(pm["santa"]), T("산타가 장식을", "하나 줘요")),
        (out_of(pm["hang"]), T("마음에 드는 곳에", "걸어요")),
        (out_of(pm["snow"]), T("눈덩이를 던지면", "주민들이 받아쳐요")),
        (out_of(pm["walk"]) + 12, T("주민들, 털뭉치들 사이를", "천천히 걸어요")),
        (n_cut + km["count"] - kcut, T("12월 25일 0시,", "트리에 불이 켜져요")),
        (n_zero - DT // 2, None),
    ]
    layers = [(f, caption(c) if c else None) for f, c in caps]
    # the end card: the logo mark (operator 12-03, design/logo/mark.png) in a circle, the wordmark set here under it
    title = caption([("멍빌리지", 120, GOLD), ("mung.dotconnects.kr", 54, CREAM), ("설치·가입 없이 폰 브라우저에서", 44, CREAM)], 820)
    S, MS = 300, 4   # the circle, and how much bigger its mask is drawn (smooth edge)
    mark = Image.open(HERE.parent / "design" / "logo" / "mark.png").convert("RGB").resize((S, S), Image.LANCZOS)
    mask = Image.new("L", (S * MS, S * MS), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, S * MS - 1, S * MS - 1), fill=255)
    ring = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(ring).ellipse(((W - S) // 2 - 5, 620 - S // 2 - 5, (W + S) // 2 + 4, 620 + S // 2 + 4), fill=CREAM + (255,))
    title.alpha_composite(ring)
    title.paste(mark, ((W - S) // 2, 620 - S // 2), mask.resize((S, S), Image.LANCZOS))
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
            u = min(1.0, (sp[2] + 1) / DT)
            bg = ImageEnhance.Brightness(pframe(a0 + sp[2])).enhance(0.3)
            im = Image.blend(kframe(sp[1]), bg, u * u * (3 - 2 * u)).convert("RGBA")
            im.alpha_composite(fade(title, min(1.0, sp[2] / (DT + 4))))
        ci = max(i for i, (f, _) in enumerate(layers) if f <= n)
        if layers[ci][1] is not None:
            j, k = n - layers[ci][0], layers[ci + 1][0] - layers[ci][0]
            alpha = max(0.0, min(1.0, (j - 3) / 8, (k - 1 - j) / 8))   # each line eases in, and out before the next
            im = im.convert("RGBA")
            im.alpha_composite(fade(layers[ci][1], alpha))
        im.convert("RGB").save(frames / f"{n + 1:05d}.jpg", quality=93)
    dur = len(src) / FPS
    # the sound calls of what is on screen, moved onto the reel clock: the play take up to the cut, the count take after
    # it, one toggle at 0 (so the carol never restarts) and one more chime as the title lands on 0
    p0, pc, kc = ptimes[a0 - 1] - 1 / FPS, ptimes[cut - 1], ktimes[kcut - 1]
    events = [[e[0] - p0] + e[1:] for e in psnd if p0 <= e[0] < pc and e[1] != "toggle"]
    events += [[n_cut / FPS + e[0] - kc] + e[1:] for e in ksnd if e[0] >= kc and e[1] != "toggle"]
    events = [[0.0, "toggle"]] + sorted(events + [[n_zero / FPS, "sfx", "chime"]], key=lambda e: e[0])
    (scratch / "cut-events.json").write_text(json.dumps(events))
    subprocess.run(["node", str(HERE / "sndmix.mjs"), str(scratch / "cut-events.json"), str(dur + 0.5), str(scratch / "cut.wav")], check=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-threads", "2", "-framerate", str(FPS), "-i", str(frames / "%05d.jpg"),
                    "-i", str(scratch / "cut.wav"), "-af", f"loudnorm=I=-16:TP=-1.5,afade=t=in:d=0.3,afade=t=out:st={dur - 1.5}:d=1.5",
                    "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "160k",
                    "-t", f"{dur}", "-movflags", "+faststart", str(out)], check=True)
    print(out, round(dur, 2), "s", "zero at", round(n_zero / FPS, 2))


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3], sys.argv[4])
