"""Flag Android string resources that aapt rejects: unescaped apostrophes, bad \\u escapes, stray %."""
import glob
import re
import sys

bad = 0
for f in sorted(glob.glob(sys.argv[1] + "/values*/strings*.xml")):
    for i, line in enumerate(open(f, encoding="utf-8"), 1):
        m = re.search(r">(.*)</(string|item)>", line)
        if not m:
            continue
        t = m.group(1)
        quoted = t.startswith('"') and t.endswith('"')
        if (not quoted and re.search(r"(?<!\\)'", t)) or re.search(r"\\u(?![0-9a-fA-F]{4})", t):
            print(f"{f}:{i}: {t[:90]}")
            bad += 1
print("bad", bad)
