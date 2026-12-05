# 스탠드 스크린 다국어 (T-0203, 2026-12-05)

Goal: first production release goes worldwide. English is the default (`res/values/`), Korean in `res/values-ko/`.
On a Korean phone the app must read exactly as today.

## Rules

1. **What moves to resources:** every user-visible string in `standby/src/main` and `standby/src/public`.
   **What stays as is:** log / `record()` / `Measure` / debug text, `personal` flavor-only screens, code comments,
   test fixtures, and the 한글 시계 face's own Korean word glyphs (it is a Korean word clock; its *name* is translated).
2. **Files:** each work group writes its own pair `res/values/strings_<group>.xml` + `res/values-ko/strings_<group>.xml`.
   Key prefix = group name (`more_`, `board_`, `clock_`, `card_`, `sys_`, `model_`) so groups never collide.
   `app_name` stays in `strings.xml`.
3. **Compose:** `stringResource(R.string.x)` / `stringResource(R.string.x, arg)`. Outside composition: `ctx.getString`.
   Data/model types that carry a label (enums in `model/Config.kt`, `ClockRegistry`, theme names): change the field to
   `@StringRes val label: Int` (keep the Korean literal as a code comment only if it helps). Do not keep two parallel
   label fields.
4. **Format args:** positional `%1$s` / `%1$d`. Counts with a unit use `<plurals>` in English (`1 minute` / `5 minutes`);
   Korean plurals may use `other` only.
5. **Korean particles (조사):** where code picks 이/가, 을/를 etc. at runtime, keep that helper for Korean and write the
   English string without it (pass the whole phrase through a resource with an arg).
6. **Dates and times — Korean must not change by a single character (operator 12-05).** Every date/time pattern
   becomes a string resource: `values-ko` holds today's exact pattern (`yyyy년 M월 d일`, `M/d (E)`, …), `values` holds an
   English pattern (`MMM d, yyyy`, `EEE, MMM d`, …). Format with the current app locale (not `Locale.KOREAN`). Do NOT
   use `getBestDateTimePattern` for Korean — it gives different Korean output. 12/24 h already follows
   `use24h ?: DateFormat.is24HourFormat`.
   Same principle everywhere: Korean output identical to today, byte for byte (text, punctuation, spacing, 조사).
7. **English voice:** short, plain, friendly, sentence case, no exclamation marks — like iOS settings. The product name
   is "Stand Screen". Never "StandBy" (Apple trademark). Keep the Korean text byte-identical to today's literal.
8. **Tests:** Robolectric runs Korean: `src/test/resources/robolectric.properties` → `qualifiers=ko-rKR`. Tests that set
   their own qualifiers must start them with `ko-rKR-` (Robolectric replaces, not merges). New English check:
   `I18nTest` renders a few screens with `en-rUS` and asserts no Hangul in visible text.
9. **Do not build in parallel.** Only the coordinator runs Gradle.
