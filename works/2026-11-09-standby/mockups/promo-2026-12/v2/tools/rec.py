"""Record the real app on the emulator: write a config, start the stand screen, screenrecord, pull.

    python rec.py setup                 install + permissions + demo data (once per boot)
    python rec.py clip NAME SECS JSON   config overrides as JSON, e.g. '{"myClocks":["FADE"]}'
Config goes in through run-as (debuggable build), so no app code is touched. Clips land in v2/rec/NAME.mp4.
"""
import json, os, subprocess, sys, time
from xml.sax.saxutils import escape

HERE = os.path.dirname(os.path.abspath(__file__))
REC = os.path.join(os.path.dirname(HERE), "rec")
os.makedirs(REC, exist_ok=True)
ADB = os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk", "platform-tools", "adb.exe")
PKG = "kr.dot.standby"   # personal release 0.7.0 (12-02 23:43): the newest build on disk; root on the emulator writes its prefs
APK = os.path.join(os.environ["LOCALAPPDATA"], "standby-build", "standby", "outputs", "apk", "personal", "release", "stand-screen-personal-release.apk")
ACT = f"{PKG}/kr.dot.sb.platform.StandbyActivity"
NOW = "120309412026.00"  # every clip starts at 9:41 (MMDDhhmmYYYY.ss)
# the operator's digital clock (2026-12-03 captures): Titan One, picked apricot, date + weather line on
DIGITAL = {"font": "TITAN", "weight": 400, "color": 0xFFFDC179, "showInfo": True, "sizePct": 100}
BOARDS = [
    {"id": "p1", "name": "한눈에", "layout": "BIG2", "slots": [["CLOCK"], ["AGENDA"], ["WEATHER"]], "accent": None, "clockFace": "DIGITAL"},
    {"id": "p2", "name": "추억", "layout": "TWO", "slots": [["MEMORIES"], ["CALENDAR"]], "accent": None, "clockFace": "DIGITAL"},
    {"id": "p3", "name": "네 칸", "layout": "FOUR", "slots": [["WEATHER"], ["CALENDAR"], ["TIMER"], ["BATTERY"]], "accent": None, "clockFace": "DIGITAL"},
    {"id": "p4", "name": "잠자리", "layout": "THREE", "slots": [["CLOCK"], ["DDAY"], ["SLEEP"]], "accent": None, "clockFace": "ANALOG"},
]
BASE = {"v": 17, "theme": "IPHONE", "startPage": 2, "nightMode": "OFF", "displayOff": "NEVER", "burnInShift": False,
        "rotateClocks": True, "use24h": False, "styles": {"DIGITAL": DIGITAL}, "usageEnabled": False, "boards": BOARDS,
        "myClocks": ["DIGITAL"], "showNotifications": False, "startOnCharge": False,
        "ddays": [{"name": "크리스마스", "date": "2026-12-25"}],
        "tipsSeen": ["PULL_DOWN", "CLOCK_SWIPE", "CLOCK_HOLD", "PHOTOS_SWIPE", "BOARD_HOLD", "BANNER_UP", "SIDE_KEY", "TIMER_HOLD", "NOTIF_SWIPE", "STACK_SWIPE", "CLOCK_CARD", "TENT"]}
EXTRA: dict = {}   # photoFolders etc. learned from the device (rec/_extra.json)


