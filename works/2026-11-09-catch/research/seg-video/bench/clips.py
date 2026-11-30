"""The bench clips: trims each source window into ../clips/<name>.webm (kept, small) and samples frames at the app's
loop rate (10/3 fps) into ../frames/<name>/NNN.jpg at long side <= 1280 (the app's camera frame is 1280x720).
Run: .venv/Scripts/python.exe bench/clips.py   (needs ffmpeg; sources: ../raw (Commons originals) or ../../claw-media)."""
import os, subprocess, sys
from common import lowprio

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
CLAW = os.path.join(ROOT, "..", "claw-media")

# name: (source, start s, end s, kind) - kind = what the claw grabs (person | animal)
CLIPS = {
    "p_selfie": ("raw/Dev Jadiya at the Philharmonie de Paris for the Wikimania 2026 opening party.webm", 0.0, 6.5, "person"),
    "p_beach": ("raw/Dancers at a beachcamp site.webm", 10.0, 17.0, "person"),
    "p_salon": ("raw/Man walking parallel to mirrors in a hair salon, recording iPhone directed towards the mirrors.webm", 9.5, 15.5, "person"),
    "p_night": ("raw/Vespero en Hong Kong Island (2014) 02.webm", 3.0, 6.6, "person"),
    "p_sign": ("raw/Harper Finn's 'Dance Away These Days' In NZSL.webm", 0.0, 8.0, "person"),
    "p_walker": ("raw/Dog walking in the Mission in San Francisco.ogv", 10.0, 16.0, "person"),
    "a_dogwag": ("claw:dog-wag.webm", 0.0, 4.0, "animal"),
    "a_kitten": ("claw:kitten.webm", 4.0, 11.0, "animal"),
    "a_puppy": ("claw:puppy.webm", 7.0, 14.0, "animal"),
    "a_blackdog": ("raw/Dog walking in the Mission in San Francisco.ogv", 3.0, 9.0, "animal"),
    "a_blackcat": ("raw/Gatita negra Julio del 2012.ogv", 14.0, 20.0, "animal"),
    "a_guinea": ("raw/Guinea pigs - Japanese petting zoo - 2018 6 26.webm", 11.0, 16.0, "animal"),
    "a_hamster": ("raw/Hamster on a wheel.webm", 2.0, 9.0, "animal"),
}
FPS = "10/3"
if os.environ.get("ONLY"): CLIPS = {k: v for k, v in CLIPS.items() if k in os.environ["ONLY"].split(",")}   # bench subset


def src(path):
    return os.path.join(CLAW, path[5:]) if path.startswith("claw:") else os.path.join(ROOT, path)


if __name__ == "__main__":
    lowprio()
    names = sys.argv[1:] or list(CLIPS)
    os.makedirs(os.path.join(ROOT, "clips"), exist_ok=True)
    for n in names:
        s, t0, t1, _ = CLIPS[n]
        clip = os.path.join(ROOT, "clips", n + ".webm")
        if not os.path.exists(clip):
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", str(t0), "-to", str(t1), "-i", src(s), "-an",
                            "-vf", "scale='if(gt(iw,ih),min(1280,iw),-2)':'if(gt(iw,ih),-2,min(1280,ih))'",
                            "-c:v", "libvpx-vp9", "-crf", "30", "-b:v", "0", "-row-mt", "1", "-threads", "4", clip], check=True)
        out = os.path.join(ROOT, "frames", n); os.makedirs(out, exist_ok=True)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", clip, "-vf", f"fps={FPS}", "-q:v", "3", os.path.join(out, "%03d.jpg")], check=True)
        print(n, len(os.listdir(out)), "frames")
