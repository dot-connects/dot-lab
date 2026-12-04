"""Final outputs from v3/final/frames (948 x 1080x1920, 30 fps, from t = 0.4 s) + music-a.wav.

    python finalize.py jumps     frame-to-frame difference: where the picture jumps
    python finalize.py reel      -> final/reel.mp4 (+ poster)
    python finalize.py framed    -> final/reel-framed.mp4 (scripts/series_frame.py, manifest "series")
    python finalize.py check     -> final/_check.jpg: 24 frames read back from both mp4s, durations, streams
ffmpeg -threads 2, BelowNormal, CPUs 6-7 (heavy-job rule).
"""
import ctypes, glob, json, os, shutil, subprocess, sys
from PIL import Image, ImageChops, ImageStat

k32 = ctypes.windll.kernel32
h = k32.GetCurrentProcess()
k32.SetProcessAffinityMask(h, 0xC0)
k32.SetPriorityClass(h, 0x4000)

HERE = os.path.dirname(os.path.abspath(__file__))
FIN = os.path.join(HERE, "final")
LAB = os.path.abspath(os.path.join(HERE, "..", "..", "..", "..", ".."))
run = lambda a: subprocess.run(["ffmpeg", "-hide_banner", "-y", "-loglevel", "error", "-threads", "2", *a], check=True)


def jumps() -> None:
    fs = sorted(glob.glob(os.path.join(FIN, "frames", "f*.jpg")))
    prev, d = None, []
    for f in fs:
        im = Image.open(f).convert("L").resize((108, 192))
        d.append(0 if prev is None else ImageStat.Stat(ImageChops.difference(im, prev)).mean[0])
        prev = im
    json.dump(d, open(os.path.join(FIN, "_diff.json"), "w"))
    med = sorted(d)[len(d) // 2]
    print("frames", len(d), "median diff", round(med, 2))
    # a jump = a frame that differs far more than its neighbours do
    for i in range(2, len(d) - 2):
        near = max(d[i - 2], d[i - 1], d[i + 1], d[i + 2])
        if d[i] > 6 and d[i] > 2.2 * max(near, 1.0):
            print("jump at %.2f s (frame %d): %.1f vs neighbours %.1f" % (i / 30 + 0.4, i, d[i], near))


def reel(crf: str = "19") -> None:
    out = os.path.join(FIN, "reel.mp4")
    run(["-framerate", "30", "-i", os.path.join(FIN, "frames", "f%04d.jpg"), "-i", os.path.join(FIN, "music-a.wav"),
         "-vf", "crop=1080:1920:0:0,tpad=stop_mode=clone:stop_duration=1.5,noise=alls=2:allf=t,format=yuv420p",
         "-c:v", "libx264", "-preset", "slow", "-crf", crf, "-r", "30", "-af", "volume=-0.6dB", "-c:a", "aac", "-b:a", "192k", "-ar", "48000",
         "-t", "33.1", "-movflags", "+faststart", out])
    run(["-ss", "2.0", "-i", out, "-frames:v", "1", "-q:v", "3", os.path.join(FIN, "reel-poster.jpg")])
    print(out, os.path.getsize(out) // 1024, "KB")


def framed() -> None:
    sys.path.insert(0, os.path.join(LAB, "scripts"))
    import series_frame as sf
    orig = sf.load
    sf.load = lambda k: {**orig(k), "src": os.path.join(FIN, "reel.mp4")}
    sf.build("2026-11-09-standby")
    out = os.path.join(FIN, "reel-framed.mp4")
    shutil.move(os.path.join(FIN, "framed-v1.mp4"), out)
    run(["-ss", "2.0", "-i", out, "-frames:v", "1", "-q:v", "3", os.path.join(FIN, "reel-framed-poster.jpg")])
    print(out, os.path.getsize(out) // 1024, "KB")


def check() -> None:
    for name in ("reel.mp4", "reel-framed.mp4"):
        p = os.path.join(FIN, name)
        info = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_name,width,height,avg_frame_rate,nb_frames,duration", "-of", "csv=p=0", p], capture_output=True, text=True).stdout
        print(name, os.path.getsize(p) // 1024, "KB |", info.replace("\n", " | "))
        tmp = os.path.join(FIN, "_chk"); shutil.rmtree(tmp, ignore_errors=True); os.makedirs(tmp)
        run(["-i", p, "-vf", "fps=24/33.1,scale=270:480", os.path.join(tmp, "c%02d.jpg")])   # 24 frames spread over the whole film
        fs = sorted(glob.glob(os.path.join(tmp, "*.jpg")))
        sheet = Image.new("RGB", (270 * 12, 480 * 2))
        for i, f in enumerate(fs[:24]):
            sheet.paste(Image.open(f), (270 * (i % 12), 480 * (i // 12)))
        sheet.save(os.path.join(FIN, "_check-" + name.replace(".mp4", ".jpg")), quality=86)
        print(" read back", len(fs), "frames")
        shutil.rmtree(tmp, ignore_errors=True)


if __name__ == "__main__":
    {"jumps": jumps, "reel": lambda: reel(*sys.argv[2:3]), "framed": framed, "check": check}[sys.argv[1]]()
