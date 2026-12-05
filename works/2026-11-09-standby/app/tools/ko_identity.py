"""Korean identity check for the i18n move (T-0203, 2026-12-05).

Every Korean string literal that existed in standby/src/{main,public} at the base commit must still produce the same
Korean text: either the literal is still in the code, or it is a `values-ko` string. Template literals ("${n}분") are
compared with their `${...}`/`$x` parts and the resource's `%1$s`/`%d` args both replaced by a placeholder.

usage: python tools/ko_identity.py <base-commit>     (run from the app/ folder; exits 1 when something is missing)
"""
from __future__ import annotations

import glob
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

HANGUL = re.compile(r"[가-힣]")
LIT = re.compile(r'"((?:[^"\\]|\\.)*)"')
TEMPLATE = re.compile(r"\$\{[^}]*\}|\$[A-Za-z_][A-Za-z0-9_.]*")
ARG = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdf]")
SKIP_LINE = re.compile(r"^\s*(//|\*|/\*)")
REL = "standby/src"


def norm(s: str) -> str:
    return re.sub(r"\s+", " ", s).strip()


def literals(text: str) -> set[str]:
    out: set[str] = set()
    for line in text.splitlines():
        if SKIP_LINE.match(line):
            continue
        for m in LIT.finditer(line):
            v = m.group(1)
            if HANGUL.search(v):
                out.add(v.replace('\\"', '"').replace("\\n", "\n").replace("\\'", "'"))
    return out


def base_literals(commit: str) -> dict[str, set[str]]:
    files = subprocess.run(["git", "ls-tree", "-r", "--name-only", commit, "--", f"{REL}/main", f"{REL}/public"],
                           capture_output=True, text=True, check=True).stdout.split()
    res: dict[str, set[str]] = {}
    for f in files:
        if not f.endswith(".kt"):
            continue
        rel = f
        body = subprocess.run(["git", "show", f"{commit}:./{f}"], capture_output=True, text=True, encoding="utf-8").stdout
        for v in literals(body):
            res.setdefault(v, set()).add(rel.split("/sb/")[-1])
    return res


def ko_resources() -> set[str]:
    vals: set[str] = set()
    for f in glob.glob(f"{REL}/main/res/values-ko/*.xml"):
        for el in ET.parse(f).getroot().iter():
            if el.tag in ("string", "item") and el.text:
                t = el.text
                if t.startswith('"') and t.endswith('"'):
                    t = t[1:-1]
                vals.add(t.replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n").replace("\\@", "@").replace("\\?", "?"))
    return vals


def current_literals() -> set[str]:
    out: set[str] = set()
    for f in glob.glob(f"{REL}/main/**/*.kt", recursive=True) + glob.glob(f"{REL}/public/**/*.kt", recursive=True):
        out |= literals(open(f, encoding="utf-8").read())
    return out


def main() -> int:
    base = base_literals(sys.argv[1])
    have = {norm(v) for v in ko_resources() | current_literals()}
    def shape(v: str) -> str:
        return norm(TEMPLATE.sub("@", ARG.sub("@", v)).replace("%%", "%"))

    have_tpl = {shape(v) for v in ko_resources() | current_literals()}
    missing = []
    for v, where in sorted(base.items()):
        if norm(v) in have:
            continue
        if shape(v) in have_tpl:
            continue
        missing.append((v, sorted(where)))
    for v, where in missing:
        print(f"MISSING  {v!r}  <- {', '.join(where)}")
    print(f"base literals {len(base)}, missing {len(missing)}")
    return 1 if missing else 0


if __name__ == "__main__":
    sys.exit(main())
