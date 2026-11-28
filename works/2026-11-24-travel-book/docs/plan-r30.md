# r30 plan — operator phone feedback (2026-11-29)

Source: operator r29 phone use + 4 Fable reviews (picking, 3D book, insets/keyboard/grid, whole app).
Paths relative to `app/lib/` unless noted.

## Decisions (operator 2026-11-29)
- "둘 중 하나" pair screen (`ui/making/pairs.dart`): both photos at original aspect ratio (no crop). Grids (must-pick, picks review) stay square crops — operator: cleaner. No full-screen viewer.
- Videos: show in picks review (poster + ▶ + length), remove/swap, play the AI-chosen segment, pick start among the 4 scout frames.
- Home: real theme cover (snapshot). Under the book only date · pages.
- '두 쪽' button rotates the phone to landscape (and back to portrait when turned off / leaving the book).
- 3D book: pick from mockups `mockups/r30-book3d/` (pending).

## Work units (in order; each = test/run + commit)

1. **Quick fixes (one-liners)**
   - Ghost foot button overlaps strip: `ui/widgets.dart:236` fade when `foot.isNotEmpty`.
   - Edit keyboard: `ui/edit_screen.dart:257` `Expanded(key: ValueKey('page'))`; if zoom sticks after back-gesture, blur on height-growing resize (`assets/book/book.js:552`).
   - Book top bar under status bar: `ui/book_view.dart:69` wrap Stack in `ClipRect`.
   - Status-bar icon style: dark icons in `appTheme()` (`ui/tokens.dart:62`) if device shows white.
   - Theme c grid: `assets/book/themes/c/theme.css:8` proportional lines (2.2%, alpha .30, min .35px). Check exported JPG.
2. **Back-button safety (money)**
   - `flow/making_flow.dart:364-428` picking/writing in `PopScope(canPop:false)` → onLeave.
   - `flow/app.dart:25-52` busy overlay `PopScope(canPop:false)`.
   - `flow/book_screen.dart:41` retry goes through the making screen, not a bare spinner.
   - `main.dart:98-110` resumed jobs register in `app.writes`, `finally` stops the making notification.
3. **Cover title**: `book/phone_source.dart:81` — no Hangul → `administrativeArea` (ko locale), strip Kecamatan/Kabupaten/Kota; reuse `_koreanNames` (`pipeline.dart:729`) if needed.
4. **Picking grids** (`ui/new_book/must_pick.dart`, `ui/making/picks_review.dart`, `ui/making/pairs.dart`, `swap_sheet.dart`)
   - Grids stay square (`BoxFit.cover`).
   - `imageOf`/`GalleryImage` take `long` from laid-out px (bucket 320/640/1280) — `ui/tokens.dart:70-91`.
   - must_pick: `CustomScrollView` + slivers (memory: all cells built at once today), sticky date chips.
   - pairs: original aspect ratio (contain), split available height so two portrait shots fit side by side or stacked, sharp (`long` 1280).
   - `Photo` errorBuilder for deleted photos.
   - Dead "+N 더 보기": open the day's unpicked photos grid (same grid widget) — `making_flow.dart:278`, `book_screen.dart:97`.
5. **Videos in review**: poster cell with ▶ + length (`pipeline.dart:35`), count text includes videos, remove/swap; segment playback (check native player vs `video_player` size cost) + choose start among 4 frames (`MediaChannel.kt:83`, `plan_check.dart:99`). Must-pick also lists videos (`new_book_flow.dart:182`).
6. **Two-page = landscape**: `flow/book_screen.dart:109-140` toggle sets landscape orientation; off/leave restores portrait; page height subtracts bars (`assets/book/index.html:36`).
7. **Real cover on home**: `book/exporter.dart` `renderCover` (shared setup 37-53) → `<books>/<id>/cover-<ms>.jpg` after write (`pipeline.dart:695` caller), edit save (`flow/edit_flow.dart:36`), rename (`main.dart:178`); `book/shelf_of.dart:12` prefers it; backfill old books lazily.
8. **3D book widget** `Book3D` shared by shelf / one / year / writing (after mockup pick): faces under one perspective, no skew; lean shadow tight at top. Remove `_Edged` skew. Long-press lift animates from the same pose.
9. **Empty states**: `_emptyOne` for 한 권씩; dashed 3D silhouette; tapping the placeholder starts a new book.
10. **Smaller fixes**: terms row (`main.dart:196`) hide until URL; book-screen photo sheet hides 빼기/표지로/더보기 → "다듬기에서"; elapsed time survives re-entry + progress by elapsed/150s + 3-min note (`ui/making/writing.dart`); notes saved on Book (`core/book.dart`); "넓히기" no-op when still <5 (`new_book_flow.dart:113`); onboarding slide 3 copy "원본 사진은 폰을 떠나지 않아요" + permission-denied line; timeline JSON parse in `Isolate.run` with busy label; PDF done copy; 44dp tap targets (onboarding skip, pairs 다 맡기기).

## Verification
- `flutter test` after each unit; screenshots at 360x640 / 412x915 / landscape 915x412.
- Release APK (`--dart-define-from-file`, check libapp.so host) to operator; device checks: overlap, keyboard in 다듬기, status bar, grid in exported JPG, two-page rotation, video segment play.
- Independent review once before send (back-button/double-charge path = money).
