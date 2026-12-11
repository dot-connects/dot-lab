"""Assets for the photo-pet weather mockup page (12-11): prop strips from bake/ (props-only bake, WX_BARE=1),
the cat's front cell, the empty zoomed home, and data.json (poses + boxes) -> site/.
Needs the flat bake of the morning of 12-11 (commit 9254454a): the bare bake has since become one tile per layer."""
import json
from pathlib import Path

import numpy as np
from PIL import Image

B = Path("bake"); O = Path("site"); O.mkdir(exist_ok=True)
box = lambda im: Image.fromarray((np.asarray(im.convert("RGBA"))[..., 3] > 16).astype(np.uint8)).getbbox()
data = {"ref": box(Image.open(B / "monggeul/monggeul-ref.webp")), "acts": {}, "sizes": {}}
pet = Image.open("pet-front.png"); pet.save(O / "pet.png"); data["pet"] = [pet.width, pet.height]
Image.open("home-bg.jpg").resize((540, 960), Image.LANCZOS).save(O / "bg.jpg", quality=84)
for k in ["snow", "rain", "sun", "hot", "cold", "dust"]:
    data["sizes"][k] = sum(f.stat().st_size for f in (B / "monggeul").glob(f"monggeul-{k}-*.webp"))
    for part in ["act", "loop"]:
        fs = sorted((B / "monggeul").glob(f"monggeul-{k}-{part}-*.webp"))
        strip = Image.new("RGBA", (256 * len(fs), 256))
        for i, f in enumerate(fs): strip.paste(Image.open(f).convert("RGBA"), (i * 256, 0))
        strip.save(O / f"{k}-{part}.webp", quality=88)
        pose = json.loads((B / f"monggeul-{k}-{part}-pose.json").read_text())
        data["acts"][f"{k}-{part}"] = {"n": len(fs), "ppu": pose["pxPerUnit"], "poses": [[round(p["sq"], 4), round(p["sx"], 4), round(p["roll"], 2), round(p["y"], 4)] for p in pose["poses"]]}
(O / "data.json").write_text(json.dumps(data, separators=(",", ":")))
print(data["ref"], data["pet"], data["sizes"], sum(data["sizes"].values()))
