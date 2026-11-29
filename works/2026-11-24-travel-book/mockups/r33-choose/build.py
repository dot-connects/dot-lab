"""Builds index.html (one self-contained file) from src.html.

Inlines: the app's real theme CSS + layout templates (app/assets/book/themes), the book fonts,
and the Jeju sample photos already in this repo (mockups/r1, r24-home, app/assets/sample).
Run: python build.py
"""
import base64
import hashlib
import io
import pathlib
import re

from PIL import Image

HERE = pathlib.Path(__file__).parent
ROOT = HERE.parents[1]
BOOK = ROOT / "app/assets/book"
THEMES = ["a", "photo", "album", "b", "c", "diary", "mag"]

FONTS = [
    ("Pretendard", "45 920", "normal", "PretendardVariable.ttf"),
    ("Inter Tight", "100 900", "normal", "InterTightwght.ttf"),
    ("Instrument Serif", "400", "normal", "InstrumentSerif-Regular.ttf"),
    ("Instrument Serif", "400", "italic", "InstrumentSerif-Italic.ttf"),
    ("SUIT", "400", "normal", "SUIT-Regular.woff2"),
    ("SUIT", "500", "normal", "SUIT-Medium.woff2"),
    ("SUIT", "700", "normal", "SUIT-Bold.woff2"),
    ("SUIT", "800", "normal", "SUIT-ExtraBold.woff2"),
    ("Spoqa Han Sans Neo", "400", "normal", "SpoqaHanSansNeo-Regular.woff2"),
    ("Spoqa Han Sans Neo", "500", "normal", "SpoqaHanSansNeo-Medium.woff2"),
    ("Spoqa Han Sans Neo", "700", "normal", "SpoqaHanSansNeo-Bold.woff2"),
]


def b64(data: bytes) -> str:
    return base64.b64encode(data).decode()


def fonts_css() -> str:
    out = []
    for fam, weight, style, name in FONTS:
        fmt = "woff2" if name.endswith("woff2") else "truetype"
        mime = "font/woff2" if fmt == "woff2" else "font/ttf"
        data = b64((BOOK / "fonts" / name).read_bytes())
        out.append(
            f'@font-face{{font-family:"{fam}";font-weight:{weight};font-style:{style};'
            f'src:url(data:{mime};base64,{data}) format("{fmt}")}}'
        )
    return "\n".join(out)


def jpeg(im: Image.Image, long_side: int, q: int) -> str:
    im = im.convert("RGB")
    im.thumbnail((long_side, long_side), Image.LANCZOS)
    buf = io.BytesIO()
    im.save(buf, "JPEG", quality=q, optimize=True)
    return "data:image/jpeg;base64," + b64(buf.getvalue())


def photos() -> dict[str, str]:
    """name -> data URI. The larger Jeju photos come from earlier mockups, the small ones from the app's sample set."""
    out: dict[str, str] = {}
    # r1 mockup: 640 px photos inlined as data URIs, in first-seen order
    seen: list[bytes] = []
    for f in ["r1-book-styles.html", "r2-diary-magazine-options.html"]:
        html = (ROOT / "mockups" / f).read_text(encoding="utf-8", errors="ignore")
        for m in re.finditer(r"data:image/(?:jpeg|webp|png);base64,([A-Za-z0-9+/=]+)", html):
            raw = base64.b64decode(m.group(1))
            if hashlib.md5(raw).digest() not in [hashlib.md5(s).digest() for s in seen]:
                seen.append(raw)
    names = {2: "field", 3: "cliff", 4: "haenyeo", 5: "coast", 6: "light", 7: "tangtree"}
    for i, name in names.items():
        out[name] = jpeg(Image.open(io.BytesIO(seen[i])), 720, 78)
    r24 = ROOT / "mockups/r24-home/photos"
    for name, f in {"hyeopjae": "hyeopjae.jpg", "seongsan": "seongsan.jpg", "udo": "udo.webp", "coffee": "d2.webp"}.items():
        out[name] = jpeg(Image.open(r24 / f), 800, 78)
    for f in sorted((ROOT / "app/assets/sample").glob("*.jpg")):
        out["s_" + f.stem] = "data:image/jpeg;base64," + b64(f.read_bytes())
    return out


def main() -> None:
    src = (HERE / "src.html").read_text(encoding="utf-8")
    css = "\n".join((BOOK / "themes" / t / "theme.css").read_text(encoding="utf-8") for t in THEMES)
    lay = "\n".join(
        re.sub(r"<!--.*?-->", "", (BOOK / "themes" / t / "layouts.html").read_text(encoding="utf-8"), flags=re.S)
        for t in THEMES
    )
    ph = photos()
    js = "const PH={" + ",".join(f'"{k}":"{v}"' for k, v in ph.items()) + "};"
    out = (
        src.replace("/*@FONTS*/", fonts_css())
        .replace("/*@THEMES*/", css)
        .replace("<!--@LAYOUTS-->", lay)
        .replace("/*@PHOTOS*/", js)
    )
    (HERE / "index.html").write_text(out, encoding="utf-8")
    print(f"index.html {len(out.encode()) / 1e6:.2f} MB, {len(ph)} photos")


if __name__ == "__main__":
    main()