def adb(*a: str, check: bool = False) -> str:
    r = subprocess.run([ADB, *a], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if check and r.returncode:
        raise SystemExit(f"adb {a}: {r.stdout}{r.stderr}")
    return (r.stdout + r.stderr).strip()


def sh(cmd: str) -> str:
    return adb("shell", cmd)


def put_config(over: dict) -> None:
    extra = json.load(open(os.path.join(REC, "_extra.json"), encoding="utf-8")) if os.path.exists(os.path.join(REC, "_extra.json")) else {}
    cfg = {**BASE, **extra, **over}
    cfg["styles"] = {**BASE["styles"], **over.get("styles", {})}
    xml = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    <string name=\"json\">"
           + escape(json.dumps(cfg, ensure_ascii=False), {'"': "&quot;"}) + "</string>\n</map>\n")
    p = os.path.join(REC, "_config.xml")
    open(p, "w", encoding="utf-8", newline="\n").write(xml)
    sh(f"am force-stop {PKG}")
    adb("push", p, "/data/local/tmp/c.xml")
    d = f"/data/data/{PKG}"
    sh(f"mkdir -p {d}/shared_prefs && cp /data/local/tmp/c.xml {d}/shared_prefs/standby_config.xml && "
       f"chown -R $(stat -c %u:%g {d}) {d}/shared_prefs && chmod 660 {d}/shared_prefs/standby_config.xml && restorecon -R {d}/shared_prefs")
    sh(f"date {NOW}")


def shape(kind: str = "bar", land: bool = True) -> None:
    """Screen shape, the same dp sizes the app's own screenshot tests use (ShotKit)."""
    size, dens = {"bar": (None, 480), "fold_cover": ("950x1502", 320), "fold_inner": ("1408x1864", 320), "flip": ("724x800", 320)}[kind]
    sh("wm size " + (size or "reset")); sh(f"wm density {dens}")
    global LAND
    LAND = land
    sh("wm user-rotation lock " + ("1" if land else "0"))
    time.sleep(2.5)


LAND = True


def oriented() -> bool:
    for _ in range(6):
        m = sh("dumpsys window displays | grep -oE 'cur=[0-9]+x[0-9]+' | head -1").split("=")[-1].split("x")
        if len(m) == 2 and m[0].isdigit():
            return (int(m[0]) > int(m[1])) == LAND
        time.sleep(2)
    return True


def start() -> None:
    print(sh(f"am start -n {ACT} --ez kr.dot.sb.TILE true")[:200])


