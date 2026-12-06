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


def cut(path: Path) -> Image.Image:
    """Drop the flat background that touches the edges, keep everything else, crop to the car."""
    im = np.array(Image.open(path).convert("RGB")).astype(int)
    edge = np.concatenate([im[0], im[-1], im[:, 0], im[:, -1]])
    bg = np.median(edge, axis=0)
    near = np.abs(im - bg).max(axis=2) < 7
    lab, _ = ndimage.label(near)
    touching = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
    alpha = np.where(np.isin(lab, list(touching)), 0, 255).astype(np.uint8)
    out = Image.fromarray(np.dstack([im.astype(np.uint8), alpha]), "RGBA")
    # crop to clearly drawn pixels: faint specks and the far edge of the soft shadow would otherwise widen the box
    # and shrink that one paint (white convertible, cream hatch, sage EV were drawn smaller than their siblings)
    ys, xs = np.where(np.abs(im - bg).max(axis=2) > 28)
    return out.crop((int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1))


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
    cars = {p.stem: cut(p) for p in files}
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
