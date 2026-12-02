"""Cut the Mung Village reel from reelcap.mjs takes: frames + each take's own game sound, captions drawn on, end card.

python tools/reelcut.py <scratch dir with takes> <out.mp4> [play take] [count take]   (defaults p2 k3)
Plan A (Fable, operator 12-02): sit and gaze -> Santa's gift -> hang it -> a pet becomes a fluff -> countdown 10..7, no fireworks.
"""
import json
import subprocess
import sys
import wave
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

FPS = 30
W, H = 1080, 1920
BOLD = r"C:\Windows\Fonts\NotoSansKR-VF.ttf"
CREAM, GOLD, NAVY = (250, 244, 232), (255, 205, 80), (24, 32, 58)


def font(size: int, weight: int) -> ImageFont.FreeTypeFont:
    f = ImageFont.truetype(BOLD, size)
    f.set_variation_by_axes([weight])
    return f


def caption(lines: list[tuple[str, int, tuple]]) -> Image.Image:
    """One caption as an RGBA layer: centred lines with a soft dark glow so it reads over snow and sky."""
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    y = 410   # under the HUD pills (fire timer at ~290-330)
    boxes = []
    for text, size, colour in lines:
        f = font(size, 800 if size >= 70 else 600)
        w = d.textlength(text, font=f)
        boxes.append(((W - w) / 2, y, text, f, colour))
        y += int(size * 1.35)
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    g = ImageDraw.Draw(glow)
    for x, yy, text, f, _ in boxes:
        g.text((x, yy), text, font=f, fill=(10, 14, 30, 210))
    glow = glow.filter(ImageFilter.GaussianBlur(14))
    layer.alpha_composite(glow)
    for x, yy, text, f, colour in boxes:
        d.text((x, yy), text, font=f, fill=colour + (255,))
    return layer


def take(scratch: Path, name: str) -> tuple[list[float], float, wave.Wave_read]:
    times = json.loads((scratch / name / "times.json").read_text())
    t0 = json.loads((scratch / name / "sound.json").read_text())["t0"]
    return times, t0, wave.open(str(scratch / name / "sound.wav"))


def main(scratch: Path, out: Path, pn: str = "p2", kn: str = "k3") -> None:
    play, count = scratch / pn, scratch / kn
    pm = dict(json.loads((play / "marks.json").read_text()))
    p_end = len(json.loads((play / "times.json").read_text()))
    # count take: frame where the 6 would appear = the 5th chime after the "10" (chimes at each number)
    kt, kt0, _ = take(scratch, kn)
    chimes = [e[0] - kt0 for e in json.loads((count / "sound.json").read_text())["snd"] if e[1] == "sfx" and e[2] == "chime"]
    first = next(c for c in chimes if c >= kt[0] - kt0 - 1.2)
    cut6 = first + 3.95
    k_end = next(i for i, t in enumerate(kt) if t - kt0 >= cut6)

    # (take, first frame 1-based, last frame, caption lines)
    M = ("멍 (mung)", 120, GOLD)
    segs = [
        (pn, pm["sit"], pm["sit"] + 74, [M, ("Korean for staring at nothing.", 50, CREAM)]),
        (pn, pm["sit"] + 75, pm["sit"] + 179, [("Stop tapping.", 72, CREAM), ("You sit.", 72, GOLD)]),
        (pn, pm["sit"] + 180, pm["sit"] + 299, [("Your minute", 72, CREAM), ("goes into the tree.", 72, GOLD)]),
        (pn, pm["santa"], pm["bag"] - 1, [("Santa has one", 72, CREAM), ("for you.", 72, GOLD)]),
        (pn, pm["bag"], pm["hang"] - 1, []),   # the bag/ornament sheet is white: no caption over it
        (pn, pm["hang"], pm["booth"] - 1, [("Hang it", 72, CREAM), ("anywhere.", 72, GOLD)]),
        (pn, pm["booth"], p_end, [("One photo of your pet.", 64, CREAM), ("It moves in.", 72, GOLD)]),
        (kn, 1, k_end, [("Lights on at midnight,", 64, CREAM), ("Dec 25.", 72, GOLD)]),
    ]
    frames = scratch / "cut"
    frames.mkdir(exist_ok=True)
    for f in frames.glob("*.jpg"):
        f.unlink()
    pcm = bytearray()
    n = 0
    for name, a, b, lines in segs:
        times, t0, wav = take(scratch, name)
        layer = caption(lines)
        k = b - a + 1
        for i in range(a, b + 1):
            im = Image.open(scratch / name / "f" / f"{i:05d}.jpg").convert("RGBA").resize((W, H))
            j = i - a
            alpha = min(1.0, j / 6, (k - 1 - j) / 6) if k > 12 else 1.0   # 0.2 s fade in/out per caption
            lay = layer.copy()
            lay.putalpha(lay.getchannel("A").point(lambda v: int(v * alpha)))
            im.alpha_composite(lay)
            n += 1
            im.convert("RGB").save(frames / f"{n:05d}.jpg", quality=93)
        # this segment's sound: from the frame before the first to the last frame, in that take's sound clock
        sr = wav.getframerate()
        s0 = max(0, int(round((times[a - 1] - t0 - 1 / FPS) * sr)))
        cnt = int(round(k * sr / FPS))
        wav.setpos(min(s0, wav.getnframes() - 1))
        chunk = bytearray(wav.readframes(cnt))
        chunk += bytes(cnt * 4 - len(chunk))
        fade = int(sr * 0.03)   # 30 ms each side so cuts do not click
        import array
        arr = array.array("h", chunk)
        for s in range(fade):
            g = s / fade
            for c in (0, 1):
                arr[s * 2 + c] = int(arr[s * 2 + c] * g)
                arr[(cnt - 1 - s) * 2 + c] = int(arr[(cnt - 1 - s) * 2 + c] * g)
        pcm += arr.tobytes()
    # end card: 1.6 s, the address, while the last chime rings out
    card = Image.new("RGB", (W, H), NAVY)
    d = ImageDraw.Draw(card)
    for text, size, colour, y in (("Mung Village", 92, GOLD, 760), ("mung.dotconnects.kr", 58, CREAM, 900), ("no app, no sign-up", 42, (176, 186, 210), 990)):
        f = font(size, 800 if size > 50 else 500)
        d.text(((W - d.textlength(text, font=f)) / 2, y), text, font=f, fill=colour)
    for _ in range(48):
        n += 1
        card.save(frames / f"{n:05d}.jpg", quality=93)
    sr = 48000
    tail = 48 * sr // FPS
    pcm += bytes(tail * 4)
    with wave.open(str(scratch / "cut.wav"), "wb") as w:
        w.setnchannels(2); w.setsampwidth(2); w.setframerate(sr); w.writeframes(bytes(pcm))
    dur = n / FPS
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-threads", "2", "-framerate", str(FPS), "-i", str(frames / "%05d.jpg"),
                    "-i", str(scratch / "cut.wav"), "-af", f"loudnorm=I=-16:TP=-1.5,afade=t=out:st={dur - 1.2}:d=1.2",
                    "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "160k",
                    "-t", f"{dur}", "-movflags", "+faststart", str(out)], check=True)
    print(out, round(dur, 2), "s")


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]), *sys.argv[3:5])
