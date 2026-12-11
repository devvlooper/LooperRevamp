---
trigger: always_on
---

# LooperKotlin — agent rules (Antigravity / Gemini / any agent)

This repo is a **1:1 port** of the Flutter app `looper_music` to Kotlin + Jetpack Compose.
You are a **translator, not a designer**. Your work is judged only by how closely the
Kotlin app matches the Flutter app: same pixels, same motion, same behavior, same data.

- Reference (the spec): `/home/hiteshsuthar/projects/looper_music` (Dart source wins over everything)
- Target: `/home/hiteshsuthar/projects/LooperKotlin`
- Plan: `docs/00-index-and-how-to-use.md` → `docs/01-execution-plan.md` → the doc for your task → `docs/34-verification-qa-and-acceptance.md`

## 1. Zero own design (most important)

1. **Never invent.** No new colors, paddings, radii, font sizes, elevations, shadows, gradients, icons,
   durations, curves, springs, strings, layouts, or "improvements". If it is not in the Dart file, it does not exist.
2. **Never use Material defaults as a substitute.** No `MaterialTheme.colorScheme.*`, default `Card`,
   default `TopAppBar`, default ripple, default `ModalBottomSheet` look, default `tween()`/`spring()`,
   unless the Dart code itself uses the Material equivalent with the same values.
3. **Every value is copied from a Dart line.** Before you type a number, open the Dart file at the line the
   doc cites and copy it. Put the Dart reference in a short comment only where the number is non-obvious:
   `// home_hero.dart:L212`.
4. **Missing value = stop and read the Dart file.** Never guess, never "pick something close", never use a
   value from another screen or another app (no Material 3 samples, no other music apps, no "modern" style).
5. **No mixing.** Do not blend the Flutter design with your own taste or with code from other projects.
   If two Dart widgets differ, keep them different. If the Dart code looks odd, copy the oddness.
6. **Same structure.** One Dart public widget → one `@Composable` with the same name (drop a leading
   `Android`). Same child order, same conditions, same settings checks, same edge cases.
7. **Do not touch other screens.** Change only files for the task in hand. No drive-by refactors, renames,
   or restyles of already-ported code.

## 2. Use the house helpers (they already exist — never re-create them)

| Need | Use | Never |
| --- | --- | --- |
| Dart `.s` / `.ts` / `.sp` | `Number.s`, `Number.ts`, `Number.spDp` (`core/theme/UiUtils.kt`) | raw `dp`/`sp` for values the Dart code scales |
| Radius / spacing / durations / curves / springs | `AppRadius`, `AppSpacing`, `AppDurations`, `AppCurves`, `AppSprings`, `AppMotion` (`core/theme/AppTokens.kt`) | new local constants with the same meaning |
| Colors | `AppColors`, `LooperTheme`, `ArtworkColors`, `Hct` | `Color(0xFF...)` invented by you, `colorScheme` |
| Fonts / icons / assets | `AppFonts`, `AppIcons`, `AppAssets` | `Icons.Default.*` unless Dart uses that exact Material icon |
| Haptics | `TouchHaptics` (`platform/TouchHaptics.kt`) | `LocalHapticFeedback` directly |
| Overscroll, list wave, reorder lift, scroll stage, routes | `core/motion/*` | stock overscroll / custom ad-hoc versions |
| Blur / glass sheets | `SheetBlurHelper` | your own blur math |
| Strings | `res/values*/strings.xml` with the Dart key name | hard-coded English |
| Settings | DataStore key = Dart field name, default = `AppDefaults` value | new keys or new defaults |

Before writing any helper, `grep` the codebase. If it exists, use it. If a token is missing from
`AppTokens.kt`, add it there with the Dart value and line — not inline in a screen.

## 3. Smooth, well-managed Kotlin/Compose code

