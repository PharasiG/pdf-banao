# CLAUDE.md — PDF Banao

> Put this file at the **root** of the repo. Claude Code reads it at the start of every session.

## What this project is
**PDF Banao** — a free, offline, no-ads Android app that turns photos into PDFs and does everyday PDF jobs (make smaller, join, split, lock, view).
Users: **Indian smartphone users aged 25–60**, many on cheap phones, many prefer Hindi, many not tech-savvy.
The owner's yardstick (11 Nov 2026): **a 55–60-year-old who isn't tech-savvy must be able to use every screen easily, without help.**

Before working on anything, read:
- `docs/PRD.md` — what to build (features + acceptance criteria)
- `docs/ARCHITECTURE.md` — how to build it (modules, patterns, rules)
- `docs/ROADMAP.md` — the task list; work on **one task at a time**
- `docs/decisions/` — past decisions; don't re-open them without asking
- `docs/QUESTIONS.md` — questions waiting for the owner, and the answers already given

## Key facts
- App name: **PDF Banao** (English) / **PDF बनाओ** (Hindi)
- Package: `io.github.zav.pdfbanao` (owner's GitHub username: `Zav`). This ID can never change after the first Play upload. · minSdk 26 · targetSdk 36 · compileSdk 37 (see `docs/decisions/000-project-setup.md`) · Kotlin · Jetpack Compose · Material 3 · Hilt · Room · Coroutines
- PDF writing/editing: **PdfBox-Android**. PDF rendering: Android **PdfRenderer**. Scanning: **ML Kit Document Scanner**.
- License: Apache 2.0. Distribution: Google Play only.

## Commands
```bash
./gradlew assembleDebug                 # build
./gradlew testDebugUnitTest             # unit tests (all modules)
./gradlew connectedDebugAndroidTest     # instrumented tests (needs emulator/device)
./gradlew spotlessApply                 # auto-format
./gradlew spotlessCheck detekt lintDebug  # checks CI runs
./gradlew assembleRelease               # check R8/ProGuard rules still work
```
Before saying a task is done, run `./gradlew spotlessApply`, then `./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug` (what CI runs) and the task's instrumented tests on the emulator.

## How to work
The owner wants as few interruptions as possible. Make the routine choices yourself, write the reasons down, and only stop to ask when a choice has a big or noticeable effect (see "When to ask the owner" below).

**A session works through a milestone** (or about 2–4 tasks of it), one task at a time, in roadmap order. For each task:
1. Read the task in `docs/ROADMAP.md` and the matching PRD section.
2. Make a short plan for yourself (files to add/change, tests to write). Don't wait for approval: go ahead, unless the plan needs something from "Ask the owner first".
3. Implement in small steps. Build often.
4. Write/update tests for the change.
5. Run the checks above. Fix all failures.
6. Tick the task box in `ROADMAP.md`. Write important choices and their reasons in `docs/decisions/NNN-*.md`.
7. **Commit**, once all checks pass: one commit per task, Conventional Commits (`feat(create): reorder pages by drag`). Commit only the files you changed for the task. **Don't push.** The owner pushes after the milestone check.
8. Go on to the next task.

**At the end of the milestone** (or when the session has to stop), hand over to the owner:
- What you did, **in simple language**. The owner prefers plain explanations to jargon.
- What to try by hand on the emulator or a real phone (the roadmap's "Milestone check").
- The open questions in `docs/QUESTIONS.md`.
- A short hand-over note for the next session, in the shared notes folder if there is one.

## When to ask the owner
**Decide yourself**, and write the reason in `docs/decisions/` when it matters later:
- How the code is built: classes, files, modules, patterns, splitting work.
- Libraries that fit the rules below (free license, maintained, latest stable, small).
- Small screen details that follow the PRD and the app's current look: spacing, icons, English wording in the style of PRD §7.
- How to test, fixing failing checks, small changes to check settings (with the reason written next to them).

**Ask the owner first**, and wait for the answer:
- Anything users would clearly notice that the PRD doesn't already decide: a new screen or step, a changed flow, a different default, a feature left out.
- Going against the PRD, `ARCHITECTURE.md` or an earlier decision in `docs/decisions/`.
- Anything in "Rules — never" below.
- A noticeable cost to users: the app getting clearly bigger (for example over 500 KB from one library), slower to start, or less private.
- Anything hard to undo or public: pushing, Play Console, signing keys, accounts, payments, deleting files outside the project.

**Questions that can wait:** don't stop. Pick a safe default that is easy to change, carry on, and add the question to `docs/QUESTIONS.md`: what you chose, where, and what the other options were. The owner answers them all at once at the milestone check.

## Rules — always
- Keep the UI and the choices as simple and as few as possible (the 55–60-year-old yardstick above). Prefer good
  defaults over options; hide anything rarely needed behind "Options"; one clear main button per screen.
- Follow the module rules: features → core only; features never import other features; no PDF/file logic in ViewModels or Composables.
- Every screen: `UiState` data class + `Event` sealed interface + `@HiltViewModel` + stateless `Screen` composable + `Route` composable.
- **All user-visible text goes in `core/ui/src/main/res/values/strings.xml` AND `values-hi/strings.xml`.** Never hard-code text in Kotlin. Mark new Hindi strings with a `<!-- TODO review -->` comment so a native speaker can check them.
- Use the simple words from PRD §7 ("Make PDF smaller", not "Compress").
- Heavy work runs through `JobRunner`, off the main thread, one page at a time. Always downsample images. Always `recycle()` bitmaps after writing a page.
- Write to a temp file, then move to the final place. Clean temp files on failure/cancel.
- Never overwrite the user's original file unless they explicitly chose to.
- Touch targets ≥ 48 dp. Every icon button has a `contentDescription`. Layouts must work at 200% font size.
- Edge-to-edge with proper insets; use `BackHandler` / predictive back (no `onBackPressed()` overrides).
- Add new dependencies only via `gradle/libs.versions.toml`, latest stable version.

## Rules — never (ask the owner first if you think you need one of these)
- Never add the `INTERNET` permission, analytics, ads, Firebase, or any tracking SDK.
- Never request `MANAGE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE` (beyond the API ≤ 28 write case), or `READ_MEDIA_*`.
- Never use iText or any AGPL/GPL library.
- Never log passwords or file contents.
- Never commit keystores, passwords, or `local.properties`.
- Never do large refactors outside the current task.

## Sample files for tests
Put small test images/PDFs in `core/pdf/src/androidTest/assets/` (keep each under 200 KB). Include: portrait photo, landscape photo, photo with EXIF rotation, 3-page PDF, password-locked PDF (password `test123`).
