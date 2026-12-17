"""Paid Replicate calls for the versus film test. Run with content-system's venv (token via its env reader, never printed).
Usage: gen.py img <name> | gen.py vid <name> <start_image>
Every call is appended to spend.jsonl with its estimated USD; stops at the approved cap."""
import base64, json, sys
from pathlib import Path
from content_system.replicate import run, download

HERE = Path(__file__).parent
CAP = 3.00                        # operator-approved ceiling (2026-12-17)
# ponytail: rates are estimates (Replicate pages render prices client-side); check the billing page after the test
EST = {"img": 0.04, "vid": 0.60}

STYLE = ("Still frame from a big-budget 3D animated feature film, stylized characters with exaggerated proportions, "
         "soft subsurface skin, cinematic rim lighting, shallow depth of field, haze in the air. ")
BATTER = ("a very tall lean baseball slugger, 193 cm, white home baseball uniform with thin navy pinstripes and a big navy "
          "number 17 on the back, navy batting helmet pulled low, holding a light wooden bat")
FIGHTER = ("an enormous heavyweight MMA fighter, 193 cm and 116 kg, huge rounded shoulders and thick neck, dark brown skin, "
           "black fight shorts, small red MMA gloves")
NOFACE = " Neither face is visible: faces are hidden in deep shadow, turned away, or covered. No text, no logos, no watermark."

IMAGES = {
    "k1": STYLE + "Night arena, an empty octagon fight cage lit by one hard white spotlight from above. In the foreground left, seen "
          "from behind over his shoulder, " + BATTER + " cocked high above his shoulder in a batting stance, the number 17 clearly "
          "visible on his back. Across the cage, facing him, " + FIGHTER + " raised in a tight guard, head lowered so the overhead "
          "spotlight leaves his whole face in black shadow under the brow. Tense standoff, low camera angle, vertical composition." + NOFACE,
    "k2": STYLE + "Night arena, octagon fight cage, one hard spotlight, dust and sweat droplets frozen mid-air. Side view, extreme "
          "slow motion moment: " + BATTER + ", mid full-power swing, the bat blurred, while " + FIGHTER + " throws a huge looping right "
          "hook at the same instant; the bat and the fist are about to collide in the centre of the frame. Both faces turned away "
          "from camera or lost in shadow. Vertical composition, dramatic." + NOFACE,
}
CLIPS = {
    "v1": ("3D animated film, continuous shot. The huge MMA fighter in red gloves charges forward across the cage. The tall "
           "baseball slugger in the white number 17 uniform steps in and whips the wooden bat around in a full-power swing. "
           "Extreme slow motion at the moment of impact: the bat smashes into the fighter's raised forearm, the bat cracks and "
           "splinters fly, sweat sprays, the fighter's whole body ripples and he staggers sideways. Then normal speed: the fighter "
           "shakes it off and raises his guard again. Faces stay hidden in shadow the whole time. Camera low, slowly pushing in. "
           "Arena crowd roar, a loud wooden crack on impact."),
}


def spend(kind: str, name: str, url: str) -> None:
    log = HERE / "spend.jsonl"
    with log.open("a") as f:
        f.write(json.dumps({"kind": kind, "name": name, "usd": EST[kind], "url": url}) + "\n")


def spent() -> float:
    log = HERE / "spend.jsonl"
    return sum(json.loads(l)["usd"] for l in log.read_text().splitlines()) if log.exists() else 0.0


kind, name = sys.argv[1], sys.argv[2]
assert spent() + EST[kind] <= CAP, f"spend cap: {spent():.2f} of {CAP}"
if kind == "img":
    url, m = run("google/nano-banana", {"prompt": IMAGES[name], "aspect_ratio": "9:16", "output_format": "jpg"}, timeout=180)
    (HERE / f"{name}.jpg").write_bytes(download(url))
else:
    start = HERE / sys.argv[3]
    img = "data:image/jpeg;base64," + base64.b64encode(start.read_bytes()).decode()
    url, m = run("bytedance/seedance-2.0-fast", {"prompt": CLIPS[name], "image": img, "duration": 5, "resolution": "720p",
                                                 "aspect_ratio": "9:16", "generate_audio": True}, timeout=900, poll=8)
    (HERE / f"{name}.mp4").write_bytes(download(url))
spend(kind, name, url)
print(name, "ok", m, f"spent~{spent():.2f}")
