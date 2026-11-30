#!/usr/bin/env bash
# One command for the whole bench (Git Bash, from research/seg-video):  bash bench/all.sh
# Heavy: run outside trading-protected windows. BelowNormal priority, 4 threads (bench/common.py).
set -euo pipefail
cd "$(dirname "$0")"
PY=../.venv/Scripts/python.exe
$PY clips.py                 # trims ../clips/*.webm (needs ../raw originals or claw-media) and samples ../frames
[ -d ../gt/a_hamster ] || $PY gt.py   # SAM 2.1-large pseudo-GT (~1 min/frame on CPU); keep the checked ../gt
$PY run.py live
$PY run.py grip
for r in mobilesam u2netp isnet effsam slimsam biref; do $PY run.py refine $r; done
$PY eval.py --strips "${BEST_PERSON:-G0}" "${BEST_ANIMAL:-G0}"
