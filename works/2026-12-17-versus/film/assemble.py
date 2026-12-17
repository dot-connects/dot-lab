"""Join s1..s7 into film.mp4 with a title over the first shot and a result card at the end.
Numbers on the card come from one run of ../proto (seeded physics sim); KO thresholds there are assumptions."""
import subprocess
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).parent
W, H = 720, 1280
BOLD = "C:/Windows/Fonts/malgunbd.ttf"
SHOTS = [f"s{i}" for i in range(1, 8)]
RESULT = [("오타니 승 · 12.8초 KO", 58), ("배트 17번 적중 · 최대 310 J", 34), ("펀치 9번 적중 · 최대 72 J", 34),
          ("결과는 물리 시뮬레이션이 정했습니다", 28), ("키·체중은 실제 값, 스윙·펀치 속도와 KO 기준은 가정", 24)]


def text_png(path: Path, lines: list[tuple[str, int]], y0: int, dim: bool) -> None:
    im = Image.new("RGBA", (W, H), (0, 0, 0, 200 if dim else 0))
    d = ImageDraw.Draw(im)
    y = y0
    for t, size in lines:
        f = ImageFont.truetype(BOLD, size)
        w = d.textlength(t, font=f)
        d.text(((W - w) / 2, y), t, font=f, fill="white", stroke_width=0 if dim else 4, stroke_fill="black")
        y += int(size * 1.6)
    im.save(path)


def ff(*args: str) -> None:
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", *args], check=True)


text_png(HERE / "title.png", [("오타니 vs 은가누", 72), ("배트를 들면 이길까?", 44)], 150, False)
text_png(HERE / "result.png", RESULT, 470, True)
norm = []
for s in SHOTS:
    out = HERE / f"_{s}.mp4"
    ff("-i", str(HERE / f"{s}.mp4"), "-vf", f"scale={W}:{H},fps=30,format=yuv420p", "-c:v", "libx264", "-crf", "18",
       "-c:a", "aac", "-ar", "44100", "-ac", "2", str(out))
    norm.append(out)
(HERE / "_list.txt").write_text("".join(f"file '{p.name}'\n" for p in norm))
ff("-f", "concat", "-safe", "0", "-i", str(HERE / "_list.txt"), "-c", "copy", str(HERE / "_body.mp4"))
# freeze the last frame under the result card for 3 s
ff("-sseof", "-0.1", "-i", str(HERE / "_body.mp4"), "-frames:v", "1", str(HERE / "_last.png"))
ff("-loop", "1", "-t", "3", "-i", str(HERE / "_last.png"), "-i", str(HERE / "result.png"),
   "-f", "lavfi", "-t", "3", "-i", "anullsrc=r=44100:cl=stereo",
   "-filter_complex", "[0][1]overlay,fps=30,format=yuv420p", "-c:v", "libx264", "-crf", "18", "-c:a", "aac", "-shortest",
   str(HERE / "_end.mp4"))
(HERE / "_list2.txt").write_text("file '_body.mp4'\nfile '_end.mp4'\n")
ff("-f", "concat", "-safe", "0", "-i", str(HERE / "_list2.txt"), "-i", str(HERE / "title.png"),
   "-filter_complex", "[0:v][1]overlay=enable='lt(t,2.5)',format=yuv420p", "-c:v", "libx264", "-crf", "20",
   "-c:a", "aac", str(HERE / "film.mp4"))
print("film.mp4")
