"""Reel v12 (2026-12-11): v11 with the weather acts drawn by the app's own WxActView (0.8.x 3D felt props on a photo pet,
ReelWxFramesTest -> out-wx12/, home.html ?wx3d) and new weather lines: 추우면 털모자 / 비 오면 우산 / 해 뜨면 선글라스.

Reel v11 (operator 2026-12-11): the 0.7.9 app, a new angle — "우리 아이를 내 폰에 데리고 다닌다". The catch is the short way
in; the payoff is the pet living on the home screen (greets on unlock, tap, the app cloud) and acting out the weather.

python reel/render/edit12.py -> out/reel-v12.mp4   (then reel/frame11.py v12 -> out/framed-v5.mp4)

Shots (all app scenes are ports of the 0.7.9 Kotlin drawing code, see each page's header):
open    out-open11   home.html walk take (pet on the real phone wallpaper, app default size, no bubble yet)
cat     a10          the real cat (raw footage)
catch   out-catch11  catch-felt.html: felt claw, capsule closes round the cut-out, drops, rolls; toast + 도감 7 -> 8
home    out-home8    home.html v7 take (unchanged since 11-27, PetService/PetApps drawing still the same in 0.7.9):
                     unlock line, tap -> smile, double tap -> the app cloud
weather out-wx11-*   home.html ?wx=: photo-pet weather act (WxAct.Props + FaceFit), camera moved in 2.2x: snow / rain / sun
end     out-end11    endcard.html v7 with the new promise line
Voice: one Aoede take (reel/voice11/take-Aoede.wav, voice_samples.py), each line laid at its caption's time; app sfx under
it (ducked), the 8-bit music track under both. Captions/sfx mixing reuse edit6.py.
"""
import json
import subprocess
import wave
from pathlib import Path

import numpy as np

import edit6 as e

R, TOP, MID = e.R, e.TOP, e.MID
WORK = R.parent.parent
VOICE = R.parent / "voice12"
MUSIC = Path("C:/DC/DD/content-system/private-assets/music/retro-8bit-happy-videogame-music-246631.mp3")

# the take's lines (s), from its pauses and checked with whisper (verify11.py)
SPANS = json.loads((VOICE / "spans.json").read_text(encoding="utf-8"))

C0 = .25
LOW = 1190   # catch captions: on the ledge, clear of the claw, the found label (top) and the toast (1435)   # catch: where the cut starts on out-catch11's clock (the claw already on its way to the cat)


CUTS = [   # (name, s, frame fn, events (folder, source offset s), captions [(text, centre y, in s, out s)])
    ("open", 2.6, lambda t: e.frames("out-open11", t), None, [("제 폰에 *고양이*가 살아요", TOP, .1, 2.6)]),
    ("cat", 2.2, lambda t: e.img(R / "a10" / f"{70 + int(round(t * e.FPS)):04d}.jpg"), None, [("우리 집 *고양이*예요", MID, .05, 2.2)]),
    # out-catch11: AIM -> DOWN 1.33 -> GRIP 2.03 -> capsule closes, UP 3.7 -> CARRY 4.07 -> let go + toast 4.33 -> gone 6.03
    ("catch", 5.75, lambda t: e.frames("out-catch11", C0 + t), ("out-catch11", C0),
     [("폰으로 비추고|*집게*로 쏙 뽑으면", LOW, .1, 3.6), ("내 폰으로|*데려올* 수 있어요", LOW, 4.0, 5.75)]),
    # out-home8 from 0.3 s: the unlock line 0.4, tap 1.9, double tap 3.4, the cloud closes 6.0 (cut clock)
    ("home", 6.6, lambda t: e.frames("out-home8", .3 + t), ("out-home8", .3),
     [("폰 켜면 *반겨* 주고요", TOP, .4, 1.9), ("톡 치면 *좋아해요*", TOP, 1.95, 3.3), ("*두 번* 치면|자주 쓰는 앱을 꺼내 줘요", TOP, 3.4, 6.6)]),
    # the act starts at 0.3 s (prop pops on over 250 ms); rain and sun join with their prop already on
    # out-wx12-*: the act starts at 0.3 s; the hat is on by 1.5 s, the umbrella open by 1.5 s, the sunglasses on by 2.0 s
    ("cold", 3.9, lambda t: e.frames("out-wx12-cold", t), None, [("날씨도 *몸으로*|알려 줘요", TOP, .1, 2.05), ("추우면 *털모자*", TOP, 2.1, 3.9)]),
    ("rain", 1.5, lambda t: e.frames("out-wx12-rain", 1.5 + t), None, [("비 오면 *우산*", TOP, 0, 1.5)]),
    ("sun", 1.7, lambda t: e.frames("out-wx12-sun", 2.0 + t), None, [("해 뜨면 *선글라스*", TOP, 0, 1.7)]),
    ("end", 4.4, lambda t: e.frames("out-end11", t), ("out-end11", 0), []),
]
# where each voice line starts (cut name, s into that cut), in SPANS order
LINES = [("open", .15), ("cat", .15), ("catch", .2), ("catch", 4.05), ("home", .45), ("home", 1.98), ("home", 3.42),
         ("cold", .15), ("cold", 2.15), ("rain", .05), ("sun", .05), ("end", .3)]


