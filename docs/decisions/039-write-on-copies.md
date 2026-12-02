# 039 — Write on copies (task 5b.8)

Decided on 2 Dec 2026. The owner approved "Write on copies" ("all your picks"): Indians are told to write "For SBI KYC
only" and the date across a photocopy of their Aadhaar or PAN card before giving it away, so it can't be misused. On a
PDF, today, they can't.

## The steps
1. Home → **Write on copies** (कॉपी पर लिखें), or the viewer's Tools → the shared pick step (locked PDFs refused).
2. "Write a line across every page, like on a photocopy, so the copy can't be used for anything else."
   - **What to write**, an empty box with "For example: For SBI KYC only" in grey (up to 60 letters, two lines).
   - **Add today's date (02-12-2026)**, on at the start: the words become "For SBI KYC only · 02-12-2026".
   - **Page 1, as it will be**: the page with the words across it, slanted, see-through.
3. **Write on every page** (greyed until there are words) → "Writing on your PDF…" → the Done screen with
   "Aadhaar_copy.pdf". The PDF itself never changes.

## How the words look
- Bold, dark grey (`#262626`), **slanted up 30°** like a line written across a photocopy, across the middle of every
  page (85% of it), **45% strong**, so the page under it can still be read. A first try at 35% was too faint on a busy
  page; 45% still lets every word of the page show.
- Long words wrap onto a second line (about 24 letters a line), so they stay big.
- The date is in numbers only (`dd-MM-yyyy`), the way Indian forms write it, the same in every language.
- **Hindi works**: Android draws the words (`CopyMarkDrawing` in `:core:image`, `StaticLayout`), which joins Devanagari
  letters correctly; PdfBox can't. The drawing is put on the pages as a picture by the same `PdfStamper` as Sign
  (decision 038), one picture shared by every page, with the see-through set in the PDF.
- The preview is drawn by the screen with the same colour, slant and strength, so it looks like the result.
- Not now: a choice of colour, size or place (one more thing to understand; the defaults fit the job).

## How
- `:core:image` `CopyMarkDrawing`; `:core:data` `WriteOnCopies` / `StamperWriteOnCopies` (named "…_copy", saved by
  `NewPdfSaver`); `:feature:tools` `copies/WriteOnCopiesViewModel` (the words and the switch in `SavedStateHandle`,
  today from the app's `Clock`) and `WriteOnCopiesScreen`.
- `PdfTool.WriteOnCopies`, `WriteOnCopiesDestination`, `HomeButton.WriteOnCopies`, `ToolLook.WriteOnCopies` (the WriteOn
  slate colour, icon `stylus_note`: a pen writing); the viewer's Tools list now has 9 tools for a PDF without a
  password. The Hilt bindings of the tools that write on pages are in their own `PageWritingBindings` (detekt's limit
  of functions per interface).

## Tests
- Instrumented: `CopyMarkDrawingTest` (3: slanted ink on a clear background, Hindi, long words wrap),
  `StamperWriteOnCopiesTest` (every page, 45%, the middle, one picture, the name), `WriteOnCopiesScreenTest` (2),
  `ToolsAccessibilityTest` (+1, with Hindi words), `HomeScreenTest`, the viewer's tests.
- JVM: `WriteOnCopiesViewModelTest` (5: empty with the date on, the date added or not, 60 letters at most, start,
  blank words do nothing), `HomeViewModelTest`, `ViewerViewModelTest`.
- Results (2 Dec 2026, `Low_end_2GB_API_31` with 1.5 GB, as the PC was short of memory): all pass. Two older sheet
  checks (`takeOutPagesWays`, the viewer's `toolsOfALockedPdf`) failed once while the emulator was busy and passed when
  run again (3 of 3): a bottom sheet still sliding in when the contrast is measured.
- By hand: Home → Write on copies → a PDF → "For SBI KYC only" typed → the preview showed "For SBI KYC only ·
  02-12-2026" slanted across page 1 → Write on every page → Done "…_copy.pdf" → in the viewer the same words, in the
  same place, over the page.
