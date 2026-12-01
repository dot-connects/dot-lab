# Inline site/js/fireworks.js into the lighting2 mockup (the artifact cannot import modules).
# With a path argument it also writes a standalone page (doctype + charset) for headless checks.
import pathlib, sys

d = pathlib.Path(__file__).parent
src = (d / "lighting2.src.html").read_text(encoding="utf-8")
fw = (d.parent / "site/js/fireworks.js").read_text(encoding="utf-8")
fw = fw.replace('import * as THREE from "three";', "").replace("export function makeShow", "function makeShow")
page = src.replace("/*FIREWORKS*/", fw)
(d / "lighting2.html").write_text(page, encoding="utf-8")
if len(sys.argv) > 1:
    head = '<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"></head><body style="margin:0">'
    pathlib.Path(sys.argv[1]).write_text(head + page + "</body></html>", encoding="utf-8")
