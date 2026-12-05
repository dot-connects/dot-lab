# i18n phase B brief (shared by the five group agents)

Project: Android app "Stand Screen", Kotlin + Jetpack Compose, `C:\DC\DD\dot-lab\works\2026-11-09-standby\app`,
module `standby` (source sets `src/main`, `src/public`, `src/personal`). Windows + Git Bash.

Read first: `docs/i18n-spec.md` (rules — follow exactly) and look at phase A's result as the pattern:
`standby/src/main/res/values/strings_model.xml`, `values-ko/strings_model.xml`, and how `model/Config.kt` /
`ui/clock/ClockRegistry.kt` now use `@StringRes val label: Int` (callers use `stringResource(x.label)` or
`ctx.getString(x.label)`).

Hard rules:
- **Korean output must stay byte-identical** to today (text, spaces, punctuation, 조사, line breaks, date patterns).
  Copy each Korean literal into `values-ko` exactly; escape for XML/Android (`'` → `\'`, `"` → `\"`, `&` → `&amp;`,
  `<` → `&lt;`, `%` that is not a format arg → `%%` only if the string has args, `@`/`?` at start → `\@`/`\?`).
  Strings built by concatenation/templates (`"${n}분"`, `"$a · $b"`) become one resource with positional args.
- Edit ONLY your group's files (listed in your prompt) and your own resource pair
  `standby/src/main/res/values/strings_<group>.xml` + `values-ko/strings_<group>.xml`, keys prefixed `<group>_`.
  If a fix seems to need another group's file, do not edit it — list it in your report.
- Leave Korean as is: log / `record()` / `Measure` / debug strings, personal-only code, comments, test fixtures.
- `contentDescription` / `onClickLabel` / semantics text are user-visible (TalkBack) — localize them too.
- English: short, plain, friendly, sentence case, no exclamation marks; product name "Stand Screen"; never "StandBy".
- **Do NOT run Gradle** (other agents work in parallel; the coordinator builds once at the end). Instead, re-read each
  edited file and check imports (`androidx.compose.ui.res.stringResource`, `kr.dot.sb.R`, `pluralStringResource` if used),
  that `stringResource` is only called inside `@Composable` scope, and that every key you reference exists in BOTH xml files.
- Korean text in shell heredocs gets mangled in Git Bash — use your file edit tools.

Report (Korean, concise): files changed, number of strings moved, keys/English choices you were unsure of, every
Korean string you deliberately left and why, anything outside your files that must change (with file:line).
