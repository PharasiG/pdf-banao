# PDF Banao — Roadmap

> Put this file at `docs/ROADMAP.md`.
> Do the tasks in order, one at a time. One Claude Code session works through a milestone (or about 2–4 tasks of it). Tick `[x]` when done.

---

## Part A — How to build this with Claude Code (read once)

### One-time setup (you do this)
1. Install **Android Studio** (latest stable) and create an emulator: Pixel, Android 16. Later also create a small one: 2 GB RAM, Android 8.0.
2. Install **Git** and create an empty GitHub repo `pdf-banao`.
3. Install **Claude Code** and open a terminal in the repo folder.
4. Copy these files in: `CLAUDE.md` (root), `docs/PRD.md`, `docs/ARCHITECTURE.md`, `docs/ROADMAP.md`. Commit them.

### The loop for every milestone
1. Start a fresh Claude Code session and say:
   ```
   Do the next tasks of milestone <number> from docs/ROADMAP.md, following CLAUDE.md.
   ```
2. It works through the tasks one by one: builds, tests, ticks the box and commits each task. It decides the
   routine things itself and only stops to ask about big or noticeable choices (CLAUDE.md, "When to ask the owner").
   Questions that can wait go into `docs/QUESTIONS.md`.
3. At the end of the milestone, it tells you in plain words what it did and what to try.
4. **Run the app yourself** on the emulator and a real phone (the "Milestone check" below). If something is
   wrong, describe what you saw ("the 3rd photo is sideways in the PDF"), not how to fix it.
5. Answer the questions in `docs/QUESTIONS.md` (in the file or in chat).
6. When happy: `git push`.

### Tips
- **Don't let it skip tests.** Say: "Run the tests and show me they pass."
- **If it goes in circles** (same bug 3 times), stop it and start a fresh session with what you learned.
- **Every task is its own commit**, so one task is easy to undo: `git log` shows them, and `git revert <commit>` undoes one.
- **Check in a real phone** at the end of each milestone, ideally a cheap one.

---

## Part B — Tasks

### Milestone 0 — Foundation
- [x] **0.1 Create the project.** Multi-module Gradle project as in ARCHITECTURE §3 (`:app`, `:core:*`, `:feature:*`), version catalog, Kotlin, Compose, Material 3, Hilt, Navigation Compose. Package `io.github.zav.pdfbanao`. minSdk 26, targetSdk/compileSdk 36. App shows an empty Home screen with the title "PDF Banao". Edge-to-edge on. Add a `.gitignore` for Android. Confirm `./gradlew assembleDebug` builds and the app runs on the emulator.
- [x] **0.2 Code quality + CI.** Spotless/ktlint, Detekt, Android Lint. GitHub Actions workflow: build, unit tests, checks on every push and pull request. Add `README.md` and `LICENSE` (Apache 2.0).
- [x] **0.3 Theme + base components.** Light/dark theme, typography that scales well, `BigActionCard`, `ToolTile`, `ProgressScreen`, `ConfirmDialog`. `strings.xml` in English + Hindi with app name ("PDF Banao" / "PDF बनाओ"). Home screen layout from PRD §5 with placeholder buttons.
- [x] **0.4 PDF engine spike.** In `:core:pdf`, a quick test: make a 10-photo PDF with PdfBox-Android (JPEG embedded) and with Android `PdfDocument`. Compare file size and time. Record the result in `docs/decisions/001-pdf-engine.md`. (Expected: PdfBox gives much smaller files.)

**Milestone check:** app opens, looks right in light/dark, CI is green.

### Milestone 1 — Core flow, end to end (can be plain-looking)
- [x] **1.1 Pick photos.** "Photos to PDF" opens the Photo Picker (multi-select, up to 100). Selected photos show as a simple list.
- [x] **1.2 Image processing.** `:core:image` `ImageProcessor`: decode at reduced size, fix EXIF rotation, encode JPEG at given quality. Unit/instrumented tests with sample photos.
- [x] **1.3 Make the PDF.** `PdfCreator.createFromImages` with default options (A4, small margin, medium quality), one page at a time, progress callback. `JobRunner` with cancel. Progress screen.
- [x] **1.4 Name and save.** Name dialog (default name, text pre-selected, bad characters removed, `(1)` for duplicates). Save to `Documents/PDF Banao` via MediaStore (and legacy path for Android 8–9). Room `documents` table + `DocumentRepository`.
- [x] **1.5 Done screen.** Tick, name, pages, size. Share on WhatsApp (if installed), Share, Open, Save as (SAF), Print, Make another.

**Milestone check:** pick 30 photos → PDF → share on WhatsApp works on the emulator and a real phone. 🎉 This is your first usable app.

