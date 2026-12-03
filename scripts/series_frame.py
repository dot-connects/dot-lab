"""Series reel frame: the work reel inside a phone frame + "N번째 그냥 시켜본 것" title + tester line (operator 2026-11-20)."""
import subprocess, sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).parent / "_series_frame"  # intermediate PNGs
OUT.mkdir(exist_ok=True)
FONT = r"C:\Windows\Fonts\NotoSansKR-VF.ttf"
W, H = 1080, 1920
# phone layouts: "now" (default) and "big" = a 25% larger screen, thinner bezel, smaller title (operator 12-04, mung)
LAYOUTS = {
    "now": dict(SH=1340, SY=318, PAD=16, CHIP=92, TITLE=168, TPX=80),
    "big": dict(SH=1500, SY=262, PAD=12, CHIP=54, TITLE=118, TPX=72),
}

WORKS_DIR = Path(__file__).resolve().parent.parent / "works"


def load(slug: str) -> dict:
    """Frame settings from works/<slug>/manifest.json "series": {n, name, desc, bg, ink, sub, accent} (colours = RGB lists; optional cta, cta_sub = the two end lines)."""
    m = __import__("json").loads((WORKS_DIR / slug / "manifest.json").read_text(encoding="utf-8"))
    c = dict(m["series"])
    for k in ("bg", "ink", "sub", "accent"):
        c[k] = tuple(c[k])
    c["src"] = str(WORKS_DIR / slug / m["media"].get("reel_src", "out/reel.mp4"))
    return c


def font(size: int, weight: int) -> ImageFont.FreeTypeFont:
    f = ImageFont.truetype(FONT, size)
    f.set_variation_by_axes([weight])
    return f


def centered(d: ImageDraw.ImageDraw, y: int, parts: list[tuple[str, ImageFont.FreeTypeFont, tuple]]) -> None:
    widths = [d.textlength(t, font=f) for t, f, _ in parts]
    x = (W - sum(widths)) / 2
    for (t, f, c), w in zip(parts, widths):
        d.text((x, y), t, font=f, fill=c)
        x += w


def build(key: str) -> None:
    c = load(key)
    L = LAYOUTS[c.get("layout", "now")]   # manifest series.layout picks one; other works keep "now"
    SH, SY, PAD = L["SH"], L["SY"], L["PAD"]
    SW = round(SH * 1080 / 1920)
    SX = (W - SW) // 2
    # background + title + phone body
    bg = Image.new("RGB", (W, H), c["bg"])
    d = ImageDraw.Draw(bg)
    chip = font(30, 600)
    label = "그냥 시켜봄"
    lw = d.textlength(label, font=chip)
    d.rounded_rectangle(((W - lw) / 2 - 22, L["CHIP"], (W + lw) / 2 + 22, L["CHIP"] + 50), 25, outline=c["sub"], width=2)
    d.text(((W - lw) / 2, L["CHIP"] + 6), label, font=chip, fill=c["sub"])
    big = font(L["TPX"], 800)
    centered(d, L["TITLE"], [(f"{c['n']}번째", big, c["accent"]), (" 그냥 시켜본 것", big, c["ink"])])
    d.rounded_rectangle((SX - PAD, SY - PAD, SX + SW + PAD, SY + SH + PAD), 72, fill=(17, 17, 19))
    d.rounded_rectangle((SX - PAD + 3, SY - PAD + 3, SX + SW + PAD - 3, SY + SH + PAD - 3), 69, outline=(70, 70, 76), width=2)
    bg.save(OUT / f"{key}-bg.png")
    # rounded screen mask
    m = Image.new("L", (SW, SH), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, SW - 1, SH - 1), 56, fill=255)
    m.save(OUT / f"{key}-mask.png")
    # bottom lines: A = what it is, B = tester call
    ty = SY + SH + PAD + 34
    for tag, parts in (
        ("a", [[(c["name"], font(44, 800), c["ink"]), ("  ·  " + c["desc"], font(36, 500), c["sub"])]]),
        ("b", [[(c.get("cta", "지금 테스터 모집 중"), font(44, 800), c["accent"])],   # "cta"/"cta_sub": a web game has no testers to recruit
               [(c.get("cta_sub", "많이 써 주시면 진짜 출시해 볼게요"), font(34, 500), c["sub"])]]),
    ):
        im = Image.new("RGBA", (W, H - ty), (0, 0, 0, 0))
        dd = ImageDraw.Draw(im)
        y = 0 if len(parts) > 1 else 22
        for line in parts:
            centered(dd, y, line)
            y += 60
        im.save(OUT / f"{key}-{tag}.png")

    dur = float(subprocess.check_output(
        ["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", c["src"]]).decode())
    sw = dur - 4.0  # switch to tester line for the last 4 s
    fc = (
        f"[0:v]scale={SW}:{SH},format=rgba[v];[2:v]format=gray[m];[v][m]alphamerge[r];"
        f"[1:v][r]overlay={SX}:{SY}[o1];"
        f"[3:v]format=rgba,fade=t=out:st={sw}:d=0.4:alpha=1[a];"
        f"[4:v]format=rgba,fade=t=in:st={sw}:d=0.4:alpha=1[b];"
        f"[o1][a]overlay=0:{ty}[o2];[o2][b]overlay=0:{ty},format=yuv420p[out]"
    )
    dst = Path(c["src"]).parent / "framed-v1.mp4"
    cmd = ["ffmpeg", "-v", "error", "-y", "-threads", "2", "-i", c["src"],
           "-loop", "1", "-t", f"{dur}", "-i", str(OUT / f"{key}-bg.png"),
           "-loop", "1", "-t", f"{dur}", "-i", str(OUT / f"{key}-mask.png"),
           "-loop", "1", "-t", f"{dur}", "-i", str(OUT / f"{key}-a.png"),
           "-loop", "1", "-t", f"{dur}", "-i", str(OUT / f"{key}-b.png"),
           "-filter_complex", fc, "-map", "[out]", "-map", "0:a", "-c:v", "libx264", "-preset", "medium",
           "-crf", "20", "-r", "30", "-c:a", "copy", "-shortest", "-movflags", "+faststart", str(dst)]
    subprocess.run(cmd, check=True)
    print(dst)


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit("usage: python scripts/series_frame.py <work-slug> [...]  (needs a \"series\" block in its manifest)")
    for k in sys.argv[1:]:
        build(k)
