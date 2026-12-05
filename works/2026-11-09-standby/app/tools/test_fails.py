"""Print failing unit tests from the JUnit XML (Hangul in messages may be \\uXXXX-escaped by the test)."""
import glob
import os
import re
import sys
import time

pattern = sys.argv[1] if len(sys.argv) > 1 else "."
root = os.path.expandvars(r"%LOCALAPPDATA%/standby-build/standby/test-results/testPublicDebugUnitTest/*.xml")
for f in sorted(glob.glob(root)):
    if not re.search(pattern, f):
        continue
    s = open(f, encoding="utf-8").read()
    n, fails, errs = re.search(r'tests="(\d+)".*?failures="(\d+)" errors="(\d+)"', s).groups()
    if fails != "0" or errs != "0" or pattern != ".":
        print(f.split("TEST-")[-1], time.strftime("%H:%M", time.localtime(os.path.getmtime(f))), n, fails, errs)
    for m in re.finditer(r'<testcase name="([^"]+)"[^>]*>\s*<(?:failure|error) message="([^"]{0,1500})', s):
        msg = re.sub(r"\\u([0-9a-f]{4})", lambda x: chr(int(x.group(1), 16)), m.group(2))
        print("  ", m.group(1), "|", msg.replace("&lt;", "<").replace("&gt;", ">")[:1200])
