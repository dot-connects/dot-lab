"""frames (948, from t = 0.4 s) + 1.5 s hold + music -> v2/reel.mp4, posters, the series-framed cut, music previews.

    python encode.py reel [CRF]     v2/reel.mp4 + reel-poster.jpg
    python encode.py framed         v2/reel-framed.mp4 (scripts/series_frame.py, manifest "series") + poster
    python encode.py music          33 s mp3 previews of the three candidates
Pinned to logical CPUs 6-7 at BelowNormal, ffmpeg -threads 2 (heavy-job rule).
"""
import ctypes, os, shutil, subprocess, sys

k32 = ctypes.windll.kernel32
h = k32.GetCurrentProcess()
k32.SetProcessAffinityMask(h, 0xC0)
k32.SetPriorityClass(h, 0x4000)

HERE = os.path.dirname(os.path.abspath(__file__))
V2 = os.path.dirname(HERE)
LAB = os.path.abspath(os.path.join(V2, "..", "..", "..", "..", ".."))   # dot-lab
MIXKIT = r"C:\DC\DD\content-system\private-assets\music-candidates"
run = lambda a: subprocess.run(["ffmpeg", "-hide_banner", "-y", "-loglevel", "error", "-threads", "2", *a], check=True)


def reel(crf: str = "20") -> None:
    out = os.path.join(V2, "reel.mp4")
    run(["-framerate", "30", "-i", os.path.join(V2, "reel", "frames", "f%04d.jpg"), "-i", os.path.join(V2, "music", "a-bright-bed.wav"),
         "-vf", "crop=1080:1920:0:0,tpad=stop_mode=clone:stop_duration=1.5,noise=alls=2:allf=t,format=yuv420p",
         "-c:v", "libx264", "-preset", "slow", "-crf", crf, "-r", "30", "-af", "volume=-0.6dB", "-c:a", "aac", "-b:a", "192k", "-ar", "48000",
         "-t", "33.1", "-movflags", "+faststart", out])
    run(["-ss", "3.0", "-i", out, "-frames:v", "1", "-q:v", "3", os.path.join(V2, "reel-poster.jpg")])
    print(out, os.path.getsize(out) // 1024, "KB")


def framed() -> None:
    sys.path.insert(0, os.path.join(LAB, "scripts"))
    import series_frame as sf
    orig = sf.load
    sf.load = lambda k: {**orig(k), "src": os.path.join(V2, "reel.mp4")}   # frame the v2 cut without touching manifest "media"
    sf.build("2026-11-09-standby")
    out = os.path.join(V2, "reel-framed.mp4")
    shutil.move(os.path.join(V2, "framed-v1.mp4"), out)
    run(["-ss", "3.0", "-i", out, "-frames:v", "1", "-q:v", "3", os.path.join(V2, "reel-framed-poster.jpg")])
    print(out, os.path.getsize(out) // 1024, "KB")


def music() -> None:
    m = os.path.join(V2, "music")
    run(["-i", os.path.join(m, "a-bright-bed.wav"), "-b:a", "160k", os.path.join(m, "a-bright-bed.mp3")])
    for src, dst in (("mixkit-michael-ramir-c-coffee-or-tea-1168.mp3", "b-coffee-or-tea.mp3"), ("mixkit-lily-j-lo-fi-01-763.mp3", "c-lo-fi-01.mp3")):
        run(["-i", os.path.join(MIXKIT, src), "-t", "33.1", "-af", "afade=t=in:d=0.3,afade=t=out:st=31.6:d=1.5,loudnorm=I=-16:TP=-1.5", "-b:a", "160k", os.path.join(m, dst)])
    print(os.listdir(m))


if __name__ == "__main__":
    {"reel": lambda: reel(*sys.argv[2:3]), "framed": framed, "music": music}[sys.argv[1]]()
