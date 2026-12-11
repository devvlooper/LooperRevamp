---
description: Port one LooperKotlin doc (NN) from looper_music to Kotlin with exact parity, no own design
---

Usage: `/port-doc 12` (the doc number). Obey `AGENTS.md` for the whole run.

1. Read `AGENTS.md`, then `docs/00-index-and-how-to-use.md`, then `docs/NN-*.md` fully (all sections).
2. Make a checklist of every Dart file in the doc's §5 inventory. Work one file at a time.
3. For each Dart file: open it in `/home/hiteshsuthar/projects/looper_music` and read it fully. Grep `app/src/main/java/com/looper/music` for its Kotlin counterpart and edit that file instead of creating a new one.
4. Copy every layout, value, effect, animation, haptic and string exactly. Use `.s/.ts/.spDp`, `AppTokens`, `AppColors`, `AppFonts`, `AppIcons`, `TouchHaptics`, `core/motion/*`. Do not invent or use Material defaults.
5. Before moving to the next file, re-read the doc's Effects / Motion / Design values / Strings lines for this file and confirm each has a Kotlin counterpart.
6. Build with the command in `AGENTS.md` §4 step 6. Fix every error and warning you caused.
7. Run `python3 docs/tools/gen_docs.py` and confirm no ❌ left in doc NN (or write the reason).
8. Report: files changed, Dart files covered, anything not ported and why, values you could not find. Do not claim parity without the build and a device check.
