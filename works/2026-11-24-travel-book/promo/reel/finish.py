"""Frames + music + sound -> reel-a.mp4 / reel-c.mp4 (1080x1920, 30 fps, H.264 + AAC), A through the series frame,
then a check sheet (one frame per 0.5 s). Run from anywhere: python finish.py [a] [c]"""
import pathlib, shutil, subprocess, sys
from PIL import Image, ImageDraw

HERE = pathlib.Path(__file__).resolve().parent
PROMO = HERE.parent
MUS = PROMO / "music"
DUR = 18.0
# (file, start s) per sound; music = (file, starts at s, fade-in s, volume)
SFX = {
    "a": [("tap", 2.4), ("tap", 2.9), ("paper", 7.0), ("paper", 9.4), ("tap", 11.95), ("tap", 12.7)],
    "c": [("tok", 0.25), ("tok", 3.2), ("tok", 3.6), ("tok", 4.7), ("tok", 5.2), ("tok", 8.9), ("tok", 10.0), ("paper", 12.1), ("paper", 13.4)],
}
MUSIC = {"a": ("owies-ukulele-1072.mp3", 0.0, 0.3, 1.25), "c": ("happy-home-801.mp3", 8.5, 0.8, 0.55)}


def ff(*a: str) -> None:
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-threads", "2", *a], check=True)


def mux(k: str) -> pathlib.Path:
    mf, at, fin, vol = MUSIC[k]
    ins = ["-framerate", "30", "-i", str(HERE / f"frames-{k}" / "f%04d.jpg"), "-i", str(MUS / mf)]
    for name, _ in SFX[k]:
        ins += ["-i", str(MUS / f"{name}.wav")]
    ms = int(at * 1000)
    fc = [f"[1:a]atrim=0:{DUR - at},asetpts=PTS-STARTPTS,volume={vol},afade=t=in:d={fin},afade=t=out:st={DUR - at - 1.2}:d=1.2,adelay={ms}|{ms}[m]"]
    labs = ["[m]"]
    for i, (name, s) in enumerate(SFX[k]):
        d = int(s * 1000)
        fc.append(f"[{i + 2}:a]volume={0.5 if name == 'tok' else 0.35 if name == 'paper' else 0.4},adelay={d}|{d}[s{i}]")
        labs.append(f"[s{i}]")
    fc.append(f"{''.join(labs)}amix=inputs={len(labs)}:normalize=0,apad,atrim=0:{DUR},alimiter=limit=0.9[a]")
    out = HERE / f"reel-{k}.mp4"
    ff(*ins, "-filter_complex", ";".join(fc), "-map", "0:v", "-map", "[a]", "-t", str(DUR),
       "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p", "-r", "30",
       "-c:a", "aac", "-b:a", "192k", "-ar", "44100", "-movflags", "+faststart", str(out))
    return out


def sheet(src: pathlib.Path, dst: pathlib.Path) -> None:
    tmp = HERE / "_sheet"; shutil.rmtree(tmp, ignore_errors=True); tmp.mkdir()
    ff("-i", str(src), "-vf", "fps=2,scale=180:-1", str(tmp / "s%03d.jpg"))
    fs = sorted(tmp.glob("*.jpg")); w, h = Image.open(fs[0]).size; cols = 12
    im = Image.new("RGB", (cols * w, -(-len(fs) // cols) * h), "white")
    for i, f in enumerate(fs):
        x = Image.open(f); ImageDraw.Draw(x).text((4, 4), f"{i / 2:.1f}", fill="red"); im.paste(x, ((i % cols) * w, (i // cols) * h))
    im.save(dst, quality=85); shutil.rmtree(tmp)


if __name__ == "__main__":
    for k in sys.argv[1:] or ["a", "c"]:
        inner = mux(k)
        if k == "a":
            subprocess.run([sys.executable, str(PROMO.parents[2] / "scripts" / "series_frame.py"), "2026-11-24-travel-book"], check=True)
            final = PROMO / "reel-a.mp4"; shutil.copyfile(HERE / "framed-v1.mp4", final)
        else:
            final = PROMO / "reel-c.mp4"; shutil.copyfile(inner, final)
        sheet(final, HERE / f"check-{k}.jpg")
        print(final)
