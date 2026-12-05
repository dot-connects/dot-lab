"""Pixel-compare two screenshot trees (same relative paths). Prints the shots that differ, most-changed first.

usage: python tools/shot_diff.py <base-dir> <new-dir> [--newer <file>]   (--newer: only new shots written after <file>)
"""
from __future__ import annotations

import os
import sys
from pathlib import Path

from PIL import Image, ImageChops


def main() -> int:
    base, new = Path(sys.argv[1]), Path(sys.argv[2])
    newer = os.path.getmtime(sys.argv[sys.argv.index("--newer") + 1]) if "--newer" in sys.argv else 0
    same = changed = missing = 0
    rows: list[tuple[float, str]] = []
    for b in sorted(base.rglob("*.png")):
        rel = b.relative_to(base)
        n = new / rel
        if not n.exists() or os.path.getmtime(n) < newer:
            missing += 1
            rows.append((-1.0, f"NOT RE-RENDERED  {rel}"))
            continue
        a, c = Image.open(b).convert("RGB"), Image.open(n).convert("RGB")
        if a.size != c.size:
            changed += 1
            rows.append((100.0, f"SIZE {a.size}->{c.size}  {rel}"))
            continue
        bbox = ImageChops.difference(a, c).getbbox()
        if bbox is None:
            same += 1
            continue
        diff = ImageChops.difference(a, c).convert("L").point(lambda v: 255 if v > 0 else 0)
        pct = 100.0 * sum(diff.histogram()[255:]) / (a.size[0] * a.size[1])
        changed += 1
        rows.append((pct, f"{pct:6.2f}%  bbox={bbox}  {rel}"))
    for _, line in sorted(rows, reverse=True):
        print(line)
    print(f"same {same}, changed {changed}, not re-rendered {missing}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
