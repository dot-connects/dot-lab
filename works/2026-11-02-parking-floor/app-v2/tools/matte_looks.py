"""Cut every v11 car look off its background with the BiRefNet matting model (rembg), for export_looks.py.

usage: uv run --with "rembg[cpu]" python tools/matte_looks.py <v11 img dir> <out dir>
~80 s per image on CPU (the model is ~1 GB, downloaded once to ~/.rembg). Re-running skips finished files."""
import sys
import time
from pathlib import Path

from PIL import Image
from rembg import new_session, remove

src, out = Path(sys.argv[1]), Path(sys.argv[2])
out.mkdir(parents=True, exist_ok=True)
session = new_session("birefnet-general")
files = sorted(p for p in src.glob("*-*.png") if ".orig" not in p.name and ".mask" not in p.name)
for i, p in enumerate(files):
    if (out / p.name).exists():
        continue
    t = time.time()
    remove(Image.open(p), session=session).save(out / p.name)
    print(i + 1, len(files), p.stem, round(time.time() - t), "s", flush=True)
