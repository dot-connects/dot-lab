#!/bin/sh
# Reel v12 weather takes: the act drawn by the app's WxActView (ReelWxFramesTest -> out-wx12/), heavy-job rule via rr.ps1.
# Needs: python -m http.server 8766 --bind 127.0.0.1 --directory C:/DC/DD/dot-lab
cd "$(dirname "$0")"
RR="powershell -NoProfile -File $1"
B="home.html?look=oneui&wallsharp&wall=wall-real.jpg&wx3d"
$RR "$B&wx=cold&zoom=2.2&wxAt=300" 126 out-wx12-cold
$RR "$B&wx=rain&zoom=2.2&wxAt=300" 95 out-wx12-rain
$RR "$B&wx=sun&zoom=2.2&wxAt=300" 125 out-wx12-sun
