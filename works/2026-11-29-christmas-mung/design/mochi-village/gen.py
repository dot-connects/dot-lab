"""Restyle village shots to the mochi-star look via Codex image edit. usage: python gen.py [key...]"""
import json, shutil, subprocess, sys, tempfile, time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
OUT = Path(__file__).parent; GEN = Path.home() / ".codex" / "generated_images"
CODEX = shutil.which("codex.cmd") or shutil.which("codex")
STYLE = ("The first attached image is a screenshot from our cozy 3D web game (a snowy Christmas village at night). The second "
         "attached image is the style reference: the new 'mochi star' on top of our tree, a plump, inflated shape with fully "
         "rounded edges, matte soft-clay surface, warm cream glow from inside. Redraw the FIRST image in that same 'mochi' "
         "style: every object becomes chubby and soft, corners and edges fully rounded and puffy like mochi or clay toys, no "
         "sharp edges, no thin sticks (make them thicker and rounded), matte surfaces, gentle soft shading, lights glow warmly "
         "from inside in cream #FFF1B8 and peach #FFD9A0. Keep the same night mood, navy sky, snow, colours of each object, "
         "the same camera, composition, object positions and aspect ratio. It must still look like a real-time 3D game render "
         "buildable with simple rounded primitives (not painterly, not photoreal, no fine details). No text, no letters.")
OBJ = {
 "overview": "The whole round village island seen from above: the giant tree with the mochi star in the middle, campfires, houses, market stalls, lamps, snowmen, pines. Put the mochi star from the reference on top of the tree.",
 "house": "A small village house with a red roof, lit windows, a wreath on the door, and a snowman in front.",
 "stall": "A market stall with a striped awning and colourful bunting flags strung across the lane.",
 "fire": "A campfire: a ring of stones, crossed logs, a flame, and a log bench; a present box in the background.",
 "lamp": "A street lamp next to a house.",
 "snowman": "A snowman with a blue scarf and a carrot nose.",
 "machine": "A capsule toy machine: a big round globe on a red box with a coin dial.",
 "bench": "A park bench on top of a snowy hill.",
 "presents": "Wrapped present boxes with ribbons under the big tree.",
}
def run(key):
    dest, started = OUT / f"{key}-mochi.png", time.time()
    prompt = f"Use your image generation tool to create exactly one image by editing the first attached image, then reply with one word: done.\n\n{STYLE}\n\nThis shot: {OBJ[key]}"
    args = [CODEX, "exec", "--json", "--sandbox", "read-only", "--config", 'approval_policy="never"', "--config", 'web_search="disabled"',
            "--skip-git-repo-check", "-i", str(OUT / f"{key}.jpg"), "-i", str(OUT / "style.png"), "-"]
    with tempfile.TemporaryDirectory() as cwd:
        p = subprocess.run(args, input=prompt, capture_output=True, text=True, encoding="utf-8", errors="replace", cwd=cwd, timeout=600)
    thread = next((json.loads(l).get("thread_id") for l in p.stdout.splitlines() if '"thread.started"' in l), None)
    imgs = [q for q in (GEN / thread).glob("*.png") if q.stat().st_mtime >= started - 5] if thread else []
    if not imgs: print("FAIL", key, p.returncode, p.stderr[-300:], flush=True); return
    shutil.copy(max(imgs, key=lambda q: q.stat().st_mtime), dest); print("ok", key, round(time.time() - started), "s", flush=True)
with ThreadPoolExecutor(3) as ex: list(ex.map(run, sys.argv[1:] or list(OBJ)))
