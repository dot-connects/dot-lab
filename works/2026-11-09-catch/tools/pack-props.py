"""Photo pets' weather props (12-11): the props-only bake on monggeul's body -> app download set + rig.

Input: mockups/photo-wx/bake/monggeul/ (node tools/bake-weather.mjs with WX_BARE=1 WX_OUT=...: props frames, one 256 px
tile per layer side by side, and the plain front frame "-ref"; the per-action body poses and layer fits land one folder up).
Output:
- out/wx3d/wear/wear-<state>-<act|loop>-NN.webp  (then tools/pack-wx3d.py zips it like a critter's set)
- app/app/src/main/assets/wx-props.json  per state: its layers (what each tile is fitted to, its anchor and size in tile
  px) and the body pose per frame in frame px; plus the frame's feet point. A "face" / "mouth" / "side" layer is sized by
  monggeul's face as FaceFit guesses it (the round-piece rule), the same guess a photo pet's face comes from.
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
DST = ROOT / "out" / "wx3d" / "wear"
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
    face_x, face_w, eye_y = (fl + fr) / 2, fr - fl, ft + 0.60 * (fb - ft)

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
        shutil.copyfile(p, DST / p.name.replace("monggeul-", "wear-", 1))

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
            layers = []
            for q in pose["layers"]:
                ax, ay = q.get("a") or (face_x, eye_y)
                if q["fit"] == "face":
                    ax, ay = face_x, eye_y
                layers.append({"fit": q["fit"], "back": q["z"] == "back", "ax": round(ax, 2), "ay": round(ay, 2),
                               "aw": round(q.get("w") or face_w, 2), "ah": round(q.get("h") or 0, 2)})
            assert states[s].setdefault("layers", layers) == layers, f"{s}: act and loop layers differ"
            w = Image.open(SRC / f"monggeul-{s}-{kind}-00.webp").width
            assert w == 256 * len(layers), f"{s}-{kind}: {w} px wide for {len(layers)} layers"
    out = {
        "_": "tools/pack-props.py. layer = one 256 px tile, fitted by its anchor (ax, ay) and size (aw, ah); "
             "pose = [sq, sx, roll deg, x px, y px up] about feet, in the 256 px frame",
        "feet": [round((l + r) / 2, 2), bot + 1], "bodyH": ch, "states": states,
    }
    ASSET.write_text(json.dumps(out, separators=(",", ":")) + "\n", encoding="utf-8")
    print("body", (l, top, r, bot), "face", (face_x, eye_y, face_w), "frames", sum(c["act"] + c["loop"] for c in counts.values()))
    for s in STATES:
        print(s, states[s]["layers"])


if __name__ == "__main__":
    main()
