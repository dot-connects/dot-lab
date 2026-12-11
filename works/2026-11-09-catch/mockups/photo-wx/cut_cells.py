"""Cut front/smile from the reel cat's 12-cell green sheet (home.html cells(): the same key) -> pet-front.png, pet-smile.png."""
import numpy as np
from PIL import Image

im = np.asarray(Image.open("../../reel/frames/pet-sheet-fluff-white.webp").convert("RGBA")).astype(int)
h, w = im.shape[:2]
r, g, b, a = (im[..., i] for i in range(4))
m = np.maximum(r, b); k = g - m
a = np.where(k > 60, 0, np.where(k > 18, a * (60 - k) // 42, a)); g = np.where((k > 18) & (k <= 60), m, g)
out = np.stack([r, g, b, a], -1).astype(np.uint8)
for i, key in enumerate(["front", "smile"]):
    cell = out[0:h // 3, i * w // 4:(i + 1) * w // 4]
    ys, xs = np.nonzero(cell[..., 3] > 16)
    Image.fromarray(cell[ys.min():ys.max() + 1, xs.min():xs.max() + 1]).save(f"pet-{key}.png")
print("ok")