def record(name: str, secs: float, during=None) -> str:
    """The emulator's own recorder (constant 30 fps, the panel as the host draws it; the in-guest screenrecord gave ~5 fps).
    [during] runs once it is rolling (taps, swipes, sensor changes)."""
    out = os.path.join(REC, name + ".webm")
    if os.path.exists(out):
        os.remove(out)
    adb("emu", "screenrecord", "start", "--time-limit", str(int(secs + 3)), "--fps", "30", "--bit-rate", "20000000", out.replace("\\", "/"))
    t0 = time.time()
    time.sleep(0.5)
    if during:
        during()
    time.sleep(max(0, secs - (time.time() - t0)))
    adb("emu", "screenrecord", "stop")
    for _ in range(20):   # the file is closed a moment after stop
        time.sleep(0.5)
        a1 = os.path.getsize(out) if os.path.exists(out) else 0
        time.sleep(0.5)
        if a1 and a1 == os.path.getsize(out):
            break
    print(name, os.path.getsize(out) // 1024 if os.path.exists(out) else 0, "KB")
    return out


def drawn() -> bool:
    """The app has drawn: no splash window left and something other than black above the navigation strip."""
    if "Splash Screen" in sh("dumpsys window windows | grep 'Splash Screen' | head -1"):
        return False
    if "StandbyActivity" not in sh("dumpsys window | grep mCurrentFocus"):
        return False
    from PIL import Image
    import io as _io
    raw = subprocess.run([ADB, "exec-out", "screencap", "-p"], capture_output=True).stdout
    try:
        im = Image.open(_io.BytesIO(raw)).convert("L").resize((240, 108))
    except Exception:
        return False
    px = list(im.crop((0, 0, 240, 96)).getdata())
    return sum(p > 40 for p in px) > len(px) * 0.002


def good(path: str) -> bool:
    """A recording that opens, has frames, and whose last frame is not black."""
    from PIL import Image
    tmp = os.path.join(REC, "_last.jpg")
    if os.path.exists(tmp):
        os.remove(tmp)
    if not os.path.exists(path) or os.path.getsize(path) < 20000:
        return False
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-threads", "2", "-sseof", "-0.4", "-i", path, "-frames:v", "1", "-vf", "scale=270:-2", tmp], capture_output=True)
    if not os.path.exists(tmp):
        return False
    px = list(Image.open(tmp).convert("L").getdata())
    return sum(p > 40 for p in px) > len(px) * 0.002


def clip(name: str, secs: float, over: dict, settle: float = 2.0, during=None) -> str:
    out = ""
    for attempt in range(3):
        put_config(over)
        start()
        for _ in range(25):
            time.sleep(2)
            if drawn():
                break
        time.sleep(settle)
        if not oriented():
            sh("wm user-rotation lock " + ("1" if LAND else "0")); time.sleep(3)
        out = record(name, secs, during)
        if good(out) and drawn() and oriented():
            print("OK", name, flush=True)
            return out
        print("retry", name, attempt, flush=True)
    print("BAD", name, flush=True)
    return out


FIX = os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(V2 := os.path.dirname(HERE)))), "app", "standby", "src", "test", "resources", "fixtures")
FACES = {  # clip -> FaceId; the eleven the operator likes first, then the rest for the wall (no 파스텔 / 공 숫자 / 한글 시계)
    "f_digital": "DIGITAL", "f_relief_square": "RELIEF_SQUARE", "f_big_analog": "BIG_ANALOG", "f_fade": "FADE", "f_glass_photo": "GLASS_PHOTO",
    "f_modular": "MODULAR", "f_analog": "ANALOG", "f_flip": "FLIP", "f_split": "SPLIT", "f_sticker": "STICKER", "f_lcd": "LCD",
    "f_thin": "THIN", "f_color_block": "COLOR_BLOCK", "f_led": "LED", "f_dot_matrix": "DOT_MATRIX", "f_wall": "WALL", "f_calendar": "CALENDAR",
    "f_day_bar": "DAY_BAR", "f_rim": "RIM", "f_relief": "RELIEF", "f_relief_digital": "RELIEF_DIGITAL", "f_world": "WORLD", "f_float": "FLOAT",
    "f_photos_time": "PHOTOS_TIME",
}
LIKED = list(FACES)[:11]
THEMES = ["IPHONE", "DAYPAPER", "RADIO", "MOODLIGHT", "SKY", "NEON", "TERMINAL"]


def setup() -> None:
    print(adb("root")); time.sleep(3); adb("wait-for-device")
    print(adb("install", "-r", "-g", APK)[-120:])
    for p in ("READ_CALENDAR", "POST_NOTIFICATIONS"):
        sh(f"pm grant {PKG} android.permission.{p}")
    for p in ("com.google.android.apps.messaging", "com.google.android.apps.photos", "com.google.android.youtube"):   # not the search box: the launcher hangs without it
        sh(f"pm disable-user --user 0 {p}")
    sh("settings put system accelerometer_rotation 0"); sh("wm user-rotation lock 1")
    sh("settings put global auto_time 0"); sh("settings put global auto_time_zone 0"); sh("setprop persist.sys.timezone Asia/Seoul")
    sh("settings put system time_12_24 12"); sh(f"cmd locale set-app-locales {PKG} --locales ko-KR")
    sh("settings put system screen_off_timeout 1800000"); sh("svc power stayon true")
    sh("settings put secure immersive_mode_confirmations confirmed"); sh("settings put global policy_control immersive.full=*")
    adb("emu", "power", "ac", "on"); adb("emu", "power", "status", "charging"); adb("emu", "power", "capacity", "82")
    adb("emu", "sensor", "set", "light", "400")
    sh(f"date {NOW}")
    if "nodemo" not in sys.argv:
        demo()
    print(sh("wm size; wm density; date"))


