"""One Gemini TTS take of the reel's only spoken line per voice (free tier: ~10 calls a day shared by all channels).
Run from content-system with its venv:  python <this file> Charon Puck Orus   -> reel/voice/take-<Voice>.wav
Same call as works/2026-11-09-catch/reel/voice_samples.py (content.reel_tts in ai-hub/llm-registry.toml)."""
import os
import sys
from pathlib import Path
from uuid import uuid4

from content_system import config, db, llm
from content_system.ledger import Ledger

OUT = Path(__file__).resolve().parent / "voice"
# "C 37" spelled in Hangul so the voice does not read the letter in English
LINE = os.environ.get("LINE", "지하 이층, 씨 삼십칠.")   # final: LINE="지하 이층, 씨 삼십칠, 엘리베이터 옆." TAG=-final
STYLE = ("A Korean man in his forties saying where he just parked into his phone while walking away from the car in an "
         "underground garage: relaxed, natural everyday speech, clear but casual, not an announcer, no drama.")
cfg = config.for_bot(config.load(), "ai")
ledger = Ledger(db.connect(cfg.db_path), uuid4().hex[:12], cfg.per_run_call_cap, pricing=cfg.llm_pricing)
for voice in sys.argv[1:]:
    dest = OUT / f"take-{voice}{os.environ.get('TAG', '')}.wav"
    if dest.is_file():
        continue
    dest.write_bytes(llm.speak("reel_tts", LINE, voice, STYLE, key=cfg.gemini_key, ledger=ledger))
    print("ok", voice, dest.stat().st_size)
