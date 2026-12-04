"""rec/*.mp4 -> reel/a/<clip>/NNNN.jpg (30 fps) + reel/a/t/<clip>.jpg (wall stills) + reel/a/clips.json.

    python prep.py            every clip in rec/
The start of the change inside a clip (a swipe, the night turn) is found by frame difference and stored as "s".
"""
import glob, json, os, shutil, subprocess, sys
from PIL import Image, ImageChops, ImageStat

HERE = os.path.dirname(os.path.abspath(__file__))
V2 = os.path.dirname(HERE)
REC, A = os.path.join(V2, "rec"), os.path.join(V2, "reel", "a")
PORTRAIT = {"s_port", "settings"}      # recorded upright; s_port is stored turned 90° clockwise for the rotated hero phone
STILL = ("s_fold", "s_flip", "settings", "n_day", "n_night")
CROP = {n: (1080, 1707, 0, 346) for n in ("n_cover", "n_day", "n_night")}   # 950x1502 override letterboxed in the 1080x2400 panel
CHANGE = ("sw", "n_cover")  # clips whose change start matters
# one board through the themes, then other layouts: [clip, backdrop tint]
LOOKS = [["th_iphone", "#f0b070"], ["th_daypaper", "#d9c9a8"], ["th_sky", "#8f8fd8"], ["th_radio", "#c9c2b4"], ["th_neon", "#ff5edb"],
         ["th_moodlight", "#c9905a"], ["th_terminal", "#5fe08a"], ["th2_daypaper", "#d9c9a8"], ["th2_sky", "#8f8fd8"], ["th2_iphone", "#f0b070"]]
NBR = [["th_daypaper", "th_sky", "th2_daypaper", "th_radio"], ["th_sky", "th_neon", "th2_sky", "th_moodlight"]]
TILE_OK = {"f_digital", "f_relief_square", "f_big_analog", "f_fade", "f_glass_photo", "f_modular", "f_analog", "f_flip", "f_split", "f_sticker", "f_lcd"}


def run(*a: str) -> None:
    subprocess.run(["ffmpeg", "-hide_banner", "-y", "-loglevel", "error", "-threads", "2", *a], check=True)


def main() -> None:
    os.makedirs(os.path.join(A, "t"), exist_ok=True)
    clips: dict = {}
    for mp4 in sorted(glob.glob(os.path.join(REC, "*.webm")) + [os.path.join(REC, n + ".png") for n in STILL if os.path.exists(os.path.join(REC, n + ".png"))]):
        name = os.path.splitext(os.path.basename(mp4))[0]
        if name.startswith("_"):
            continue
        d = os.path.join(A, name)
        if not os.path.isdir(d) or os.path.getmtime(mp4) > os.path.getmtime(d):
            shutil.rmtree(d, ignore_errors=True); os.makedirs(d)
            if mp4.endswith(".png"):   # a screenshot stands in as a one-frame clip (fold / flip sizes)
                im = Image.open(mp4).convert("RGB"); im.thumbnail((1200, 1200), Image.LANCZOS); im.save(os.path.join(d, "0000.jpg"), quality=90)
            else:
                # the emulator recorder gives the 1080x2400 panel with the camera hole drawn in: paint the hole over, crop a
                # letterboxed size override, then turn landscape clips upright
                vf = "fps=30,delogo=x=494:y=22:w=92:h=92"
                if name in CROP:
                    vf = "fps=30,crop=%d:%d:%d:%d" % CROP[name]
                if name in PORTRAIT:
                    vf += ",scale=540:-2:flags=lanczos" + (",transpose=1" if name == "s_port" else "")
                else:
                    vf += ",transpose=2,scale=1200:-2:flags=lanczos"
                run("-i", mp4, "-vf", vf, "-start_number", "0", "-q:v", "3", os.path.join(d, "%04d.jpg"))
        fs = sorted(glob.glob(os.path.join(d, "*.jpg")))
        w, h = Image.open(fs[0]).size
        c = {"n": len(fs), "ar": round(w / h, 4)}
        if name.startswith(CHANGE):
            small = [Image.open(f).convert("L").resize((96, 48)) for f in fs]
            diff = [ImageStat.Stat(ImageChops.difference(small[i], small[i - 1])).mean[0] for i in range(1, len(small))]
            first = next((i for i, v in enumerate(diff) if v > 1.5), 0)
            c["s"] = round(max(0, first - 1) / 30, 3)
        clips[name] = c
        if name in TILE_OK or name.startswith("th"):   # operator 12-03: only the eleven liked faces + card screens anywhere in the edit
            Image.open(fs[min(len(fs) - 1, 20)]).resize((480, round(480 * h / w)), Image.LANCZOS).save(os.path.join(A, "t", name + ".jpg"), quality=85)
    tile = lambda n: f"a/t/{n}.jpg"
    clips["_tiles"] = [tile(n) for n in clips if os.path.exists(os.path.join(A, "t", n + ".jpg"))]
    clips["_looks"] = [l for l in LOOKS if l[0] in clips]
    clips["_nbr"] = [[tile(n) for n in row if n in clips] for row in NBR]
    json.dump(clips, open(os.path.join(A, "clips.json"), "w"), indent=0)
    print(len(clips) - 3, "clips;", len(clips["_tiles"]), "tiles;", {k: v.get("s") for k, v in clips.items() if isinstance(v, dict) and "s" in v})


if __name__ == "__main__":
    main()
