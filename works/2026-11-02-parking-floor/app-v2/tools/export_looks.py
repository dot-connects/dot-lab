"""Export the car looks into the app: one 640x400 transparent webp per look, every car scaled into the same canvas
with the wheels on one baseline, so all paints of a shape read at the same size.

The car comes from the BiRefNet matte of the v11 picture (tools/matte_looks.py): clean edges and see-through gaps,
where a colour cut punched holes in white cars and left a pale fringe on dark wallpapers (1.4.1). Under it goes one
shadow as if the sun stood straight above the car (operator 12-08, after drawn, pooled, GPT-redrawn, flat-oval and
contact-blob shadows were all turned down): the floor the four tyres stand on is a parallelogram in this 3/4 view
(the hidden far-rear tyre is placed from the three visible ones), and the shadow is the tilted ellipse holding all
four tyres, darkest in the middle and at each tyre, fading out. Bikes get a long thin ellipse between their tyres.

usage: python tools/export_looks.py <matte dir> [shape ...]   (shapes: only those)
writes app/src/main/res/drawable-nodpi/car_<shape>_<paint>.webp and prints a contact-sheet path."""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter
from scipy.ndimage import gaussian_filter1d
from scipy.signal import find_peaks

CANVAS = (640, 400)
BASE = 336          # y of the wheel bottoms; the room below holds the shadow's whole soft edge
# the pop-top camper is tall and narrow, so the height limit drew it small (12-07): its wheels sit lower, which its
# short shadow still fits under, and it may reach the top edge
BASE_OF = {"camper": 366}
TOP_OF = {"camper": 0.008}
PAD = 0.08          # side margin as a share of the canvas (the shadow reaches past the car's ends)
TOP = 0.015         # top margin: small, so tall vehicles (pop-top camper) are not shrunk to fit (12-07)
PEAK = 0.55         # darkness at the ellipse's centre
FALLOFF = 1.8       # how fast it eases out: (1 - r^2)^FALLOFF, 0 at the rim with no ring
GROW = (1.3, 2.0)   # shadow ellipse x length, x thickness: "a bit bigger" (operator 12-08 on v19)
BIKES = {"moto", "cruiser", "scooter"}
# tyre contacts set by eye where the bottom-edge search picks a wing tip or bumper (shares of the car box: near-rear,
# near-front, far-front)
OVERRIDE = {
    "racing": [[0.0818, 0.6987], [0.4442, 0.9456], [0.8346, 0.6987]],
    "supercar": [[0.1004, 0.8421], [0.4535, 0.995], [0.9089, 0.9386]],
}
EDGE = 10           # px: alpha fades to 0 over the canvas's outer edge, so a shadow can never end in a straight cut
OUT = Path(__file__).resolve().parents[1] / "app/src/main/res/drawable-nodpi"


def cut(matte: Path) -> Image.Image:
    """The matted car cropped to its visible pixels (faint matte haze does not widen the box)."""
    im = Image.open(matte).convert("RGBA")
    return im.crop(im.getchannel("A").point(lambda a: 255 if a > 20 else 0).getbbox())


def fit_width(car: Image.Image, shape: str = "") -> float:
    """Widest this car can be drawn inside the canvas margins."""
    w, h = car.size
    base, top = BASE_OF.get(shape, BASE), TOP_OF.get(shape, TOP)
    return min(CANVAS[0] * (1 - 2 * PAD), (base - CANVAS[1] * top) * w / h)


def contacts(car: Image.Image) -> np.ndarray:
    """Where the car meets the ground: the low points of its bottom edge (a tyre's round bottom dips below the body
    round it), plus the car's leftmost and rightmost points near the ground (rear tyre, front bumper or wing tip).
    The ends matter when a far tyre hides under the body: a supercar or race car showed only its two near tyres and
    its shadow stopped halfway along the car (12-07). Returns an (n, 2) array of x, y."""
    a = np.asarray(car.getchannel("A")) > 60
    h, w = a.shape
    low = np.where(a.any(axis=0), h - 1 - np.argmax(a[::-1], axis=0), 0).astype(float)
    low = gaussian_filter1d(low, max(1.0, w * .004))
    peaks, _ = find_peaks(low, prominence=h * .015, distance=max(1, int(w * .06)))
    pts = [(x, low[x]) for x in peaks if low[x] >= h * .55]
    band = a[round(h * .82):]                                    # the car's lowest 18%
    cols = np.nonzero(band.any(axis=0))[0]
    for x in (cols[0], cols[-1]):
        pts.append((x, round(h * .82) + np.nonzero(band[:, x])[0].max()))
    return np.array(pts, float)


def wheels(car: Image.Image, shape: str) -> np.ndarray:
    """near-rear, near-front, far-front, far-rear tyre contacts (car coords). The far-rear one is hidden: it is
    near-rear moved by the vector that takes near-front to far-front. Bikes: their two tyres (twice)."""
    w, h = car.size
    if shape in OVERRIDE:
        nr, nf, ff = (np.array(p) * [w, h] for p in OVERRIDE[shape])
        return np.array([nr, nf, ff, nr + ff - nf], float)
    t = contacts(car)[:-2]
    t = t[np.argsort(t[:, 0])]
    if shape in BIKES or len(t) < 3:
        return np.array([t[0], t[-1], t[-1], t[0]], float)
    nr, rest = t[0], t[1:]
    nf = rest[np.argmax(rest[:, 1])]                 # the lowest tyre is the near-front one
    ff = max((p for p in rest if not np.array_equal(p, nf)), key=lambda p: p[0])
    return np.array([nr, nf, ff, nr + ff - nf], float)


