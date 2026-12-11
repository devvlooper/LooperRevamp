---
description: STRICT port of ONE Dart file at a time with proof. No "done" without evidence.
---

Usage: `/strict-port 12` (the doc number). Paste the same text as a prompt if workflows are off.

```text
You are porting docs/NN from looper_music (Flutter) to LooperKotlin (Compose). AGENTS.md is law.

TRUTH RESET
- Earlier runs claimed docs 00–34 were "done". That claim is FALSE. Treat every Kotlin file as
  unverified old code until you prove it matches the Dart file line by line.
- A ✅ in the docs only means a Kotlin name exists. It does NOT mean the port is correct. Never use ✅ as proof.
- You may NOT tick any checkbox in docs/. Only the user ticks them after a device check.

SCOPE
- Work on doc NN only, and on ONE Dart file at a time, in the order of the doc's §5.
- Maximum 3 Dart files per session. Stop after 3 and report. Do not jump ahead. Do not "summarize the rest".
- Do not edit any Kotlin file that does not port a Dart file in this doc.

FOR EACH DART FILE (all steps, no skipping)
1. Open the Dart file in /home/hiteshsuthar/projects/looper_music and read ALL of it (not the doc excerpt).
2. Find its Kotlin counterpart (grep). Read ALL of it.
3. Write a ledger file docs/parity/NN-<dart-file-name>.md with one row per item:
   | Dart file:line | Dart code (exact) | Kotlin file:line | Kotlin code (exact) | Status |
   Items = every widget in the tree (in order), every number, color, radius, padding, font, icon,
   string, condition/setting check, gesture, haptic, Duration, Curve, spring, blur, gradient, shadow, shader.
   Status is one of: MATCH, FIXED, MISSING, DIFFERENT.
4. Fix every MISSING and DIFFERENT row by copying the Dart value/behavior exactly. Then update the row to FIXED
   with the real Kotlin file:line. Rows still not fixed stay MISSING with a one-line reason.
5. Delete old Kotlin code that this file replaces (old MVP versions, duplicates, unused composables).
   Old and new must never both exist.
6. Smoothness check for this file, each answered yes/no in the ledger with file:line:
   - animated values read only inside graphicsLayer {} / offset {} / drawBehind {}
   - every Lazy list has key and contentType
   - no IO/DB/bitmap/JSON on the main thread
   - Dart Curves/Durations/springs mapped to AppCurves/AppDurations/AppSprings (no default tween()/spring())
   - no MaterialTheme.colorScheme, no invented Color(0x...), no raw dp where Dart uses .s/.ts/.sp

FORBIDDEN (instant failure)
- Inventing any value, layout, icon, string or animation. Using Material defaults instead of Dart values.
- Writing a row as MATCH without both exact code snippets in the row.
- Stubs, TODOs, empty lambdas `{}` for actions the Dart code performs, placeholder text, "simplified version".
- Saying "done", "complete", "all ported", "pixel-perfect", "parity achieved" in any form.

GATE (before reporting)
- Run: JAVA_HOME=/opt/android-studio/jbr ./gradlew testGithubDebugUnitTest testPlayDebugUnitTest assembleGithubDebug assemblePlayDebug -Pksp.incremental=false --console=plain
- Paste the last 15 lines of its output. If it is not BUILD SUCCESSFUL, fix it; do not report success.
- Run python3 docs/tools/gen_docs.py.

REPORT (only this format)
- Dart files handled this session: list.
- Ledger files: list, with counts per file: MATCH / FIXED / MISSING / DIFFERENT.
- Every remaining MISSING/DIFFERENT row, copied out.
- Old code deleted: file list.
- Build output tail (pasted).
- Next Dart file to do.
- Status line, exactly: "UNVERIFIED ON DEVICE — user must compare side by side."
```
