# Codex task: catch app 0.7.5 — apply the video cut-out bench

Repo: C:\DC\DD\dot-lab (git). App: works/2026-11-09-catch/app (Android, Kotlin). Read first:
- works/2026-11-09-catch/research/seg-video-2026-11-29.md (the bench report: recommended pipeline + exact parameters)
- app/app/src/main/java/kr/dot/catchpet/seg/Segmenter.kt, AnimalCut.kt, CutOut.kt, HiRes.kt, game/Mask.kt, ui/CatchScreen.kt (makeGrip)

Already in the working tree, uncommitted, keep them: PetBrain.kt / PetWidgets.kt / PetBrainTest.kt (sleep pose = "curl"),
and Segmenter animals tracker now takes every non-person kind (committed in 500dcc32).

## Do (operator approved 11-30)
1. Live animals (report "L7"): for the tracked animal, run DeepLab once on a square crop of the tracked box x1.3 (as the
   report specifies) instead of only the whole-frame 320 px pass; keep the 90x160 grid output contract. Species name by
   majority over the last 5 passes (report notes this is unmeasured: keep it simple, a small ring buffer).
2. Live people, SAFE option (operator picked it): when BlazeFace finds no face in the person crop, re-check once on a
   larger head-region crop (report's parameters) before dropping the person. Do NOT accept people without a face.
3. Grip people (report): replace the selfie-multiclass person alpha with magic touch at the claw tip on the whole frame
   (long side <= 720), the model already in the APK; keep only the touched piece; same soft edge as animals.
   Remove the HiRes (selfie_multiclass 16 MB) download path and its fetch call entirely; keep the small selfie model
   only if still used anywhere, else remove it too. Keep group grabs (no claw tip) working with a sensible fallback.
4. Animals at grip: unchanged (method w stays).
5. versionCode 705, versionName "0.7.5" in app/app/build.gradle.kts.

## Tests / checks
- Pure logic gets JVM unit tests (majority vote, crop box math, piece selection). No tests for constants.
- Gradle: only one Gradle build machine-wide. Before running, check no other Gradle build is running
  (another agent may be building works/2026-11-09-standby). Use JAVA_HOME=C:/DC/tools/jdk-17 and --max-workers=2.
  Never run Gradle between 15:20 and 16:20 KST.
- Run: ./gradlew --max-workers=2 testDebugUnitTest assembleRelease (from works/2026-11-09-catch/app). CATCHPET_KS_PASS is
  in the environment; never print it.

## Commit
Commit only your paths plus the three pet files above: git add <paths>; git commit --only <paths> -m "...".
Conventional Commits, English, body has one "why" line, end with:
Co-Authored-By: Codex <noreply@openai.com>
Claude-Session: https://claude.ai/code/session_01UeACDamWfUUKEHZ7UEauHz
Do not push. Never git add -A. Do not touch other works or repos.