### Milestone 2 — Make the create flow great
- [x] **2.1 Arrange pages screen.** Thumbnail grid with numbers, drag to reorder, delete, "+ Add more".
- [x] **2.2 Rotate, crop, filter.** Per-page rotate, crop (crop library — record choice in `docs/decisions/`), Original / B&W / Grey filter.
- [x] **2.3 Options sheet.** Page size, margin, quality, target size; estimated file size shown live. Target-size search logic with unit tests (ARCHITECTURE §6).
- [x] **2.4 Scan with camera.** ML Kit Document Scanner → pages into Arrange screen. Friendly fallback if Play services unavailable. Check whether it works without `INTERNET` permission; record result.
- [x] **2.5 Share into the app.** Intent filters for `image/*` (single + multiple) → Arrange screen.
- [x] **2.6 ID card mode.** Front + back on one A4 page at real card size; "Make bigger" option. Test by printing at 100%.
- [x] **2.7 Settings (basic).** Language (English/Hindi, per-app language), theme, default quality/page size/margin. DataStore.

**Milestone check:** test with 2–3 real people from the target group. Watch them use it without helping. Note where they get stuck.
*Owner's check, 11 Nov 2026: everything works. Reminder for all later work: keep the UI and options as simple as
possible, so a 55–60-year-old who isn't tech-savvy can use it conveniently.*

### Milestone 3 — My PDFs and viewer
- [x] **3.1 My PDFs list.** Thumbnails, name, size, pages, date. Search and sort. Remove entries whose files are gone. "Recent PDFs" on Home.
- [x] **3.2 File actions.** Rename, delete (confirm), share, save as, details. Multi-select: share, delete.
- [x] **3.3 Viewer.** `PdfRenderer` viewer: scroll, pinch zoom, page indicator, jump to page. Password prompt for locked PDFs.
- [x] **3.4 Open from outside.** "Open with PDF Banao" (`ACTION_VIEW application/pdf`), share-in for PDFs with quick tools menu, "Open a PDF" button in My PDFs (SAF + persistable permission).

### Milestone 4 — Tools
- [x] **4.1 Tools hub + shared tool pattern.** Tools grid; reusable pick → options → progress → done flow. Decide foreground-service approach for long jobs; record in `docs/decisions/`.
- [x] **4.2 Join PDFs.** Pick many, reorder, join. Allow adding photos.
- [x] **4.3 Split / Take out pages.** Select pages; selected → new PDF; each page separate; every N pages.
- [x] **4.4 Arrange pages of a PDF.** Reorder, rotate, delete, add photo pages; save as new.
- [x] **4.5 Make PDF smaller.** Levels + target size; normal (re-compress images) and strong (re-render) methods; before/after size.
- [x] **4.6 Lock / Unlock.** AES-256 lock with confirm + warning; unlock with password.
- [x] **4.7 PDF to photos.** All/selected pages → JPGs in `Pictures/PDF Banao/<name>/`; share.

**Milestone check:** every tool works on a 50-page PDF on the low-end emulator without crashing.
*Claude's check, 16 Nov 2026: passed, no crash or "not responding". New low-end emulator `Low_end_2GB_API_31`
(Android 12, 2 GB RAM, 2 cores, 720×1280, app memory limited to 128 MB like a cheap phone). A 50-page scan (19.5 MB)
and a 50-page text PDF: viewer to page 50; Make smaller Medium 20 → 9.1 MB (~8 s), Much 3.6 MB, under 2 MB → 1.6 MB,
under 200 kB → the right "Could not reach" message; Join 150 pages (~3 s); Take out pages, each page its own PDF
(50 PDFs, ~3 s); Arrange (turn, delete, save 49 pages); Lock and Remove password (~3 s each, opened in the viewer);
PDF to photos, 50 High photos (~12 s). The app used at most ~170 MB of memory. Left for task 5.3: Android 8, turning
the phone or switching apps mid-job, 100 photos. Waiting for the owner's own check on the phone.*

### Milestone 5 — Polish, language, accessibility
- [ ] **5.1 Hindi complete.** All strings translated; remove `TODO review` after a native speaker checks them. Check no text is cut off in Hindi.
  *16 Nov 2026: all translated, read through and every screen checked in Hindi at 200% (decision 028); waiting for a
  native speaker's check of `docs/hindi-review.md` (QUESTIONS.md 10).*
- [x] **5.2 Accessibility pass.** 200% font size on every screen, TalkBack labels, 48 dp targets, colour contrast.
- [x] **5.3 Low-end phone pass.** 2 GB RAM / Android 8 emulator: 100 photos, 50-page merge, rotate phone mid-job, switch apps mid-job. Fix all crashes and freezes.
  *18 Nov 2026: run on Android 8.0 and Android 12, both 2 GB with a 128 MB app limit (decision 030). No crash or
  freeze in the jobs; fixed: on Android 8.0/8.1 one locked PDF broke every PDF until a restart; on Android 8–9 turning
  off the storage permission emptied My PDFs; a refused permission lost the typed name. Question 11 asks about the
  photo order from Android's older file picker.*
