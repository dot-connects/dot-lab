"""Sound for the preview: one TTS take + placeholder sfx made here (numpy), muxed onto out/preview-silent.mp4 (video copied).

python mix.py        -> out/preview-voiceA.mp4 (Charon), -voiceB (Puck), -voiceC (Orus)   (v1)
python mix.py --v2   -> out/preview-v2.mp4 (voice A, the one the operator kept), on out/preview-v2-silent.mp4
The voice starts at 4.45 s (the listening sheet opens at 4.3 s); a take longer than 2.75 s is sped up, at most 1.25x.
All sfx are placeholders: sine tones and filtered noise, no outside source. No music.
"""
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
OUT = HERE.parent / "out"
SR = 48000
VOICES = {"A": "Charon", "B": "Puck", "C": "Orus"}
VOICE_AT, VOICE_MAX = 4.45, 2.75
V2 = "--v2" in sys.argv
LOOK_START, LOOK_STEP = (16.2, .3) if V2 else (13.5, .6)   # as in reel-v2.html / reel.html


def tone(freq: float, dur: float, decay: float, vol: float = .3) -> np.ndarray:
    t = np.arange(int(SR * dur)) / SR
    return vol * np.sin(2 * np.pi * freq * t) * np.exp(-t * decay)


def noise(dur: float, decay: float, vol: float, smooth: int, seed: int = 1) -> np.ndarray:
    x = np.random.default_rng(seed).standard_normal(int(SR * dur))
    x = np.convolve(x, np.ones(smooth) / smooth, "same") * np.sqrt(smooth)
    return vol * x * np.exp(-np.arange(len(x)) / SR * decay)


def sfx() -> np.ndarray:
    track = np.zeros(SR * 20, np.float32)

    def put(at: float, x: np.ndarray) -> None:
        i = int(at * SR)
        track[i:i + len(x)] += x[:len(track) - i]

    room = noise(2.7, 0, .012, 200, 7)                      # garage room tone
    room[-int(.4 * SR):] *= np.linspace(1, 0, int(.4 * SR))
    put(0, room)
    put(2.5, tone(62, .35, 14, .7) + noise(.35, 40, .25, 60))   # car door
    put(3.1, tone(880, .5, 9, .16) + tone(1320, .5, 11, .1))    # notification
    put(4.05, noise(.03, 120, .2, 4))                           # tap
    put(4.3, tone(660, .12, 30, .14))                           # listening starts
    put(7.22, tone(784, .25, 12, .16)); put(7.36, tone(1047, .6, 7, .18))   # saved
    if V2:
        for at in (10.1, 11.0, 11.6, 12.2):                     # widget size / colour changes
            put(at, tone(520, .1, 30, .12))
    put(14.3 if V2 else 10.6, tone(1175, .5, 8, .16))           # arrives on the family phone
    for i in range(1, 6 if V2 else 5):                          # car look changes
        put(LOOK_START + LOOK_STEP * i, tone(330 + 40 * (i % 4), .09, 35, .2))
    put(18.0 if V2 else 17.0, tone(523, 1.4, 3, .1) + tone(659, 1.4, 3, .08) + tone(784, 1.4, 3, .07))   # end card
    return track


def voice(name: str) -> np.ndarray:
    with wave.open(str(HERE / "voice" / f"take-{name}.wav")) as w:
        sr = w.getframerate()
        x = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(np.float32) / 32768
    loud = np.flatnonzero(np.abs(x) > .02)
    x = x[max(0, loud[0] - sr // 50):loud[-1] + sr // 20]      # cut the silence at both ends
    tempo = min(1.25, max(1.0, len(x) / sr / VOICE_MAX))
    raw = subprocess.run(["ffmpeg", "-v", "error", "-f", "f32le", "-ar", str(sr), "-ac", "1", "-i", "-", "-af", f"atempo={tempo:.3f}",
                          "-f", "f32le", "-ar", str(SR), "-ac", "1", "-"], input=x.tobytes(), capture_output=True, check=True).stdout
    y = np.frombuffer(raw, np.float32)
    print(name, f"speech {len(x) / sr:.2f}s tempo {tempo:.2f} -> {len(y) / SR:.2f}s, ends at {VOICE_AT + len(y) / SR:.2f}s")
    return y * (.7 / np.abs(y).max())


def main() -> None:
    base = sfx()
    for tag, name in ({"A": VOICES["A"]} if V2 else VOICES).items():
        mix = base.copy()
        v = voice(name)
        i = int(VOICE_AT * SR)
        mix[i:i + len(v)] += v
        wav = HERE / "voice" / (f"mix-v2-{tag}.wav" if V2 else f"mix-{tag}.wav")
        with wave.open(str(wav), "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((np.clip(mix, -1, 1) * 32767).astype(np.int16).tobytes())
        dest = OUT / ("preview-v2.mp4" if V2 else f"preview-voice{tag}.mp4")
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(OUT / ("preview-v2-silent.mp4" if V2 else "preview-silent.mp4")), "-i", str(wav), "-c:v", "copy",
                        "-c:a", "aac", "-b:a", "128k", "-shortest", "-movflags", "+faststart", str(dest)], check=True)
        print(dest.name, f"{dest.stat().st_size / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
