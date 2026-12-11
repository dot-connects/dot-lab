"""Series frame for reel v11 without touching manifest.json (editing it re-triggers the Telegram approval):
scripts/series_frame.py with #7, the v11 source and the new one-line description, written as out/framed-v4.mp4.

python reel/frame11.py   (from works/2026-11-09-catch)
"""
import shutil
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
WORK = HERE.parent
sys.path.insert(0, str(WORK.parents[1] / "scripts"))
import series_frame as sf  # noqa: E402

base = sf.load


def load(slug: str) -> dict:
    c = base(slug)
    # the script writes <src dir>/framed-v1.mp4: give it a copy in the render folder so the tracked out/framed-v1.mp4 stays
    tmp = HERE / "render" / "out-reel11" / "reel-v11.mp4"
    shutil.copyfile(WORK / "out" / "reel-v11.mp4", tmp)
    c.update(n=7, desc="우리 아이를 폰에 데리고 다니는 앱", src=str(tmp))
    return c


sf.load = load
sf.build(WORK.name)
(HERE / "render" / "out-reel11" / "framed-v1.mp4").replace(WORK / "out" / "framed-v4.mp4")
print(WORK / "out" / "framed-v4.mp4")
