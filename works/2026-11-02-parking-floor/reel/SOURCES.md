# Sources — lab #8 「어디댔어」 reel (preview, 2026-12-14)

## Stock footage (opening, 0–2.5 s)

| File | Page | Author | Licence | Rendition | Used |
|---|---|---|---|---|---|
| `stock/pexels-5972195.mp4` | https://www.pexels.com/video/empty-mall-parking-5972195/ | gusat silviu | Pexels License (free commercial use, no attribution needed) | 1280x720 25 fps, from `https://www.pexels.com/download/video/5972195/?w=1280&h=720` (source is 2560x1440, 18 s) | **used**: first 75 frames (3.0 s of the clip, played over 2.5 s), crop 405x720 at x=420 -> `garage/g-000..074.jpg` 540x960, contrast/saturation +10 % |
| `stock/pexels-4059360.mp4` | https://www.pexels.com/video/a-push-in-shot-in-a-multi-level-carpark-4059360/ | Steve B | Pexels License | 1280x720 25 fps | not used (daylight from the side, reads as above ground) |
| `stock/pexels-6028882.mp4` | https://www.pexels.com/video/video-of-a-parking-deck-6028882/ | Артем Ковальчук | Pexels License | 1280x720 25 fps | not used (dark, a letter D on the pillars) |

Downloaded 2026-12-14. Checked in the crop: no people, no faces, no text or signs; one red car far down the lane, seen
from the side, no licence plate in view -> nothing blurred. For the final 1080x1920 render download the 2560x1440
rendition (`?w=2560&h=1440`) and look again at full size.

## App screens

All from the app's own code (Robolectric + Roborazzi, `app-v2/app/src/test/java/kr/dot/wherepark/ui/ReelShots.kt`,
`-Pshot.group=reel`) -> `app/`: listening + saved frames (30 fps), home, 차 꾸미기 looks, widgets.
Hand-drawn, not from the app: the lock screen, the exit notification card and 엄마's launcher (`screens.html`) —
Android draws those; text and buttons copied from `car/ExitNotifier.kt`.

## Voice

Gemini TTS (`content.reel_tts`, gemini-3.8-flash-tts) through content-system's `llm.speak`, `voice_samples.py`.
One line, "지하 이층, 씨 삼십칠." Takes: `voice/take-Charon.wav` (A), `take-Puck.wav` (B), `take-Orus.wav` (C). 3 calls on 2026-12-14.

## Sound effects, music

Sfx are placeholders made in `mix.py` (sine tones, filtered noise), no outside source. No music in the preview.
Tracks already licensed for another lab reel, if music is wanted: `works/2026-11-24-travel-book/promo/music/`
(Mixkit Stock Music Free License) — reel #9 uses them, so a different track is better here.

## Other

3D phone: our own three.js model (from `mockups/lab8/_work/frames.html`), three.js r160 (MIT) from jsDelivr.
Fonts: Inter Tight (app asset, OFL), Noto Sans KR (OFL, installed on the render PC).

## Preview v2 (2026-12-14, after the operator's review)

`reel-v2.html` (three equal points: say it / widget / family), `render.py --v2`, `mix.py --v2` (voice A = Charon), `endcards.py`.
Widgets: `app/v2-*.png` from `ReelShots.widgetsV2` — 배경 투명도 100 %, white system accent (the look on the operator's own
home screen; the screenshot itself was only looked at, nothing of it is in any output) and three 색 바꿔 보기 accents.
Home-screen wallpaper and blank app icons are drawn in `screens.html?s=home`, not anyone's real screen.

## Final reel (2026-12-14)

`reel-final.html` (21 s; made from `reel-v2.html`) -> `render.py --final` (1080x1920, `_frames3/`, `out/reel-silent.mp4`) ->
`mix_final.py` -> `out/reel.mp4` -> `dot-lab/scripts/series_frame.py` -> `out/framed-v1.mp4`. Covers: `covers.html` + `covers.py`.

