# Codex task: 스탠드 스크린 new faces, round 2

Repo: C:\DC\DD\dot-lab (git). App: works/2026-11-09-standby/app (module `standby`, Kotlin + Compose, package kr.dot.sb).
Read: works/2026-11-09-standby/design-system.md, then the recent commits e299708f, aca8dd24, 1c417e5c, 6150b7a2
(`git show --stat`), which added faces MODULAR, FADE, WEATHER, BIG_ANALOG, GLASS_PHOTO (ui/clock/HomeFaces.kt,
GlassFace.kt, ClockRegistry.kt, model/Config.kt) and the calendar card big-date style (ui/cards/BigDateCalendar.kt).

Also read handoff-faces-2026-11-30.md (the previous implementer's notes, commit 1fb7f104) for file paths.

THE DESIGN SOURCE OF TRUTH is the HTML mockup works/2026-11-09-standby/mockups/homeview-faces.src.html (frozen).
Render it to look at it: "C:\Program Files\Google\Chrome\Application\chrome.exe" --headless=new --virtual-time-budget=5000
--window-size=1000,4300 --screenshot=<png> file:///C:/DC/DD/dot-lab/works/2026-11-09-standby/mockups/homeview-faces.html
(also add the class `bg-dark bgmode` or `bg-paper bgmode` to `<div class="wrap" id="page">` in a temp copy to see the
card-background modes, and class `night` for night).

## Operator decisions (11-30)
1. Remove the WEATHER face entirely (FaceId, registry, settings, previews, tests, screenshot tests). Config codec:
   a saved config holding it must load and fall back to DIGITAL. Revert the extra Open-Meteo fields / air-quality request
   added for it if nothing else uses them.
2. Re-match MODULAR, FADE, BIG_ANALOG and the calendar big-date style to the mockup (they were ported from an older
   draft; GLASS_PHOTO already matches). Mockup specifics: digits in Nunito (bundle Nunito as a font resource, OFL; check
   the license file into the res folder notes), Korean in the app's Korean font; MODULAR = 3 columns (date + month grid |
   weather with low/high bar | big dark dial); FADE = upright engraved numerals 3..9 fading at both ends, hands with
   inlay; BIG_ANALOG = 12/3/6/9 spread wider and fully inside the frame with margin in every slot (it currently clips
   the 12 at the top in full screen).
3. Colours: each new face offers face colour (판 색) + accent colour + colour shuffle like the existing faces, and the
   existing "배경 투명" option. With 배경 투명 the face draws on the card/board background (dark boards and the light
   paper theme) and re-picks ink for contrast exactly like the mockup's bg-dark / bg-paper token sets. No alpha hacks.
4. Calendar big-date (calendar card style): default ground = the card's background (follow the board/theme like other
   cards), with an accent colour (big date + today disc) the user can change; keep its current light "paper" ground
   as an optional choice if it fits the card options pattern. Night = red on black.
5. Calendar card big "today" date font: operator keeps the CURRENT font (11-30). No change, no setting.
6. Every face and the calendar style must look finished at every slot size, full screen on every device in the
   screenshot tests, portrait and landscape, and night. After the work, run the screenshot tests, then run
   `python mockups/make_size_gallery.py` from works/2026-11-09-standby (remove the weather entry from its FACES list
   and add shots for 배경 투명 dark/paper per face and the calendar on dark/paper if missing).

7. GLASS_PHOTO (1c417e5c) still lacks the mockup's edge refraction: the digits look a bit milky. On API 33+ add the
   displacement/refraction layer with a RuntimeShader (AGSL), keep the current down/up-scale blur as the fallback below
   33. Its options stay size + font (the photo is its ground, so 배경 투명 doesn't apply), but it gets an accent/tint
   choice for the rim light if that fits the options pattern.

## Rules
- Gradle: only one Gradle build machine-wide (other projects build too: check for running Gradle builds first and
  wait). JAVA_HOME=C:/DC/tools/jdk-17, --max-workers=2. Never run Gradle 15:20-16:20 KST.
- platform.R16HolderTest has 2 failures that predate this work; do not "fix" by weakening it; report whether they fail
  on aca8dd24's parent too (use `git worktree add` in a temp dir, never git stash).
- Commit per logical step with `git commit --only <paths>` (never git add -A), Conventional Commits in English, body
  with one "why" line, ending:
  Co-Authored-By: Codex <noreply@openai.com>
  Claude-Session: https://claude.ai/code/session_01UeACDamWfUUKEHZ7UEauHz
  Do not push, do not bump the version. Touch only works/2026-11-09-standby.
- Final output: commits, what changed per item, screenshot paths, open issues.
