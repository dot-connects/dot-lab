"""Photo pets' weather props (12-11, mockup photo-wx A): the props-only bake on monggeul's body -> app download set + poses.

Input: mockups/photo-wx/bake/monggeul/ (node tools/bake-weather.mjs with WX_BARE=1 WX_OUT=...: props frames, the plain
front frame "-ref"; the per-action body poses land one folder up). Output:
- out/wx3d/props/props-<state>-<act|loop>-NN.webp  (then tools/pack-wx3d.py zips it like a critter's set)
- app/app/src/main/assets/wx-props.json  the body pose per frame in frame px, the frame's feet point, and monggeul's
  face as FaceFit guesses it (the round-piece rule), so the app can move a photo pet with the props and fit them to its face.
Run from anywhere: python tools/pack-props.py
"""
import json
import re
import shutil
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "mockups" / "photo-wx" / "bake" / "monggeul"
DST = ROOT / "out" / "wx3d" / "props"
ASSET = ROOT / "app" / "app" / "src" / "main" / "assets" / "wx-props.json"
STATES = ["sun", "hot", "cold", "snow", "rain", "dust"]
NAME = re.compile(r"^monggeul-([a-z]+)-(act|loop)-(\d\d)\.webp$")


def main() -> None:
    # the body's box on the plain frame (alpha > 120 leaves the soft floor shadow out)
    a = np.asarray(Image.open(SRC / "monggeul-ref.webp").convert("RGBA"))[..., 3]
    ys, xs = np.nonzero(a > 120)
    l, r, top, bot = int(xs.min()), int(xs.max()), int(ys.min()), int(ys.max())
    cw, ch = r - l + 1, bot - top + 1
    assert ch < cw * 1.5, "monggeul should read as a round piece"
    # FaceFit.head, round piece: Face.ofBox(l + .12 cw, r - .12 cw, top + .14 ch, top + .72 ch, fe = .60)
    fl, fr, ft, fb = l + 0.12 * cw, r - 0.12 * cw, top + 0.14 * ch, top + 0.72 * ch
    face = {"l": round(fl, 2), "r": round(fr, 2), "eyeY": round(ft + 0.60 * (fb - ft), 2)}
    # the scarf's top edge (its biggest piece on the first loop frame): the app puts it just under a photo pet's mouth
    from scipy import ndimage
    s = np.asarray(Image.open(SRC / "monggeul-snow-loop-00.webp").convert("RGBA"))[..., 3] > 120
    lab, n = ndimage.label(s)
    big = lab == (int(np.argmax(ndimage.sum(s, lab, range(1, n + 1)))) + 1)
    scarf_top = int(np.nonzero(big)[0].min())

    if DST.exists():
        shutil.rmtree(DST)
    DST.mkdir(parents=True)
    counts: dict[str, dict[str, int]] = {}
    for p in sorted(SRC.iterdir()):
        m = NAME.match(p.name)
        if not m:
            continue
        s, kind, _ = m.groups()
        counts.setdefault(s, {"act": 0, "loop": 0})[kind] += 1
        shutil.copyfile(p, DST / p.name.replace("monggeul-", "props-", 1))

    states = {}
    for s in STATES:
        states[s] = {}
        for kind in ["act", "loop"]:
            pose = json.loads((SRC.parent / f"monggeul-{s}-{kind}-pose.json").read_text())
            k = pose["pxPerUnit"]
            ps = [[round(q["sq"], 4), round(q["sx"], 4), round(q["roll"], 2), round(q["x"] * k, 2), round(q["y"] * k, 2)]
                  for q in pose["poses"]]
            assert len(ps) == counts[s][kind], f"{s}-{kind}: {len(ps)} poses for {counts[s][kind]} frames"
            states[s][kind] = ps
    out = {
        "_": "tools/pack-props.py. pose = [sq, sx, roll deg, x px, y px up] about feet, in the 256 px frame",
        "feet": [round((l + r) / 2, 2), bot + 1], "bodyH": ch, "face": face, "scarfTop": scarf_top, "states": states,
    }
    ASSET.write_text(json.dumps(out, separators=(",", ":")) + "\n", encoding="utf-8")
    print("body", (l, top, r, bot), "face", face, "frames", sum(c["act"] + c["loop"] for c in counts.values()))


if __name__ == "__main__":
    main()
