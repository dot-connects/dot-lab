"""Jump / stutter check of a cut: python measure.py ../out/preview-silent.mp4
ffmpeg scene score per frame (a position jump or hard cut shows as a spike) and mpdecimate with tight thresholds (frames equal to the one before; the default ones also drop slow drifts)."""
import re
import statistics
import subprocess
import sys

src = sys.argv[1]
err = subprocess.run(["ffmpeg", "-threads", "2", "-i", src, "-vf", "select='gte(scene,0)',metadata=print", "-f", "null", "-"],
                     capture_output=True, text=True).stderr
times = [float(x) for x in re.findall(r"pts_time:([\d.]+)", err)]
scores = [float(x) for x in re.findall(r"scene_score=([\d.]+)", err)]
sc = list(zip(times, scores))
print("frames", len(sc), "median scene score", round(statistics.median(scores), 4), "max", max(scores))
print("top:", [(round(a, 2), round(b, 3)) for a, b in sorted(sc, key=lambda x: -x[1])[:14]])
err = subprocess.run(["ffmpeg", "-threads", "2", "-i", src, "-vf", "mpdecimate=hi=128:lo=64:frac=0.02,showinfo", "-f", "null", "-"], capture_output=True, text=True).stderr
kept = {round(float(x) * 30) for x in re.findall(r"pts_time:([\d.]+)", err)}
runs: list[list[int]] = []
for n in (n for n in range(len(sc)) if n not in kept):
    if runs and runs[-1][1] == n - 1:
        runs[-1][1] = n
    else:
        runs.append([n, n])
print("repeated frames", sum(b - a + 1 for a, b in runs), "runs (s):", [(round(a / 30, 2), round(b / 30, 2)) for a, b in runs])
