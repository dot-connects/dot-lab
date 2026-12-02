#!/usr/bin/env bash
# Publish the built village to its own address, mung.dotconnects.kr (operator 12-02; was xmas.dotconnects.kr, which now redirects): the dot-connects/xmas repo
# serves index.html + js/dist with GitHub Pages. The lab copy under dot-lab/works stays as it is. Run after build.sh.
set -e
cd "$(dirname "$0")"
out="${TMPDIR:-/tmp}/xmas-publish"
rm -rf "$out"; git clone -q --depth 1 https://github.com/dot-connects/xmas.git "$out"
find "$out" -mindepth 1 -maxdepth 1 ! -name .git -exec rm -rf {} +
mkdir -p "$out/js/dist"; cp index.html "$out/"; cp js/dist/* "$out/js/dist/"
echo "mung.dotconnects.kr" > "$out/CNAME"; touch "$out/.nojekyll"
cd "$out"; git add -A
if git diff --cached --quiet; then echo "nothing new"; exit 0; fi
git commit -qm "publish $(date +%Y-%m-%dT%H:%M)"; git push -q; echo "published"
