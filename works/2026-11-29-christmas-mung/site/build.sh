#!/usr/bin/env bash
# One bundle against the Pages 10-minute cache (review 19): js/dist/app.js + hashed chunks. three and other CDN URLs stay
# external. Then bump ?v= in index.html. Run from this folder: bash build.sh
set -e
cd "$(dirname "$0")"
rm -f js/dist/c-*.js
npx --yes esbuild@0.24.0 js/main.js --bundle --format=esm --splitting --minify --outdir=js/dist --entry-names=app --chunk-names=c-[hash] \
  --external:three '--external:https://*' --log-level=warning
cp js/seg-worker.js js/blob.js js/ex-photo.jpg js/ex-fluff.jpg js/dist/
v=$(date +%s)
sed -i -E "s#js/(main|dist/app)\.js(\?v=[0-9]+)?#js/dist/app.js?v=$v#" index.html
echo "built v=$v"
