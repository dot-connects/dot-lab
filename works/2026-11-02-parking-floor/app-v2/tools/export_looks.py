"""Export the v11 car looks into the app: one 640x400 transparent webp per look, every car scaled into the same
canvas with the wheels on one baseline, so all 72 read at the same size.

usage: python tools/export_looks.py <dir with <shape>-<paint>.png originals> [shape ...]   (shapes: only those)
writes app/src/main/res/drawable-nodpi/car_<shape>_<paint>.webp and prints a contact-sheet path."""
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

CANVAS = (640, 400)
BASE = 372          # y of the wheel bottoms
PAD = 0.06          # side / top margin as a share of the canvas
OUT = Path(__file__).resolve().parents[1] / "app/src/main/res/drawable-nodpi"


HOLE_MIN = 150      # px in the 1024 original; smaller enclosed specks stay as drawn
HOLE_SHARE = 0.6    # an enclosed patch is a see-through gap if this share of it is a gap in the sibling paints


def cut(path: Path) -> tuple[Image.Image, np.ndarray]:
    """Drop the flat background that touches the edges, crop to the car. Also return the enclosed background-coloured
    patches (crop coordinates, 0 = none, n = patch id): gaps between seats, wheels and frame that the edge fill misses."""
    im = np.array(Image.open(path).convert("RGB")).astype(int)
    edge = np.concatenate([im[0], im[-1], im[:, 0], im[:, -1]])
    bg = np.median(edge, axis=0)
    near = np.abs(im - bg).max(axis=2) < 7
    lab, n = ndimage.label(near)
    touching = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
    clear = np.isin(lab, list(touching))
    if path.stem.endswith("-white"):
        # a white body's flat panels sit within 7 of the background and the edge fill leaks into them (cart,
        # convertible, racing, sedan, supercar). A 3-step fill stops at the body but leaves speckle in the noisy
        # background, so keep the 7-step fill outside the car and the 3-step silhouette (holes filled) inside it.
        strict, _ = ndimage.label(np.abs(im - bg).max(axis=2) < 3)
        edge_ids = set(np.unique(np.concatenate([strict[0], strict[-1], strict[:, 0], strict[:, -1]]))) - {0}
        body, nb = ndimage.label(~np.isin(strict, list(edge_ids)))
        biggest = 1 + int(np.argmax(ndimage.sum(np.ones_like(body), body, range(1, nb + 1))))
        clear &= ~ndimage.binary_fill_holes(body == biggest)
    alpha = np.where(clear, 0, 255).astype(np.uint8)
    sizes = ndimage.sum(near, lab, range(1, n + 1))
    keep = [i + 1 for i, s in enumerate(sizes) if i + 1 not in touching and s >= HOLE_MIN]
    patches = np.where(np.isin(lab, keep), lab, 0)
    out = Image.fromarray(np.dstack([im.astype(np.uint8), alpha]), "RGBA")
    # crop to clearly drawn pixels: faint specks and the far edge of the soft shadow would otherwise widen the box
    # and shrink that one paint (white convertible, cream hatch, sage EV were drawn smaller than their siblings)
    ys, xs = np.where(np.abs(im - bg).max(axis=2) > 28)
    box = (int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1)
    return out.crop(box), patches[box[1]:box[3], box[0]:box[2]]


def open_gaps(car: Image.Image, patches: np.ndarray, gaps: np.ndarray) -> Image.Image:
    """Clear the enclosed patches that the sibling paints agree are gaps. A white paint's flat body panels match
    the background colour too, so a patch only opens where non-white siblings show background there as well."""
    ref = np.array(Image.fromarray(gaps.astype(np.uint8) * 255).resize(car.size, Image.NEAREST)) > 0
    a = np.array(car)
    for pid in np.unique(patches[patches > 0]):
        m = patches == pid
        if ref[m].mean() >= HOLE_SHARE:
            a[m, 3] = 0
    return Image.fromarray(a, "RGBA")


def fit_width(car: Image.Image) -> float:
    """Widest this car can be drawn inside the canvas margins."""
    w, h = car.size
    return min(CANVAS[0] * (1 - 2 * PAD), (BASE - CANVAS[1] * PAD) * w / h)


def place(car: Image.Image, width: float) -> Image.Image:
    """Scale the car to [width] (one width per shape, so all its paints match), centre it, wheels on BASE."""
    w, h = car.size
    s = width / w
    car = car.resize((round(w * s), round(h * s)), Image.LANCZOS)
    out = Image.new("RGBA", CANVAS, (0, 0, 0, 0))
    out.alpha_composite(car, ((CANVAS[0] - car.width) // 2, BASE - car.height))
    return out


def main(src: Path) -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    only = set(sys.argv[2:])
    files = sorted(p for p in src.glob("*-*.png") if ".orig" not in p.name and ".mask" not in p.name
                   and (not only or p.stem.split("-")[0] in only))
    sheet = Image.new("RGB", (8 * 160, ((len(files) + 7) // 8) * 100), (233, 231, 227))
    cut_all = {p.stem: cut(p) for p in files}
    gaps = {}       # per shape: union of the non-white paints' patches, in a common 400x250 frame
    for k, (car, patches) in cut_all.items():
        sh, paint = k.split("-")
        if paint != "white":
            g = np.array(Image.fromarray((patches > 0).astype(np.uint8) * 255).resize((400, 250), Image.NEAREST)) > 0
            gaps[sh] = gaps.get(sh, np.zeros((250, 400), bool)) | g
    # white paints stay as drawn: their body panels sit where siblings have gaps too often (cart, convertible,
    # racing, supercar came out punched); a white car's gaps already read light, so the loss is small
    cars = {k: car if k.endswith("-white") else open_gaps(car, patches, gaps[k.split("-")[0]])
            for k, (car, patches) in cut_all.items()}
    shapes = sorted({k.split("-")[0] for k in cars})
    # Codex repaints drift in scale; every paint of a shape takes the narrowest width that fits all of them
    width = {sh: min(fit_width(c) for k, c in cars.items() if k.split("-")[0] == sh) for sh in shapes}
    for n, p in enumerate(files):
        shape, paint = p.stem.split("-")
        img = place(cars[p.stem], width[shape])
        img.save(OUT / f"car_{shape}_{paint}.webp", "WEBP", quality=88, method=6)
        th = img.resize((160, 100), Image.LANCZOS)
        sheet.paste(th, ((n % 8) * 160, (n // 8) * 100), th)
    sheet_path = Path(__file__).with_name("looks-sheet.png")
    sheet.save(sheet_path)
    print(len(files), "looks ->", OUT, "| sheet", sheet_path)


if __name__ == "__main__":
    main(Path(sys.argv[1]))
