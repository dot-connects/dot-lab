"""Sound for the final reel: voice take + licensed sfx + one music bed, muxed onto out/reel-silent.mp4 (video copied).

python mix_final.py [c|a|b] -> out/reel.mp4 (c = Lyria bank track, the default since 2026-12-18) /
                             out/reel-musicA.mp4 (a = Lo-Fi 02) / out/reel-musicB.mp4 (b = Just Walk)
Times follow reel-final.html. Voice: voice/take-Charon-final.wav ("지하 이층, 씨 삼십칠, 엘리베이터 옆."), its 0.8 s pause before
"엘리베이터 옆" cut to 0.3 s, played 1.08x from 4.45 s. The music sits under everything and is ducked further under the voice.
Sources and licences: SOURCES.md. Only the garage room tone is made here (filtered noise).
"""
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
OUT = HERE.parent / "out"
SR, SECONDS = 48000, 21
VOICE_AT, TEMPO, PAUSE = 4.45, 1.08, .3
MUSIC = {"c": ("lyria-20261218-29b1d309.mp3", 0.0, "reel.mp4"), "a": ("mixkit-764.mp3", 0.0, "reel-musicA.mp4"), "b": ("mixkit-497.mp3", 1.0, "reel-musicB.mp4")}   # file, start in the track, output
BED, DUCK = .055, .02          # music RMS: normally / under the voice (the voice is about .12)
# [time, file, gain]: the hit of each file is within its first 0.1 s (the door: 0.12 s)
SFX = [(2.4, "mixkit-1564.mp3", .5),                                   # car door
       (3.1, "mixkit-2354.mp3", .8),                                   # exit notification
       (4.02, "mixkit-2580.mp3", .7),                                  # tap 말하기
       (8.28, "mixkit-2867.mp3", .32),                                 # saved
       (11.2, "mixkit-2358.mp3", .4), (12.1, "mixkit-2356.mp3", .35), (12.7, "mixkit-2356.mp3", .35), (13.3, "mixkit-2358.mp3", .4),   # widget size / colour
       (15.4, "mixkit-2354.mp3", .8),                                  # arrives on the family phone
       *[(17.3 + .3 * i, "mixkit-2580.mp3", .5) for i in range(1, 6)]]   # car look changes


def load(path: Path, start: float = 0, tempo: float = 1) -> np.ndarray:
    cmd = ["ffmpeg", "-v", "error", "-ss", str(start), "-i", str(path), "-t", str(SECONDS + 1), "-af", f"atempo={tempo}",
           "-f", "f32le", "-ar", str(SR), "-ac", "1", "-"]
    return np.frombuffer(subprocess.run(cmd, capture_output=True, check=True).stdout, np.float32).copy()


def voice() -> np.ndarray:
    with wave.open(str(HERE / "voice" / "take-Charon-final.wav")) as w:
        sr = w.getframerate()
        x = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(np.float32) / 32768
    loud = np.flatnonzero(np.abs(x) > .02)
    x = x[max(0, loud[0] - sr // 50):loud[-1] + sr // 20]
    quiet = np.abs(x) < .02                                   # the longest silence inside the line -> PAUSE seconds
    edges = np.flatnonzero(np.diff(np.concatenate(([0], quiet.view(np.int8), [0]))))
    a, b = max(zip(edges[::2], edges[1::2]), key=lambda r: r[1] - r[0])
    if (b - a) / sr > PAUSE:
        cut = int(b - a - PAUSE * sr)
        x = np.concatenate((x[:a + int(PAUSE * sr / 2)], x[a + int(PAUSE * sr / 2) + cut:]))
        print(f"pause {(b - a) / sr:.2f}s at {a / sr:.2f}s cut to {PAUSE}s")
    tmp = HERE / "voice" / "_final-cut.wav"
    with wave.open(str(tmp), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(sr)
        w.writeframes((x * 32767).astype(np.int16).tobytes())
    y = load(tmp, tempo=TEMPO)
    print(f"voice {len(y) / SR:.2f}s: {VOICE_AT:.2f} -> {VOICE_AT + len(y) / SR:.2f}s; "
          f"'엘리베이터 옆' from about {VOICE_AT + (a / sr + PAUSE) / TEMPO:.2f}s")
    return y * (.75 / np.abs(y).max())


def main() -> None:
    which = sys.argv[1] if len(sys.argv) > 1 else "c"
    name, start, out = MUSIC[which]
    n = SR * SECONDS
    t = np.arange(n) / SR
    v = voice()
    v_end = VOICE_AT + len(v) / SR
    m = load(HERE / "music" / name, start)[:n]
    m *= BED / np.sqrt((m ** 2).mean())
    ramp = lambda a, b: np.clip((t - a) / (b - a), 0, 1)
    gain = .45 + .55 * ramp(2.3, 2.9)                                         # quiet in the garage, up as the app comes in
    gain *= 1 - (1 - DUCK / BED) * (ramp(VOICE_AT - .35, VOICE_AT) - ramp(v_end + .1, v_end + .6))   # under the voice
    gain *= ramp(0, .15) * (1 - ramp(SECONDS - 1.6, SECONDS - .05))           # in, and out with the end card
    mix = m * gain
    room = np.convolve(np.random.default_rng(7).standard_normal(int(2.9 * SR)), np.ones(200) / 200, "same") * np.sqrt(200) * .01
    room[-int(.5 * SR):] *= np.linspace(1, 0, int(.5 * SR))
    mix[:len(room)] += room
    for at, f, g in SFX:
        x = load(HERE / "sfx" / f)
        i = int(at * SR)
        mix[i:i + len(x)] += g * x[:n - i]
    i = int(VOICE_AT * SR)
    mix[i:i + len(v)] += v
    print(f"peak before limit {np.abs(mix).max():.2f}")
    mix = np.tanh(mix * 1.1) / 1.1 if np.abs(mix).max() > .95 else mix
    wav = HERE / "voice" / f"mix-final-{which}.wav"
    with wave.open(str(wav), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.clip(mix, -1, 1) * 32767).astype(np.int16).tobytes())
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-threads", "2", "-i", str(OUT / "reel-silent.mp4"), "-i", str(wav), "-c:v", "copy",
                    "-af", "loudnorm=I=-15:TP=-1.5:LRA=11", "-ar", "48000", "-ac", "2", "-c:a", "aac", "-b:a", "160k", "-shortest",
                    "-movflags", "+faststart", str(OUT / out)], check=True)
    print(out, f"{(OUT / out).stat().st_size / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
