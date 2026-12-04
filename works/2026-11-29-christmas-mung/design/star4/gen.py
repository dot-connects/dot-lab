"""Star concept renders via Codex image edit of our tree screenshot. usage: python gen.py prompts.json key..."""
import json, shutil, subprocess, sys, tempfile, time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

OUT = Path(__file__).parent
GEN = Path.home() / ".codex" / "generated_images"
CODEX = shutil.which("codex.cmd") or shutil.which("codex")
P = json.loads((OUT / sys.argv[1]).read_text(encoding="utf-8"))
KEEP = ("Keep EVERYTHING else identical to the attached screenshot from our 3D web game: the same stylised low-poly "
        "Christmas tree (same green tiers, snow, coloured lights and ornaments), the same navy night sky, snowflakes and "
        "moon glow, same camera, framing and aspect ratio. Change ONLY the star on top of the tree. The new star must "
        "match the game's soft, chunky, toy-like 3D render style (not photoreal, not painterly), be clearly 3D with "
        "visible thickness and shading, and be shown in its LIT state at night. No text, no people.")

def run(key: str) -> None:
    dest, started = OUT / f"{key}.png", time.time()
    prompt = ("Use your image generation tool to create exactly one image by editing the attached image, then reply with one word: done.\n\n"
              f"{KEEP}\n\nNew star: {P[key]}")
    args = [CODEX, "exec", "--json", "--sandbox", "read-only", "--config", 'approval_policy="never"',
            "--config", 'web_search="disabled"', "--skip-git-repo-check", "-i", str(OUT / "base.png"), "-"]
    with tempfile.TemporaryDirectory() as cwd:
        p = subprocess.run(args, input=prompt, capture_output=True, text=True, encoding="utf-8", errors="replace", cwd=cwd, timeout=600)
    thread = next((json.loads(l).get("thread_id") for l in p.stdout.splitlines() if '"thread.started"' in l), None)
    imgs = [q for q in (GEN / thread).glob("*.png") if q.stat().st_mtime >= started - 5] if thread else []
    if not imgs:
        print("FAIL", key, p.returncode, p.stderr[-300:], flush=True); return
    shutil.copy(max(imgs, key=lambda q: q.stat().st_mtime), dest)
    print("ok", key, round(time.time() - started), "s", flush=True)

with ThreadPoolExecutor(3) as ex:
    list(ex.map(run, sys.argv[2:] or list(P)))
