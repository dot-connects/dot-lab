"""Cut the Mung Village reel from reelcap.mjs takes: clean frames, one line of text per shot, one unbroken sound track.

python tools/reelcut.py <scratch dir with takes> <out.mp4> <play take> <count take>
Shots (operator 12-02 + cozy-game promo research): wide village -> push in on the sitter -> back out to the one tree ->
Santa's gift -> hang it -> a slow walk through the village -> countdown 10..7 (no lighting, no fireworks) -> title over the last frame.
Text sits between y 270 and 1250 (Reels covers the top ~14% and bottom ~35%); the sound is the game's own, re-rendered
once over the whole cut (tools/sndmix.mjs) so the music-box carol does not restart at each cut.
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
    pm = dict(json.loads((play / "marks.json").read_text()))
    ptimes = json.loads((play / "times.json").read_text())
    ktimes = json.loads((count / "times.json").read_text())
    psnd = json.loads((play / "sound.json").read_text())["snd"]
    ksnd = json.loads((count / "sound.json").read_text())["snd"]
    # countdown: stop just before the 6 (chimes ring at each number; the first one in the take is the 10)
    chimes = [e[0] for e in ksnd if e[1] == "sfx" and e[2] == "chime" and e[0] >= ktimes[0] - 1.2]
    k_end = next(i for i, t in enumerate(ktimes) if t >= chimes[0] + 3.95)

    T = (lambda a, b, size=76: [(a, size, CREAM)] + ([(b, size, GOLD)] if b else []))
    segs = [  # (take, first frame, last frame, caption)
        (pn, pm["wide"], pm["push"] - 1, [("멍", 170, GOLD), ("아무것도 안 하고 가만히", 60, CREAM)]),
        (pn, pm["push"], pm["crowd"] - 1, T("가만히 있으면", "내 1분이 트리로 가요")),
        (pn, pm["crowd"], pm["santa"] - 1, T("모두의 멍이 모여", "트리 한 그루가 자라요")),
        (pn, pm["santa"], pm["hang"] - 1, T("산타가 장식을", "하나 줘요")),
        (pn, pm["hang"], pm["walk"] - 1, T("마음에 드는 곳에", "걸어요")),
        (pn, pm["walk"], len(ptimes), T("눈 오는 마을을", "천천히 걸어요")),
        (kn, 1, k_end, T("12월 25일 0시,", "트리에 불이 켜져요")),
    ]
    frames = scratch / "cut"
    frames.mkdir(exist_ok=True)
    for f in frames.glob("*.jpg"):
        f.unlink()
    n, clock, events = 0, 0.0, [[0.0, "toggle"]]
    takes = {pn: (play, ptimes, psnd), kn: (count, ktimes, ksnd)}
    last = None
    for name, a, b, lines in segs:
        d, times, snd = takes[name]
        # this shot's sound calls, moved onto the reel clock (the toggle stays the single one at 0)
        t_a, t_b = times[a - 1] - 1 / FPS, times[b - 1]
        events += [[clock + e[0] - t_a] + e[1:] for e in snd if t_a <= e[0] < t_b and e[1] != "toggle"]
        layer, k = caption(lines), b - a + 1
        for i in range(a, b + 1):
            im = Image.open(d / "f" / f"{i:05d}.jpg").convert("RGBA").resize((W, H))
            j = i - a
            alpha = max(0.0, min(1.0, (j - 3) / 8, (k - 1 - j) / 8))   # each line eases in after its cut, out before the next
            lay = layer.copy()
            lay.putalpha(lay.getchannel("A").point(lambda v: int(v * alpha)))
            im.alpha_composite(lay)
            last = im
            n += 1
            im.convert("RGB").save(frames / f"{n:05d}.jpg", quality=93)
        clock += k / FPS
    # end: the last countdown frame dims, the title and the address come up (2 s, the fire keeps going)
    title = caption([("멍빌리지", 120, GOLD), ("mung.dotconnects.kr", 54, CREAM), ("설치·가입 없이 폰 브라우저에서", 44, CREAM)], 640)
    for j in range(60):
        u = min(1.0, j / 12)
        im = ImageEnhance.Brightness(last.convert("RGB")).enhance(1 - 0.72 * u).convert("RGBA")
        lay = title.copy()
        lay.putalpha(lay.getchannel("A").point(lambda v: int(v * u)))
        im.alpha_composite(lay)
        n += 1
        im.convert("RGB").save(frames / f"{n:05d}.jpg", quality=93)
    dur = n / FPS
    (scratch / "cut-events.json").write_text(json.dumps(events))
    subprocess.run(["node", str(HERE / "sndmix.mjs"), str(scratch / "cut-events.json"), str(dur + 0.5), str(scratch / "cut.wav")], check=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-threads", "2", "-framerate", str(FPS), "-i", str(frames / "%05d.jpg"),
                    "-i", str(scratch / "cut.wav"), "-af", f"loudnorm=I=-16:TP=-1.5,afade=t=in:d=0.3,afade=t=out:st={dur - 1.5}:d=1.5",
                    "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "160k",
                    "-t", f"{dur}", "-movflags", "+faststart", str(out)], check=True)
    print(out, round(dur, 2), "s")


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3], sys.argv[4])