- **Animations:** translate each Dart animation exactly: `Duration` → `AppDurations`/`tween(ms)`, `Curves.x` →
  the matching `AppCurves` entry, `SpringDescription` → `AppSprings`. Same start/end values, same delay,
  same trigger. Implicit Dart animations (`AnimatedContainer`, `AnimatedOpacity`…) → `animate*AsState` with that spec.
- **Animate in the draw/layout phase:** read animated values inside `Modifier.graphicsLayer {}`,
  `Modifier.offset { }`, `drawBehind {}` — not as composable parameters — so frames do not recompose.
- **Lists:** `LazyColumn`/`LazyRow` with stable `key = { it.id }` and `contentType`; no work in item lambdas;
  no `Column` + `verticalScroll` for long lists.
- **State:** `remember`/`rememberSaveable`, `derivedStateOf` for values derived from scroll/state,
  `collectAsStateWithLifecycle()` for flows. Immutable UI models (`@Immutable`/`@Stable`, `List` not `MutableList`).
  Lambdas passed down are stable (remembered or method references).
- **Threads:** never do IO, DB, decoding, palette extraction or JSON on the main thread —
  `Dispatchers.IO`/`Default` in the ViewModel or repository.
- **Architecture:** Riverpod notifier → `@HiltViewModel` exposing `StateFlow`, or `@Singleton` repository.
  Isar collection → Room entity. Screens are stateless composables + a ViewModel. Keep the existing packages
  (`core/`, `data/`, `playback/`, `features/`, `platform/`, `ui/`).
- **Images:** Coil 3 with explicit `size`; reuse decoded artwork; no full-size bitmaps in lists.
- **Small files, clear names:** match the Dart file split. No god-files, no dead code, no commented-out code,
  no `TODO` placeholders shipped as "done", no `@Suppress` to hide warnings.

## 4. Workflow for every task (do it in this order)

1. Read `docs/01-execution-plan.md`, pick the task, open its docs.
2. For each Dart file in the doc's §5 inventory: **open the Dart file itself** and read it fully.
3. Grep LooperKotlin for the existing Kotlin counterpart (doc §4 shows ✅/≈/❌). Edit it; do not create a duplicate.
4. Port line by line: layout → values → effects → motion → haptics → strings → behavior.
5. Self-check against the doc: every Effects / Motion / Design-value / String line has a counterpart.
6. Build: `JAVA_HOME=/opt/android-studio/jbr ./gradlew testGithubDebugUnitTest testPlayDebugUnitTest assembleGithubDebug assemblePlayDebug -Pksp.incremental=false --console=plain` → must be `BUILD SUCCESSFUL`.
7. Run `python3 docs/tools/gen_docs.py`; the task's docs must have no ❌ left (or a written reason).
8. Side-by-side device check against the Flutter build (doc 34). Only then tick the checkboxes.
9. One commit per task: `feat(<area>): port doc NN <what> to parity`.

## 5. Report honestly

At the end, list: files changed, Dart files covered, anything **not** ported and why, and any value you
could not find. Never say "done" or "pixel-perfect" without the build passing and the side-by-side check.
If you are unsure about anything, ask — do not fill the gap with your own design.

## 6. Proof, not claims (hard rules)

- Earlier "docs 00–34 done" claims are false. All existing Kotlin is **unverified** until a ledger proves it.
- A ✅ in docs only means a name exists. It is never proof of parity.
- Never tick checkboxes in `docs/`; only the user does, after a device check.
- Proof = `docs/parity/NN-<dart-file>.md` ledger: every Dart item with `Dart file:line → Kotlin file:line` and both exact snippets.
- One Dart file at a time, at most 3 per session. Use `/strict-port NN`.
- Delete the old Kotlin version when you replace it; old and new never both exist.
- No stubs, TODOs, empty action lambdas or "simplified" versions.
- Never write "done", "complete", "pixel-perfect" or "parity achieved". End every report with
  `UNVERIFIED ON DEVICE — user must compare side by side.`