- [x] **5.4 Error messages.** Every `AppError` has a simple message that says what to do next. Test storage-full and wrong-password cases.
  *18 Nov 2026: three messages now say what to do (not a PDF, too big for the phone, locked in a tool); a full phone
  says "Phone storage is full" in every case tried on a filled emulator (decision 031).*
- [ ] **5.5 First-run touches.** App icon, splash, empty states with helpful text ("No PDFs yet. Tap 'Photos to PDF' to make your first one."). Finish Settings: About, open-source licenses, "Where files are saved", Send feedback (email).
  *18 Nov 2026: icon, splash, empty states, Settings' "Where your files are saved", About and open-source licenses
  done (decision 032). Send feedback is built but hidden until the owner chooses its address (QUESTIONS.md 12);
  then 5.5 is ticked.*

### Milestone 5b — The owner's tweaks (approved 27 Nov 2026)
The owner asked for six things (a WhatsApp icon, a clearer "Open", Remove pages, ideas from iLovePDF and similar
apps, colourful tool icons, more photo and PDF tools). They were researched with options and mock-ups, and the owner
approved every pick ("all your picks"). Not doing: Word/Excel/PowerPoint to PDF (PRD §4.3: needs the internet or a
library bigger than the whole app). One commit per task, in this order; each task's decision record has the reasons.
- [x] **5b.1 WhatsApp's own icon** on the Share on WhatsApp buttons, read from the phone (no WhatsApp: no button, as
  before). Decision 033.
- [x] **5b.2 See PDF.** The Done screen shows the first page with a tick (tap to open); "Open" becomes "See PDF".
  Decision 033.
- [x] **5b.3 A colour for each kind of tool** on Home (same job, same colour), a clearer Join icon, page tools
  together. Light and dark, every icon at least 3 : 1 on its circle. Decision 034.
- [x] **5b.4 Remove pages.** Its own tool: tap the pages to remove, save a new PDF without them (PRD F13).
  Decision 035.
- [x] **5b.5 Tools in the PDF viewer.** A "Tools" button in the viewer opens the tools for that PDF (PRD F10).
  Decision 036; question 14 (PDFs from WhatsApp).
- [x] **5b.6 Make photo smaller.** Pick a photo → under 10/20/50/100/200 KB → JPG in Pictures/PDF Banao/Small photos;
  Turn and Crop; Options: white paper for a signature, exact size in pixels or cm (PRD F19). Decision 037.
- [x] **5b.7 Sign a PDF.** Draw a signature once, place it on a page, save a new PDF (PRD F20). Decision 038.
- [x] **5b.8 Write on copies.** "For SBI KYC only, 27-11-2026" across every page, also in Hindi (PRD F21).
  Decision 039.
- [x] **5b.9 Add page numbers.** "1, 2, 3…" at the bottom of every page (PRD F22). Decision 040.
- [x] **5b.10 Save to My PDFs** for a PDF opened from WhatsApp or the Files app, and its tools (question 14, answered
  2 Dec 2026): a button in the viewer keeps a copy; a tool saves the copy first and opens on it. Decision 041.

**Milestone check:** each new tool works on a 50-page PDF on the low-end emulator; the Done screen with WhatsApp's
icon on a real phone with WhatsApp.

### Milestone 6 — Release on Play Store
- [ ] **6.1 Release build.** R8 + resource shrinking, PdfBox ProGuard rules, Baseline Profile, App Bundle. Test the **release** build fully. App download size < 10 MB.
- [ ] **6.2 Privacy policy.** Simple page on GitHub Pages ("We collect nothing. Files stay on your phone."). Link it in Settings.
- [ ] **6.3 Play Console setup.** Developer account, app created with package `io.github.zav.pdfbanao`, Data safety = no data collected/shared, content rating, target audience (18+ / general).
- [ ] **6.4 Store listing.** English + Hindi title, short and full description, 4–6 screenshots showing the 3-tap flow, feature graphic.
- [ ] **6.5 Testing tracks.** Internal test → closed test. New personal developer accounts may have to run a closed test with a minimum number of testers for 14 days before going to production — check the current rule in Play Console and recruit testers early (friends/family in the target age group).
- [ ] **6.6 Production launch.** Staged rollout (20% → 50% → 100%), watch Android vitals for crashes.

### After launch (v1.x backlog — pick based on reviews)
Page numbers, watermark text ("Write on copies"), signature and "Make photo smaller" moved to Milestone 5b.
- [ ] More languages (Bengali, Marathi, Telugu, Tamil, Gujarati, Kannada, Malayalam, Punjabi, Odia)
- [ ] Copy text from scanned PDFs (OCR with ML Kit — Devanagari + Latin)
- [ ] Home-screen shortcuts
