# 여행 한 권 · 출시 홍보 파일 (2026-12-05)

Design approved in `mockups/r54-reel/` (+ last changes); build scripts in `mockups/r55-final/`. Copy: `copy.md`. Sources and licences: `SOURCES.md`.

## Files and where they go

| File | What | Where it goes |
|---|---|---|
| `store/1-promise-1080x1920.png` … `store/7-gift-1080x1920.png` | Play phone screenshots, 7 images, 9:16, 24-bit PNG (no alpha) | Play Console → 스토어 등록정보 → 휴대전화 스크린샷, in this order 1 → 7 |
| `store/feature-1024x500.png` (or `.jpg`) | 그래픽 이미지 (feature graphic), no alpha | Play Console → 그래픽 이미지 |
| `reel-a.mp4` | Reel A, lab series 「7번째 그냥 시켜본 것」, 18 s, 1080×1920, 30 fps, H.264 + AAC, music + sound, no voice | Instagram Reels, YouTube Shorts, Threads (lab account). Caption, Shorts title: `copy.md` A |
| `reel-c.mp4` | Reel C, 엄마 대화방, 18 s, same format, outside the series frame | Same channels, later in the same week. Caption, title: `copy.md` C |
| `copy.md` | Captions (Instagram/YouTube, Threads), Shorts titles, store image text | Paste when posting |
| `../manifest.json` | New: work manifest with the `series` block (n 7, colours from the app), captions, media → `promo/reel-a.mp4`; status `draft` | dot-lab posting pipeline |
| `reel/reel-a.mp4`, `reel/reel-c.mp4` | Inner reels (A before the series frame) | Source only |
| `reel/check-a.jpg`, `reel/check-c.jpg` | Frame sheets, one frame per 0.5 s | Review |

Play rules checked (Play Console help 9866151): screenshots JPEG or 24-bit PNG without alpha, each side 320–3,840 px,
long side ≤ 2.3× short side, 2–8 per phone → 7 × 1080×1920 is fine. Feature graphic 1024×500, JPEG or 24-bit PNG, no alpha.

## How it was made (to redo)

- Store images and feature graphic: `mockups/r55-final/build.py` → `shot.py` (CDP screenshots, render slot) → converted to RGB.
  Store image 2 uses the real 「후보를 골랐어요」 screen from `app/test/promo_shots_test.dart`
  (`SHOTS=<dir> flutter test test/promo_shots_test.dart`, cropped to the photo grid so the in-app line with 「AI」 is not shown).
- Book pages: the theme-preview sample pages rendered by the app's book runtime with the title 「여행 한 권」 (`mockups/r55-final/pages.py`).
- Reels: `mockups/r55-final/reel.py a c` (HTML animation, 540 frames each at 30 fps; page turns = a 14-strip page curl
  on the sample pages) → `promo/reel/finish.py` (music + sound mix, `scripts/series_frame.py 2026-11-24-travel-book` for A, check sheets).

## Still needs the operator

1. **Look at and listen to both reels** (music: Mixkit tracks, not Pixabay — Pixabay blocks automated downloads; see SOURCES.md). If a track doesn't fit, say which, and the mix is one command (`finish.py`).
2. **Store images 5 (다듬기) and 6 (책장) are drawn, not real captures.** The widget-test harness hung on those two screens
   (pumping never finished; Codex is editing `app/lib` for billing tonight, so I did not dig into app code). Image 2 is a real screen.
   Image 6 shows an older shelf capture (발리 · 제주) with the new book placed on it. Replace 5 and 6 with real captures when you can.
3. **Upload** screenshots + feature graphic in Play Console (order 1 → 7); no promo video for now.
4. **Post** reel A first (caption `copy.md`), C later the same week. Set `manifest.json` status when posted.
5. Commit (nothing committed by me). `promo/.gitignore` keeps the 1,080 capture frames and scratch files out.
6. App text to fix later (not touched): the gift message (`gift_code.dart` giftMessage) always writes 「…」를 → 「여행 한 권」를;
   the picks screen says 「AI가 이 중에서 고른 만큼」 while promo copy says 「자동」.
