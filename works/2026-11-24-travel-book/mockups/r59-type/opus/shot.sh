# usage: shot.sh page.html out.png width height
D="$(cygpath -m "$(dirname "$(realpath "$0")")")"
"/c/Program Files/Google/Chrome/Application/chrome.exe" --headless=new --disable-gpu --hide-scrollbars --allow-file-access-from-files --force-device-scale-factor=2 --window-size=${3:-500},$((${4:-892}+120)) --virtual-time-budget=6000 --user-data-dir="$(cygpath -m "$TEMP")/r59opus" --screenshot="$D/$2" "file:///$D/$1" 2>/dev/null