def demo() -> None:
    """Demo data the cards read: a local calendar with today's events, dated photos, a 6:30 alarm."""
    import datetime
    day = datetime.datetime(2026, 12, 3)
    ms = lambda h, m=0: int((day.replace(hour=h, minute=m) - datetime.datetime(1970, 1, 1, 9)).total_seconds() * 1000)  # KST
    cal = ('content insert --uri "content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=demo&account_type=LOCAL" '
           '--bind account_name:s:demo --bind account_type:s:LOCAL --bind name:s:demo --bind calendar_displayName:s:demo '
           '--bind calendar_color:i:-11958553 --bind calendar_access_level:i:700 --bind ownerAccount:s:demo --bind visible:i:1 --bind sync_events:i:1')
    ev = lambda title, a, b: (f'content insert --uri content://com.android.calendar/events --bind calendar_id:i:$CID --bind "title:s:{title}" '
                              f'--bind dtstart:l:{a} --bind dtend:l:{b} --bind eventTimezone:s:Asia/Seoul')
    lines = [cal, "CID=$(content query --uri content://com.android.calendar/calendars --projection _id --where \"account_name='demo'\" | sed -n 's/.*_id=\\([0-9]*\\).*/\\1/p' | head -1)", "echo cal=$CID",
             ev("팀 회의", ms(10, 30), ms(11, 30)), ev("병원 예약", ms(13), ms(14)), ev("엄마 생신 선물 사기", ms(17), ms(18)),
             ev("헬스", ms(19), ms(20)), ev("독서 모임", ms(22, 30), ms(23, 30))
]
    p = os.path.join(REC, "_demo.sh")
    open(p, "w", encoding="utf-8", newline="\n").write("\n".join(lines) + "\n")
    adb("push", p, "/data/local/tmp/demo.sh"); print(sh("sh /data/local/tmp/demo.sh")[-300:])
    sh("mkdir -p /sdcard/DCIM/Demo")
    for src, dst in (("memory.jpg", "IMG_20231203_154010.jpg"), ("photo.jpg", "IMG_20261120_171500.jpg"), ("cafe.jpg", "IMG_20261028_141200.jpg"), ("art.jpg", "IMG_20261101_110500.jpg")):
        adb("push", os.path.join(FIX, src), f"/sdcard/DCIM/Demo/{dst}")
    pick_photos()


