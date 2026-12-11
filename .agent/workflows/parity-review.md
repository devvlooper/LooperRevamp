---
description: Review the current diff for invented design, mixed styles, and janky Compose code
---

Usage: `/parity-review` after any port. Act as a strict reviewer; fix what you find.

1. `git diff` (and untracked files). For every changed composable, open the Dart file it ports.
2. Flag and fix each of these:
   - A number, color, duration, curve, string or icon that is not in the Dart file (invented design).
   - `MaterialTheme.colorScheme`, default `tween()`/`spring()`, default ripple/Card/TopAppBar/sheet look where Dart has custom values.
   - Raw `dp`/`sp` where Dart uses `.s`/`.ts`/`.sp`; local constants duplicating `AppTokens`.
   - Child order, conditions or settings checks that differ from the Dart widget.
   - Changes to files outside the task.
   - Animated values read in composition instead of `graphicsLayer {}` / `offset {}` / `drawBehind {}`.
   - Lazy lists without `key`, work inside item lambdas, unstable lambdas/models, IO on the main thread.
   - Dead code, TODO stubs, `@Suppress` hiding warnings.
3. Rebuild (AGENTS.md §4 step 6) and list each fix as `file:line — Dart file:line — what changed`.
