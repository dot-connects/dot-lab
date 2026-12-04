# Sources (promo, 2026-12-05)

## Music

| File | Track | Artist | Licence | Where | Used in |
|---|---|---|---|---|---|
| `music/owies-ukulele-1072.mp3` | Owies Ukulele | Michael Ramir C. | Mixkit Stock Music Free License (https://mixkit.co/license/#musicFree) | https://assets.mixkit.co/music/1072/1072.mp3, listed on https://mixkit.co/free-stock-music/tag/acoustic/ | reel A, whole reel |
| `music/happy-home-801.mp3` | Happy Home | Michael Ramir C. | Mixkit Stock Music Free License | https://assets.mixkit.co/music/801/801.mp3, same listing | reel C, from 8.5 s |

Pixabay Music was the first choice (as asked) but its pages answer automated requests with a Cloudflare check (HTTP 403,
headless Chrome stops at "잠시만 기다리십시오"), so nothing could be downloaded from it. Mixkit's free music licence is the
same kind (free, commercial use, no attribution; no reselling the file on its own). Downloaded 2026-12-05.

## Sound effects

`music/paper.wav` (page turn), `music/tok.wav` (message), `music/tap.wav` (tap): made here with ffmpeg (filtered noise
and two sine tones), no outside source.

## Pictures

- Book pages: the app's theme-preview sample pages (`app/lib/book/theme_preview.dart` samplePages), rendered by the
  app's book runtime with the title 「여행 한 권」 (`mockups/r55-final/pages.py`, `img/pv-*`).
- Photos in pages, photo walls: `app/assets/samples/*.jpg` (Pexels, see `app/assets/samples/SOURCES.md`) and
  `app/assets/sample/*.jpg` (Unsplash License, see `app/assets/sample/credits.json`).
- App screens in store images 2, 5, 6: the real Flutter screens from `app/test/promo_shots_test.dart` (widget test
  harness, sample data), see README.
- App icon: `app/android/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png`.