def ui() -> dict:
    import re
    x = sh("uiautomator dump /sdcard/u.xml >/dev/null; cat /sdcard/u.xml")
    return {m.group(1): ((int(m.group(2)) + int(m.group(4))) // 2, (int(m.group(3)) + int(m.group(5))) // 2)
            for m in re.finditer(r'(?:text|content-desc)="([^"]+)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)}


def tap(name: str, wait: float = 4, tries: int = 6) -> None:
    for _ in range(tries):
        d = ui()
        if "Wait" in d and name != "Wait":   # an "isn't responding" dialog of some system app
            sh("input tap %d %d" % d["Wait"]); time.sleep(4); continue
        if name in d:
            sh("input tap %d %d" % d[name]); time.sleep(wait); return
        sh("input swipe 1200 780 1200 300 400"); time.sleep(2)   # folder rows start under the bottom bar in landscape
    raise SystemExit(f"no '{name}' on screen: {list(d)[:12]}")


def pick_photos() -> None:
    """Pick DCIM/Demo in the app's own 사진 settings (a real folder grant; the app only reads picked folders)."""
    if os.path.exists(os.path.join(REC, "_extra.json")):
        os.remove(os.path.join(REC, "_extra.json"))
    put_config({})
    sh(f"am start -n {PKG}/kr.dot.sb.settings.SettingsActivity --es section photos"); time.sleep(8)
    tap("고르기", 6)
    if "Demo" not in ui():
        tap("DCIM")
    tap("Demo"); tap("USE THIS FOLDER"); tap("ALLOW", 6)
    json.dump({"photoFolders": ["content://com.android.externalstorage.documents/tree/primary%3ADCIM%2FDemo"]}, open(os.path.join(REC, "_extra.json"), "w"))
    print("photos:", [k for k in ui() if "Demo" in k or "4" in k][:4])


def shot(name: str) -> str:
    out = os.path.join(REC, name + ".png")
    with open(out, "wb") as f:
        f.write(subprocess.run([ADB, "exec-out", "screencap", "-p"], capture_output=True).stdout)
    return out


def swipe_left() -> None:
    W, H = 2400, 1080   # landscape bar
    sh(f"input swipe {int(W * .78)} {H // 2} {int(W * .22)} {H // 2} 260")


def faces(only: list[str] | None = None) -> None:
    shape("bar")
    for clip_name, face in FACES.items():
        if (only and clip_name not in only) or (not only and clip_name not in LIKED):
            continue
        clip(clip_name, 3, {"myClocks": [face]})


def pages() -> None:
    shape("bar")
    for i in range(4):   # sw0 = clock page -> board 1, sw1 = board 1 -> 2, ...
        clip(f"sw{i}", 4, {"startPage": 2 + i}, during=lambda: (time.sleep(.6), swipe_left()))


def themes() -> None:
    shape("bar")
    for th in THEMES:
        clip("th_" + th.lower(), 2, {"theme": th, "startPage": 3})
    for th in ("DAYPAPER", "SKY", "IPHONE"):
        clip("th2_" + th.lower(), 2, {"theme": th, "startPage": 5})


def shapes() -> None:
    shape("bar"); clip("s_land", 3, {"myClocks": ["MODULAR"]})
    shape("bar", land=False); clip("s_port", 3, {"myClocks": ["MODULAR"]})
    for kind, name, face in (("fold_inner", "s_fold", "BIG_ANALOG"), ("flip", "s_flip", "FADE")):   # stills: the recorder letterboxes an overridden size
        shape(kind); put_config({"myClocks": [face]}); start()
        for _ in range(25):
            time.sleep(2)
            if drawn():
                break
        time.sleep(3); shot(name); print("still", name, flush=True)
    shape("bar")


def night() -> None:
    """Fold cover shape: the day screen, the app's own night screen, and (if the light sensor takes) the change between them."""
    always = {"nightMode": "SCHEDULE", "nightStartHour": 0, "nightEndHour": 23}
    adb("emu", "sensor", "set", "light", "400")
    shape("fold_cover")
    clip("n_day", 2, {"nightMode": "OFF"})
    clip("n_night", 2, always)
    clip("n_cover", 22, {"nightMode": "AUTO"}, during=lambda: (time.sleep(1.0), adb("emu", "sensor", "set", "light", "0")))
    adb("emu", "sensor", "set", "light", "400")
    shape("bar")
    clip("x_night", 2, {**always, "startPage": 6})


def late() -> None:
    """What the third run lost when the emulator died: the flip cover still and the settings screen."""
    shape("flip"); put_config({"myClocks": ["FADE"]}); start()
    for _ in range(25):
        time.sleep(2)
        if drawn():
            break
    time.sleep(3); shot("s_flip"); print("still s_flip", flush=True)
    settings()


def extras() -> None:
    shape("bar")
    cal = {"id": "c1", "name": "달력", "layout": "TWO", "slots": [["CLOCK"], ["CALENDAR"]], "accent": None, "clockFace": "ANALOG"}
    clip("x_cal", 2, {"calendarStyle": "BIG_DATE", "boards": [cal], "startPage": 3})


def settings() -> None:
    """The new light settings screen, portrait, with one slow scroll."""
    put_config({})
    sh("wm size reset"); sh("wm density reset"); sh("settings put system user_rotation 0"); time.sleep(2.5)
    print(sh(f"am start -n {PKG}/kr.dot.sb.settings.SettingsActivity")[:120]); time.sleep(4)
    shot("settings")
    record("settings", 5, during=lambda: (time.sleep(1.2), sh("input swipe 540 1700 540 700 1400")))
    shape("bar")


def wait_drawn(n: int = 25) -> bool:
    for _ in range(n):
        time.sleep(2)
        if drawn():
            return True
    return False


LOOKS5 = {  # the colour / font beat: the operator's digital clock in other colours, then other fonts (bar shape, 2340x1080)
    "lk5_apricot": {"font": "TITAN", "color": 0xFFFDC179}, "lk5_sky": {"font": "TITAN", "color": 0xFF7DB8F5}, "lk5_sage": {"font": "TITAN", "color": 0xFFA9C77A},
    "lk5_coral": {"font": "TITAN", "color": 0xFFFF7F6A}, "lk5_cream": {"font": "TITAN", "color": 0xFFF4EEE3},
    "lk5_bagel": {"font": "BAGEL", "color": 0xFFFDC179}, "lk5_shoulders": {"font": "BIG_SHOULDERS", "color": 0xFFFDC179, "weight": 900},
    "lk5_fredoka": {"font": "FREDOKA", "color": 0xFFFDC179, "weight": 700}, "lk5_playfair": {"font": "PLAYFAIR", "color": 0xFFFDC179, "weight": 800},
    "lk5_oswald": {"font": "OSWALD", "color": 0xFFFDC179, "weight": 600},
}


def safe_shot(name: str, over: dict, size: tuple[int, int], extra: str = "--ez kr.dot.sb.TILE true") -> bool:
    """Config -> start -> wait until the app (not a system dialog) is on screen in the right shape -> screenshot -> check it."""
    from PIL import Image
    for attempt in range(4):
        put_config(over)
        print(sh(f"am start -n {ACT} {extra}")[:80], flush=True)
        ok = False
        for _ in range(25):
            time.sleep(2)
            f = sh("dumpsys window | grep mCurrentFocus")
            if "Not Responding" in f:          # some system app's ANR dialog: wait it out
                d = ui()
                if "Wait" in d:
                    sh("input tap %d %d" % d["Wait"])
                continue
            if drawn():
                ok = True; break
        if not ok:
            continue
        if not oriented():
            sh("wm user-rotation lock " + ("1" if LAND else "0")); time.sleep(4); continue
        time.sleep(2.5)
        p = shot(name)
        try:
            im = Image.open(p)
        except Exception:
            continue
        if im.size == size and "StandbyActivity" in sh("dumpsys window | grep mCurrentFocus"):
            print("OK", name, im.size, flush=True); return True
        print("retry", name, im.size, flush=True)
    print("BAD", name, flush=True); return False


def looks5(only: list[str] | None = None) -> None:
    global LAND
    LAND = True
    sh("wm size 1080x2340"); sh("wm density 480"); sh("wm user-rotation lock 1"); time.sleep(4)
    for name, st in LOOKS5.items():
        if only and name not in only:
            continue
        safe_shot(name, {"myClocks": ["DIGITAL"], "styles": {"DIGITAL": {**DIGITAL, **st}}}, (2340, 1080))
    sh("wm size reset")


def night5() -> None:
    """Night through the automatic (charge) start, where the app decides day / night itself."""
    shape("fold_cover")
    safe_shot("n5_day", {"nightMode": "OFF", "startOnCharge": True}, (1502, 950), "--ez kr.dot.sb.CHARGE_START true")
    safe_shot("n5_night", {"nightMode": "SCHEDULE", "nightStartHour": 0, "nightEndHour": 23, "startOnCharge": True}, (1502, 950), "--ez kr.dot.sb.CHARGE_START true")
    shape("bar")


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "clip":
        clip(sys.argv[2], float(sys.argv[3]), json.loads(sys.argv[4]) if len(sys.argv) > 4 else {})
    elif cmd == "faces":
        faces(sys.argv[2:] or None)
    else:
        {"setup": setup, "demo": demo, "pages": pages, "themes": themes, "shapes": shapes, "night": night, "extras": extras, "settings": settings, "photos": pick_photos, "late": late, "looks5": looks5, "night5": night5}[cmd]()