def voice_track(total: float) -> Path:
    with wave.open(str(VOICE / "take-Aoede.wav")) as w:
        sr = w.getframerate()
        x = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(np.float32) / 32768
    starts, t0 = {}, 0.0
    for c in CUTS:
        starts[c[0]] = t0; t0 += c[1]
    track = np.zeros(int((total + 1) * sr), np.float32)
    for (a, b), (cut, off) in zip(SPANS, LINES):
        seg = x[int(a * sr):int(b * sr)]
        i = int((starts[cut] + off) * sr)
        track[i:i + len(seg)] += seg[:len(track) - i]
        print(f"line {a:5.2f}-{b:5.2f} at {starts[cut] + off:5.2f}s ({cut})")
    out = R / "out-reel12" / "vo.wav"
    out.parent.mkdir(exist_ok=True)
    with wave.open(str(out), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(sr)
        w.writeframes((np.clip(track, -1, 1) * 32767).astype(np.int16).tobytes())
    return out


def main(only: set[str] | None = None) -> None:
    e.ONLY = only   # a one-shot fix: other cuts' frames stay as they are on disk
    total = sum(c[1] for c in CUTS)
    e.CUTS[:] = CUTS
    e.OUT = R / "out-reel12"
    e.VOICE = voice_track(total)
    e.DST = e.OUT / "voice-sfx.mp4"
    e.main()
    dst = WORK / "out" / "reel-v12.mp4"
    # the music under it all, ducked further while the voice talks; fades out over the last 1.2 s
    subprocess.run(["ffmpeg", "-v", "error", "-threads", "2", "-y", "-i", str(e.DST), "-i", str(MUSIC), "-i", str(e.VOICE), "-filter_complex",
                    f"[1:a]atrim=0:{total:.3f},volume=0.16,afade=t=in:d=0.3,afade=t=out:st={total - 1.2:.3f}:d=1.2[m];"
                    "[2:a]volume=1.6[k];[m][k]sidechaincompress=threshold=0.04:ratio=3:release=300[md];"
                    "[0:a][md]amix=inputs=2:normalize=0,alimiter=limit=0.95[a]",
                    "-map", "0:v", "-map", "[a]", "-c:v", "copy", "-c:a", "aac", "-b:a", "160k", "-t", f"{total:.3f}",
                    "-movflags", "+faststart", str(dst)], check=True)
    print("wrote", dst, f"{total:.1f}s")


if __name__ == "__main__":
    import sys
    main(set(sys.argv[1:]) or None)
