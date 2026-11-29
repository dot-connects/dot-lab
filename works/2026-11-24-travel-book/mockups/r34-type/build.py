"""Builds r34-type: themes/<t>/theme.css (app CSS + the type pass in type/<t>.css) and index.html (self-contained).

index.html shows before (app CSS, scoped .t-<t>) next to after (r34 CSS, scoped .n-<t>) on the app's real templates.
index.html?check runs every template of every theme with texts at their length limit and lists text that leaves the
page or runs into another text / photo, before vs after (check.py drives it in headless Chrome).
Run: python build.py
"""
import base64
import hashlib
import io
import json
import pathlib
import re

from PIL import Image

HERE = pathlib.Path(__file__).parent
ROOT = HERE.parents[1]
BOOK = ROOT / "app/assets/book"
THEMES = ["a", "photo", "album", "b", "c", "diary", "mag"]
SCOPE = re.compile(r"\.t-(photo|album|diary|mag|a|b|c)(?![\w-])")


def b64(data: bytes) -> str:
    return base64.b64encode(data).decode()


def fonts_css() -> str:
    """The app's own @font-face rules (index.html), font files inlined: same families, weights and size-adjust."""
    html = (BOOK / "index.html").read_text(encoding="utf-8")

    def inline(m: re.Match) -> str:
        name = m.group(1)
        fmt, mime = ("woff2", "font/woff2") if name.endswith("woff2") else ("truetype", "font/ttf")
        return f'url(data:{mime};base64,{b64((BOOK / "fonts" / name).read_bytes())}) format("{fmt}")'

    return "\n".join(re.sub(r"url\(fonts/([^)]+)\)", inline, r) for r in re.findall(r"@font-face\{[^}]+\}", html))


def jpeg(im: Image.Image, long_side: int, q: int) -> str:
    im = im.convert("RGB")
    im.thumbnail((long_side, long_side), Image.LANCZOS)
    buf = io.BytesIO()
    im.save(buf, "JPEG", quality=q, optimize=True)
    return "data:image/jpeg;base64," + b64(buf.getvalue())


def photos(used: set[str]) -> dict[str, str]:
    """name -> data URI, same sources as r33-choose (earlier mockups + the app's sample set); only the ones src.html names."""
    out: dict[str, str] = {}
    seen: list[bytes] = []
    for f in ["r1-book-styles.html", "r2-diary-magazine-options.html"]:
        html = (ROOT / "mockups" / f).read_text(encoding="utf-8", errors="ignore")
        for m in re.finditer(r"data:image/(?:jpeg|webp|png);base64,([A-Za-z0-9+/=]+)", html):
            raw = base64.b64decode(m.group(1))
            if hashlib.md5(raw).digest() not in [hashlib.md5(s).digest() for s in seen]:
                seen.append(raw)
    for i, name in {2: "field", 3: "cliff", 4: "haenyeo", 5: "coast", 6: "light", 7: "tangtree"}.items():
        out[name] = jpeg(Image.open(io.BytesIO(seen[i])), 720, 76)
    r24 = ROOT / "mockups/r24-home/photos"
    for name, f in {"hyeopjae": "hyeopjae.jpg", "seongsan": "seongsan.jpg", "udo": "udo.webp", "coffee": "d2.webp"}.items():
        out[name] = jpeg(Image.open(r24 / f), 800, 76)
    for f in sorted((ROOT / "app/assets/sample").glob("*.jpg")):
        out["s_" + f.stem] = "data:image/jpeg;base64," + b64(f.read_bytes())
    return {k: v for k, v in out.items() if k in used}


def main() -> None:
    src = (HERE / "src.html").read_text(encoding="utf-8")
    before, after, lay, limits = [], [], [], {}
    for t in THEMES:
        app_css = (BOOK / "themes" / t / "theme.css").read_text(encoding="utf-8")
        new_css = app_css.rstrip() + "\n\n" + (HERE / "type" / f"{t}.css").read_text(encoding="utf-8")
        (HERE / "themes" / t).mkdir(parents=True, exist_ok=True)
        (HERE / "themes" / t / "theme.css").write_text(new_css, encoding="utf-8", newline="\n")
        before.append(app_css)
        after.append(SCOPE.sub(r".n-\1", new_css))
        lay.append(re.sub(r"<!--.*?-->", "", (BOOK / "themes" / t / "layouts.html").read_text(encoding="utf-8"), flags=re.S))
        for d in json.loads((BOOK / "themes" / t / "layouts.json").read_text(encoding="utf-8")):
            limits[d["id"]] = {"kind": d["kind"], "texts": d["texts"]}
    used = set(re.findall(r"'([a-z_0-9]+)'", src))
    ph = photos(used)
    out = (
        src.replace("/*@FONTS*/", fonts_css())
        .replace("/*@BEFORE*/", "\n".join(before))
        .replace("/*@AFTER*/", "\n".join(after))
        .replace("<!--@LAYOUTS-->", "\n".join(lay))
        .replace("/*@PHOTOS*/", "const PH={" + ",".join(f'"{k}":"{v}"' for k, v in ph.items()) + "};")
        .replace("/*@LIMITS*/", "const LIM=" + json.dumps(limits, ensure_ascii=False) + ";")
    )
    (HERE / "index.html").write_text(out, encoding="utf-8")
    print(f"index.html {len(out.encode()) / 1e6:.2f} MB, {len(ph)} photos")


if __name__ == "__main__":
    main()
