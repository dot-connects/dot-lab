#!/bin/sh
# Reel v11 app takes (heavy-job rule: one render, BelowNormal, 2 logical threads via rr.ps1).
# Needs: python -m http.server 8766 --bind 127.0.0.1 --directory C:/DC/DD/dot-lab
cd "$(dirname "$0")"
RR="powershell -NoProfile -File $1"
B="home.html?look=oneui&wallsharp&wall=wall-real.jpg"
[ "$2" = all ] && $RR "catch-felt.html" 225 out-catch11
$RR "$B&wx=none&wxAt=99999&x=96" 75 out-open11
$RR "$B&wx=snow&zoom=2.2&wxAt=300" 100 out-wx11-snow
$RR "$B&wx=rain&zoom=2.2&wxAt=300" 62 out-wx11-rain
$RR "$B&wx=sun&zoom=2.2&wxAt=300" 75 out-wx11-sun
$RR "endcard.html?v=7&line=우리 아이, 이제 폰에 데리고 다녀요" 128 out-end11