def ellipse(car: Image.Image, shape: str) -> tuple[np.ndarray, np.ndarray, np.ndarray, np.ndarray]:
    """Centre and half-axis vectors of the shadow ellipse, and the tyre contacts. For four tyres: the affine image of
    the circle through the parallelogram's corners (sqrt 2 of its half sides), 6% larger so the tyres sit inside."""
    w4 = wheels(car, shape)
    nr, nf, ff, fr = w4
    c = w4.mean(axis=0)
    lh = ((nf - nr) + (ff - fr)) / 4
    dh = ((fr - nr) + (ff - nf)) / 4
    if shape in BIKES or np.linalg.norm(dh) < car.width * .01:
        n = np.array([lh[1], -lh[0]]) / np.linalg.norm(lh)
        n = n if n[1] < 0 else -n
        return c, lh * 1.12, n * np.linalg.norm(lh) * .16, w4[:2]
    k = math.sqrt(2) * 1.06
    return c, lh * k, dh * k, w4


def blob(c: np.ndarray, lh: np.ndarray, dh: np.ndarray, dark: float, blur: float) -> Image.Image:
    """One filled ellipse (2x supersampled for a clean edge) of [dark] opacity, blurred [blur] px."""
    th = np.linspace(0, 2 * math.pi, 180)
    pts = c + np.outer(np.cos(th), lh) + np.outer(np.sin(th), dh)
    m = Image.new("L", (CANVAS[0] * 2, CANVAS[1] * 2), 0)
    ImageDraw.Draw(m).polygon([tuple(2 * p) for p in pts], fill=round(255 * dark))
    return m.resize(CANVAS, Image.LANCZOS).filter(ImageFilter.GaussianBlur(float(blur)))


def shadow_mask(c, lh, dh, tyres, car_w) -> Image.Image:
    """One smooth falloff over the ellipse: darkest at the centre, easing to nothing at the rim. Two stacked
    ellipses read as rings and the tyre dashes as stains (operator 12-08), so it is a single radial curve."""
    yy, xx = np.mgrid[0:CANVAS[1], 0:CANVAS[0]].astype(float)
    m = np.linalg.inv(np.stack([lh, dh], 1))
    u = m[0, 0] * (xx - c[0]) + m[0, 1] * (yy - c[1])
    v = m[1, 0] * (xx - c[0]) + m[1, 1] * (yy - c[1])
    r2 = np.clip(u * u + v * v, 0, 1)
    a = PEAK * (1 - r2) ** FALLOFF
    return Image.fromarray((a * 255).astype(np.uint8))


def place(car: Image.Image, width: float, shape: str = "") -> Image.Image:
    """Scale the car to [width] (one width per shape, so all its paints match), centre it, wheels on BASE, on its
    overhead-sun shadow: the whole ellipse soft, a darker middle, and a dark dash where each tyre touches."""
    w, h = car.size
    s = width / w
    car = car.resize((round(w * s), round(h * s)), Image.LANCZOS)
    x0, y0 = (CANVAS[0] - car.width) // 2, BASE_OF.get(shape, BASE) - car.height
    c, lh, dh, tyres = ellipse(car, shape)
    c, tyres = c + [x0, y0], tyres + [x0, y0]
    grow = GROW
    for _ in range(8):     # a long car's grown shadow can reach the canvas edge: shrink it until it clears
        m = shadow_mask(c, lh * grow[0], dh * grow[1], tyres, car.width)
        a = np.asarray(m, float)
        if max(a[:, :14].max(), a[:, -14:].max(), a[-14:].max()) <= 4:
            break
        grow = (grow[0] * .94, grow[1] * .94)
    a = np.asarray(m, float)
    ramp = np.minimum(np.minimum(np.arange(CANVAS[0]), np.arange(CANVAS[0])[::-1])[None, :],
                      np.minimum(np.arange(CANVAS[1]), np.arange(CANVAS[1])[::-1])[:, None])
    a *= np.clip(ramp / EDGE, 0, 1)                  # never a straight cut at the canvas edge
    out = Image.new("RGBA", CANVAS, (0, 0, 0, 0))
    out.putalpha(Image.fromarray(a.astype(np.uint8)))
    out.alpha_composite(car, (x0, y0))
    return out


def main(mattes: Path) -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    only = set(sys.argv[2:])
    files = sorted(p for p in mattes.glob("*-*.png") if not only or p.stem.split("-")[0] in only)
    sheet = Image.new("RGB", (8 * 160, ((len(files) + 7) // 8) * 100), (31, 79, 87))
    cars = {p.stem: cut(p) for p in files}
    shapes = sorted({k.split("-")[0] for k in cars})
    # repaints drift in scale; every paint of a shape takes the narrowest width that fits all of them
    width = {sh: min(fit_width(c, sh) for k, c in cars.items() if k.split("-")[0] == sh) for sh in shapes}
    for n, p in enumerate(files):
        shape, paint = p.stem.split("-")
        img = place(cars[p.stem], width[shape], shape)
        img.save(OUT / f"car_{shape}_{paint}.webp", "WEBP", quality=90, method=6)
        th = img.resize((160, 100), Image.LANCZOS)
        sheet.paste(th, ((n % 8) * 160, (n // 8) * 100), th)
    sheet_path = Path(__file__).with_name("looks-sheet.png")
    sheet.save(sheet_path)
    print(len(files), "looks ->", OUT, "| sheet", sheet_path)


if __name__ == "__main__":
    main(Path(sys.argv[1]))
