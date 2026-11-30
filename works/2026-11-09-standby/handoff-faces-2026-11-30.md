# Handoff — new clock faces (2026-11-30, for Codex)

Final design: `mockups/homeview-faces.src.html` (frozen, "v5"; Compose mapping for the glass clock is in the HTML
comment above its SVG). Build: `JAVA_HOME=C:/DC/tools/jdk-17`, from `app/`:
`./gradlew.bat :standby:testPersonalDebugUnitTest --tests "kr.dot.sb.clock.HomeShots" -Proborazzi.test.record=true --max-workers=2`
(`-Pshot.group=modular,fade` renders some faces; one Gradle run at a time machine-wide; none 15:20–16:20 KST).
Shots land in `app/standby/build/shots/iphone/home/`. Paths below are under `app/standby/src/`.

## Done (committed, not pushed, version not bumped)

| Commit | What |
|---|---|
| `e299708f` | MODULAR, FADE, WEATHER, BIG_ANALOG in `main/.../ui/clock/HomeFaces.kt`; weather feed fields + air-quality request |
| `aca8dd24` | 달력 card style `CalendarStyle.BIG_DATE` (`ui/cards/BigDateCalendar.kt`), generic card arrows in `ui/cards/Cards.kt`, codec field `calendarStyle` |
| `1c417e5c` | GLASS_PHOTO (`ui/clock/GlassFace.kt`), also a clock card (photo fills the card) |
| `6150b7a2` | margins for faces drawn in a slot without a card (settings thumbnails) |

Tests: `test/.../ui/clock/HomeFacesTest.kt` (ModForm drop order, FadeFit, weather tiles, parsers),
`test/.../board/CalendarStyleTest.kt`, shots `test/.../clock/HomeShots.kt`, settings `SettingsClockShots`.
All four faces + calendar were ported from the 10:58 mockup, i.e. the **pre-polish look**.

## Remaining, in the lead's order

1. **Glass**: built on the final mockup, but no displacement layer (API 33+ `RuntimeShader`; minSdk is 34) and the
   blur is a downscale (`soft` in `GlassPhotoFace`). Compare with the mockup; bevel is weaker than the design.
2. **Re-match to the final mockup** (keep `ModForm`, `FadeFit`, slot rules, data, tests; change drawing only):
   - Bundle **Nunito** (OFL) as a font resource; all numerals Nunito tabular. `FontId.ROUNDED*` already map to a
     Nunito variable font (`ui/theme/Fonts.kt`) — check it covers weights 200–900 before adding a file.
   - 모듈: 3 columns (date + month | weather with min–max bar | big recessed dark dial). `ModForm.of` needs a new wide form.
   - 흐려지는 숫자: upright engraved numerals (three draws), ellipse rx 48 / ry 34, hands with inlay + counterweight.
   - 큰 숫자 아날로그: Nunito 800, tone-on-tone, all numerals inside the frame (lead: "12" touched the top edge).
   - 달력 큰 날짜: Nunito 900, rows fill to the bottom.
   - Night per face: ground `#000`, ink `#FC0000`, secondary `#A80000`, non-text `#3A0000` (mockup "night tokens"
     block). Current code lerps to `ThemeTokens.NIGHT_INK` (the app's candle ink) — ask before overriding app-wide tokens.
   - 모듈 small slots: date / weather text got too small; raise the floors in `date()` / `weather()` and let `ModForm` drop instead.
3. **Remove 날씨 시계**: `FaceId.WEATHER`, `WeatherFace` + tiles in `HomeFaces.kt`, registry / `ColorShuffle` / `ClockFaces`
   entries, tests, shots, `"하늘 색"` in `settings/ClockScreens.kt`. Add a decode fallback (stored `WEATHER` in `styles`,
   `myClocks`, `clockCardFace` → drop or DIGITAL; see `Migrations.myClocks`, which already drops unknown ids).
   Revert `feelsC/windMs/pm10/pm25` (`ui/state/State.kt`), `AirParser` + url fields (`data/Parsers.kt`),
   `Feeds.airText`, the air call in `StandbyStateHolder.fetchWeather`, sample values in `settings/Preview.kt` and `test/.../ShotKit.kt`.
4. **Colours**: every new face needs 판 색 + 강조 색 + 색 조합 바꾸기 + 배경 없애기. MODULAR / FADE / BIG_ANALOG have all four
   (`Home.dial/accent/shuffled`, `StyleRow.CLEAR_BG`). GLASS_PHOTO has only SIZE + FONT and no shuffle plan — add them.
5. **Calendar big-date on the card system**: now paints a fixed light plate. Draw on the card plate with `e.ink`,
   add an accent (big number + today disc), optional "종이 바탕". `FaceArrows(scrim = …)` in `Cards.kt` assumes the light plate.
6. **Shots + gallery**: add 배경 없애기 on a dark board and on `Theme.DAYPAPER` per face, big-date on dark + paper; then
   `python mockups/make_size_gallery.py` (from `works/2026-11-09-standby`) and check every face has each name in its `SCREENS` list.
   Also make the weather fixture coherent if the face stays anywhere (−12° under high 11° / low 2°).

## Open question

`kr.dot.sb.platform.R16HolderTest` — `after20sClearsKeepScreenOnAndATouchSetsItAgain` and
`autoWithoutALightSensorGoesOffAt20s` fail (`expected [true, false] but was [true]`). They still fail with
`StandbyStateHolder.kt` restored to HEAD, so probably older than this work, but **not yet confirmed on the parent of
`e299708f`** — check in a git worktree (no `git stash`: sessions share the index).
