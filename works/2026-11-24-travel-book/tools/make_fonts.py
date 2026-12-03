"""Book fonts r46: the nine pickable faces (operator 12-04). Run: python tools/make_fonts.py

Sources are the designer's KS X 1001 cuts (mockups/r45-type-layout/fonts, every face OFL 1.1). Writes:
  - app/assets/book/fonts/MaruBuri-*.woff2      theme font (a, mag, diary), bundled in the APK
  - worker/public/fonts/*.woff2                 the rest, downloaded by the app (font_store.dart)
  - app/assets/fonts/preview/Pv*-<w>.ttf        「여행 한 권」 + 「가」 only, a few KB each: the 다듬기 cells
  - licenses/<face>-OFL.txt next to both
A cut file is an OFL Modified Version: faces under a Reserved Font Name (Nanum/NAVER, Pretendard, SUIT) get new internal names.
"""
import pathlib
import shutil

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

ROOT = pathlib.Path(__file__).resolve().parents[1]
SRC = ROOT / "mockups" / "r45-type-layout" / "fonts"
APP_FONTS, WORKER = ROOT / "app" / "assets" / "book" / "fonts", ROOT / "worker" / "public" / "fonts"
PREVIEW = ROOT / "app" / "assets" / "fonts" / "preview"
LIC_SRC = pathlib.Path(__file__).resolve().parent / "font_licenses"
SAMPLE = "여행 한 권가"

# internal-name renames for the Modified Versions (substring -> replacement, in every name record)
RENAME = [("NanumSquareNeoTTF", "TBSquareNeo"), ("NanumSquare Neo", "TB Square Neo"), ("MaruBuri", "TB Maru"),
          ("PretendardVariable", "TBPretendard"), ("Pretendard", "TBPretendard"), ("SUIT", "TB Suit")]

# face -> (license file, bundled?, [(source file, weight)])
FACES = {
    "MaruBuri": ("maruburi", True, [("MaruBuri-Light.woff2", 300), ("MaruBuri-Regular.woff2", 400), ("MaruBuri-SemiBold.woff2", 600), ("MaruBuri-Bold.woff2", 700)]),
    "Gaegu": ("gaegu", False, [("Gaegu-Light.woff2", 300), ("Gaegu-Regular.woff2", 400), ("Gaegu-Bold.woff2", 700)]),
    "Diphylleia": ("diphylleia", False, [("Diphylleia-Regular.woff2", 400)]),
    "NanumSquareNeo": ("nanumsquareneo", False, [("NanumSquareNeo-aLt.woff2", 300), ("NanumSquareNeo-bRg.woff2", 400), ("NanumSquareNeo-cBd.woff2", 700), ("NanumSquareNeo-dEb.woff2", 800)]),
    "LINESeedKR": ("lineseed", False, [("LINESeedKR-Th.woff2", 300), ("LINESeedKR-Rg.woff2", 400), ("LINESeedKR-Bd.woff2", 700)]),
    "Sunflower": ("sunflower", False, [("Sunflower-Light.woff2", 300), ("Sunflower-Medium.woff2", 500), ("Sunflower-Bold.woff2", 700)]),
    "Orbit": ("orbit", False, [("Orbit-Regular.woff2", 400)]),
    "YeonSung": ("yeonsung", False, [("YeonSung-Regular.woff2", 400)]),
}
# Gaegu-Regular.woff2 is already on the Worker (the old pick): kept as it is, so stored copies stay valid
KEEP_ON_WORKER = {"Gaegu-Regular.woff2"}


def rename(f: TTFont) -> None:
    for rec in f["name"].names:
        s = t = rec.toUnicode()
        for a, b in RENAME:
            if a in t:
                t = t.replace(a, b)
                break  # one rename per record ("PretendardVariable" must not be renamed twice)
        if rec.nameID == 6:
            t = t.replace(" ", "")  # a PostScript name has no spaces
        if t != s:
            rec.string = t


def save(f: TTFont, path: pathlib.Path, flavor: str | None) -> None:
    f.flavor = flavor
    f.save(str(path))


def preview(f: TTFont, out: pathlib.Path) -> None:
    opts = subset.Options()
    opts.layout_features = []
    opts.name_IDs = ["*"]
    opts.notdef_outline = True
    s = subset.Subsetter(opts)
    s.populate(text=SAMPLE)
    s.subset(f)
    rename(f)
    save(f, out, None)


def main() -> None:
    PREVIEW.mkdir(parents=True, exist_ok=True)
    for face, (lic, bundled, files) in FACES.items():
        dest = APP_FONTS if bundled else WORKER
        for name, w in files:
            f = TTFont(str(SRC / name))
            rename(f)
            if name not in KEEP_ON_WORKER or bundled:
                save(f, dest / name, "woff2")
            preview(TTFont(str(SRC / name)), PREVIEW / f"Pv{face}-{w}.ttf")
        shutil.copy(LIC_SRC / f"{lic}-OFL.txt", APP_FONTS / "licenses")  # the previews ship in the APK
        if not bundled:
            shutil.copy(LIC_SRC / f"{lic}-OFL.txt", WORKER / "licenses")
    # theme defaults drawn in the 「테마 기본」 cell: Pretendard (variable, instanced) and SUIT (album)
    var = APP_FONTS / "PretendardVariable.ttf"
    for w in (300, 400, 700):
        preview(instancer.instantiateVariableFont(TTFont(str(var)), {"wght": w}), PREVIEW / f"PvPretendard-{w}.ttf")
    for name, w in (("SUIT-Regular.woff2", 400), ("SUIT-Bold.woff2", 700)):
        preview(TTFont(str(APP_FONTS / name)), PREVIEW / f"PvSUIT-{w}.ttf")


if __name__ == "__main__":
    main()