Opening clip: the same Pexels 5972195 (gusat silviu, Pexels License), now the 2560x1440 rendition
(`stock/pexels-5972195-1440.mp4`, `https://www.pexels.com/download/video/5972195/?w=2560&h=1440`), first 75 frames,
`crop=810:1440:840:0,scale=1080:1920,eq=contrast=1.1:saturation=1.1` -> `garage-hd/`. Looked at again at 1080x1920 (and the car
area at 3x): no people, no faces, no signs; the one red car is side-on with no plate in view -> nothing blurred.

Voice: `voice/take-Charon-final.wav`, Gemini TTS (same call as above, voice Charon), line "지하 이층, 씨 삼십칠, 엘리베이터 옆."
1 call on 2026-12-14 (4 that day in all). `mix_final.py` cuts its 0.8 s pause to 0.3 s and plays it 1.08x.

Sound effects — all Mixkit, **Mixkit Sound Effects Free License** (https://mixkit.co/license/: free for commercial and
personal video use, no attribution), downloaded 2026-12-14 from `https://assets.mixkit.co/active_storage/sfx/<id>/<id>-preview.mp3`
into `sfx/`:

| File | Mixkit title | Listed on | Used for |
|---|---|---|---|
| `sfx/mixkit-1564.mp3` | Car door slam | https://mixkit.co/free-sound-effects/car-door/ | car door, 2.4 s |
| `sfx/mixkit-2354.mp3` | Message pop alert | https://mixkit.co/free-sound-effects/notification/ | exit notification 3.1 s; arrival on the family phone 15.4 s |
| `sfx/mixkit-2580.mp3` | Light button | same page | tap on 말하기 4.02 s; car look changes 17.6-18.8 s |
| `sfx/mixkit-2867.mp3` | Confirmation tone | same page | saved, 8.28 s |
| `sfx/mixkit-2358.mp3` | Long pop | same page | widget size changes 11.2 / 13.3 s |
| `sfx/mixkit-2356.mp3` | Dry pop up notification alert | same page | widget colour changes 12.1 / 12.7 s |

Downloaded but not used: `sfx/mixkit-3129`, `2357`, `2573`, `2574`, `2870` (same licence).
Made here, no outside source: the quiet garage room tone under the first 2.9 s (filtered noise in `mix_final.py`).

Music — Mixkit, **Mixkit Stock Music Free License** (https://mixkit.co/license/: free for commercial and personal
video use incl. social media, no attribution), from `https://assets.mixkit.co/music/<id>/<id>.mp3` into `music/`:

| File | Title | Artist | Used |
|---|---|---|---|
| `music/mixkit-764.mp3` | Lo-Fi 02 | Lily J | **`out/reel.mp4`** (from 0:00 of the track; about 81 bpm, warm and low: spectral centroid 0.9 kHz) |
| `music/mixkit-497.mp3` | Just Walk | Diego Nava | variant `out/reel-musicB.mp4` (from 0:01; lounge, about 117 bpm) |
| `music/mixkit-282.mp3` | Sweet September | Arulo | not used (the first 12 s are almost empty) |
| `music/mixkit-135.mp3` | Sleepy Cat | Alejandro Magaña (A. M.) | not used |

Picked by Mixkit's tags (chillout / relaxed / lounge, not corporate-upbeat) and by measured tempo and loudness shape —
**nobody has listened to them in this session**; the operator's ear decides.

Saved-sheet frames: after the Gradle run `fix_sent_line.py` copied the "그룹에 보냈어요" line strip from frame 120 onto 14 of the
45 saved frames where the app had put "신호가 잡히면 그룹에 보내요" back (the test's fake network never answers). Same app
pixels, same run; no other frame was touched.

## Music (2026-12-18)

`music/lyria-20261218-29b1d309.mp3` is now the default bed (`mix_final.py c`): made by Google Lyria 3.5 via Replicate for the
content-system music bank (T-0227), prompt and description in `content-system/private-assets/music/lyria/bank.json`.
AI-generated, SynthID watermark, Google claims no ownership. The Mixkit Lo-Fi 02 mix stays as `out/reel-musicA.mp4`.
