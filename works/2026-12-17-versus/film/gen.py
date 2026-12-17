"""Paid Replicate calls for the versus film. Run with content-system's venv (token via its env reader, never printed).
Usage: gen.py key <shot> | gen.py clip <shot>
key  = nano-banana keyframe drawn with k1.jpg as character reference -> <shot>.jpg
clip = Seedance 2.0 fast image-to-video from <shot>.jpg -> <shot>.mp4
Every call is appended to spend.jsonl with its estimated USD; stops at the approved cap."""
import base64, json, sys
from pathlib import Path
from content_system.replicate import run, download

HERE = Path(__file__).parent
CAP = 6.00                        # operator-approved ceiling for the whole film, test included (2026-12-17)
# ponytail: rates are estimates (Replicate pages render prices client-side); check the billing page after the film
IMG_USD, VID_USD_PER_S = 0.04, 0.12

STYLE = ("Still frame from a big-budget 3D animated feature film, stylized characters with exaggerated proportions, "
         "cinematic rim lighting, haze, night arena octagon cage under one hard white spotlight. ")
BATTER = "the tall lean baseball slugger in the white pinstripe number 17 uniform and navy batting helmet, holding a wooden bat"
FIGHTER = "the enormous heavyweight MMA fighter with dark brown skin, black shorts and small red gloves"
NOFACE = (" Same two characters as the reference image. Both faces are always hidden: in black shadow under the brow or "
          "helmet, or turned away from camera. No text, no letters, no logos, no watermark. Vertical composition.")
MNOFACE = " Faces stay hidden in shadow or turned away for the whole shot. No text on screen."

# shot -> (keyframe prompt or None to reuse an existing jpg, motion prompt, seconds)
SHOTS = {
    "s1": (None, "Slow push-in on the standoff. The fighter rolls his huge shoulders, the slugger slowly raises the bat higher. "
           "Dust drifts in the spotlight. Low murmur of a crowd, heartbeat-like drum." + MNOFACE, 4),
    "s2": ("Side view, " + FIGHTER + " lunging forward and landing a looping right hook on the shoulder of " + BATTER +
           ", the slugger knocked half a step back, sweat spraying.",
           "The fighter's hook lands on the slugger's shoulder, the slugger stumbles back two steps but keeps hold of the bat "
           "and finds his footing. Heavy thud, crowd gasps." + MNOFACE, 4),
    "s3": ("Low angle from behind " + BATTER + ", feet planted, bat drawn back, about to swing at " + FIGHTER +
           " who is stepping in with his guard up.",
           "The slugger uncoils a full-power swing; in extreme slow motion the bat sinks into the fighter's ribs, his whole "
           "side ripples like jelly, sweat drops hang in the air. Then normal speed, the fighter winces and backs off. "
           "Deep wooden thump." + MNOFACE, 5),
    "s4": ("Medium shot, " + FIGHTER + " throwing a fast jab while " + BATTER + " blocks it with the bat held across his body.",
           "Fast exchange: the fighter throws jab after jab, the slugger blocks with the bat, ducks one, then pokes the bat "
           "handle into the fighter's belly. Quick handheld camera. Gloves slapping wood, crowd rising." + MNOFACE, 4),
    "s5": ("Very low angle, dramatic, " + BATTER + " at the top of a huge backswing, " + FIGHTER +
           " in front of him, tired, guard dropping.",
           "Final blow: the slugger whips the bat around into the fighter's midsection, extreme slow motion, a shockwave "
           "ring of dust bursts off the canvas, the fighter folds forward over the bat. Huge crack, the crowd erupts." + MNOFACE, 5),
    "s6": ("Ground-level shot across the canvas: " + FIGHTER + " falling face-down toward the mat, dust rising, " + BATTER +
           " a blurry silhouette standing behind.",
           "The fighter crashes face-down onto the canvas in slow motion, the mat bounces, dust rises and settles. He does not "
           "get up. Thump, then the crowd explodes." + MNOFACE, 4),
    "s7": ("From behind, " + BATTER + " standing alone under the spotlight with the bat resting on his shoulder, the number 17 "
           "on his back, the fighter lying on the canvas in the dark background, confetti starting to fall.",
           "The slugger slowly lifts the bat high above his head under the spotlight, confetti falls, the camera cranes up and "
           "away. Crowd roaring." + MNOFACE, 4),
}


def spent() -> float:
    log = HERE / "spend.jsonl"
    return sum(json.loads(l)["usd"] for l in log.read_text().splitlines()) if log.exists() else 0.0


def b64(p: Path) -> str:
    return "data:image/jpeg;base64," + base64.b64encode(p.read_bytes()).decode()


kind, shot = sys.argv[1], sys.argv[2]
key_prompt, motion, secs = SHOTS[shot]
usd = IMG_USD if kind == "key" else VID_USD_PER_S * secs
assert spent() + usd <= CAP, f"spend cap: {spent():.2f} of {CAP}"
if kind == "key":
    url, m = run("google/nano-banana", {"prompt": STYLE + key_prompt + NOFACE, "image_input": [b64(HERE / "k1.jpg")],
                                        "aspect_ratio": "9:16", "output_format": "jpg"}, timeout=180)
    (HERE / f"{shot}.jpg").write_bytes(download(url))
else:
    start = HERE / ("k1.jpg" if shot == "s1" else f"{shot}.jpg")
    url, m = run("bytedance/seedance-2.0-fast", {"prompt": "3D animated film. " + motion, "image": b64(start), "duration": secs,
                                                 "resolution": "720p", "aspect_ratio": "9:16", "generate_audio": True},
                 timeout=900, poll=8)
    (HERE / f"{shot}.mp4").write_bytes(download(url))
with (HERE / "spend.jsonl").open("a") as f:
    f.write(json.dumps({"kind": kind, "name": shot, "usd": usd, "url": url}) + "\n")
print(kind, shot, "ok", f"spent~{spent():.2f}")
