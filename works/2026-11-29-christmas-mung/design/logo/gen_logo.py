"""Mung Village logo mark candidates via Codex image generation, same call as reel/gen.py. usage: python gen_logo.py <id...>"""
import json, shutil, subprocess, sys, tempfile, time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

OUT = Path(__file__).parent
GEN = Path.home() / ".codex" / "generated_images"
CODEX = shutil.which("codex.cmd") or shutil.which("codex")

COMMON = ("Logo mark for 'Mung Village', a cosy 3D web game: a snowy Christmas village at night where everyone sits still, "
  "zones out by a campfire and together grows one giant Christmas tree. The mascot is NOT an animal: a chubby egg-shaped "
  "rice-cake creature covered in short soft felt fur, light warm grey #cfcac3, stubby little arms and feet, two short "
  "horizontal dash eyes in dark brown #3b3331, no nose, no ears, wearing a red knitted scarf #c2463b. "
  "Style: soft matte needle-felt 3D toy, rounded, gentle rim light, calm and sleepy mood, not glossy. "
  "Colours: deep night-blue background graded #0f1830 to #2a3560, snow white #f7f5f1, pine green #4f8f6c, star gold "
  "#f4c64e, campfire orange #ff8a3d as the only warm glow. A few soft out-of-focus snowflakes. "
  "It is used as a round profile picture at 110 pixels: ONE big silhouette, the whole subject inside the central circle "
  "(middle 70% of the canvas), nothing important in the corners, few shapes, strong light-on-dark contrast. "
  "Square 1:1 full-bleed: the background reaches all four edges; do NOT draw a circle, badge, border or rounded icon shape. "
  "No text, letters or numbers. No dog, cat or other animal, no humans, no existing brand logos.")
IDEAS = {
  "face": "Extreme close-up: the mascot's face and scarf fill the circle, eyes closed in a calm doze, a small cap of fresh snow piled on top of its head.",
  "fire": "The mascot sits facing us, seen whole, lit from below by a tiny campfire in front of it; its warm orange glow on the grey fur is the only light.",
  "star": "The mascot hugs a big glowing gold five-point star, as large as its own body, against its chest; the star lights its face.",
  "tree": "Back view: the mascot sits small-shouldered in the snow, scarf tail behind, looking up at one simple chunky pine tree with a gold star, the two shapes overlapping as one silhouette.",
}

REDRAW = ("Use your image generation tool to create exactly one image, using the attached picture only as the reference for "
  "the character, pose and composition, then reply with one word: done.\n\n"
  "Redraw the attached scene as a simple LOGO MARK, not a 3D render: keep the same idea (a chubby egg-shaped grey rice-cake "
  "creature with two dash eyes and a red scarf, sitting in snow in front of a small pine tree with a gold star, a tiny campfire "
  "at its feet, night-blue background), but drop the felt texture, the fur, depth of field, bokeh and realistic lighting. "
  "Few shapes, clean edges, limited palette: night blue #1b2547, snow white #f7f5f1, body #d9d4cc, scarf red #c2463b, "
  "pine green #4f8f6c, star gold #f4c64e, fire orange #ff8a3d, line brown #3b3331. Must read as a round profile picture at "
  "48 pixels: everything inside the central circle. Square 1:1 full-bleed, background reaches all four edges, no circle, "
  "badge frame or border drawn, no text, letters or numbers.\nStyle: ")
STYLES = {
  "flat": "flat vector logo, solid colour fills only, no gradients, no outlines, a few simple snow dots, like a modern app logo.",
  "sticker": "cute sticker logo: thick even dark-brown outline around every shape, flat fills with one small soft highlight, a white sticker border around the whole character group only.",
  "crayon": "hand-drawn children's-book logo: slightly wobbly brown line, flat soft colour fills with a subtle paper grain, warm and handmade.",
  "soft": "simple 2D illustration logo with very soft shading (one shade per colour), rounded chunky shapes, a gentle warm glow around the fire only.",
}

def run(key: str) -> None:
    dest, started = OUT / f"{key}.png", time.time()
    prompt = f"Use your image generation tool to create exactly one image, then reply with one word: done.\n\n{COMMON}\nConcept: {IDEAS.get(key)}"
    args = [CODEX, "exec", "--json", "--sandbox", "read-only", "--config", 'approval_policy="never"',
            "--config", 'web_search="disabled"', "--skip-git-repo-check"]
    if key.startswith("fire-"):
        prompt = REDRAW + STYLES[key[5:]]
        args += ["-i", str(OUT / "fire.png")]
    args += ["-"]
    with tempfile.TemporaryDirectory() as cwd:
        p = subprocess.run(args, input=prompt, capture_output=True, text=True, encoding="utf-8", errors="replace", cwd=cwd, timeout=540)
    thread = next((json.loads(l).get("thread_id") for l in p.stdout.splitlines() if '"thread.started"' in l), None)
    imgs = [q for q in (GEN / thread).glob("*.png") if q.stat().st_mtime >= started - 5] if thread else []
    if not imgs:
        print("FAIL", key, p.returncode, p.stderr[-300:], flush=True); return
    shutil.copy(max(imgs, key=lambda q: q.stat().st_mtime), dest)
    print("ok", key, round(time.time() - started), "s", flush=True)

with ThreadPoolExecutor(4) as ex:
    list(ex.map(run, sys.argv[1:] or list(IDEAS)))
