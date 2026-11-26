# 035 — Remove pages (task 5b.4)

Decided on 27 Nov 2026. The owner: "take out pages is a great option, also add a remove pages option", and approved
the researched pick (its own tile).

## Decision
**Remove pages** ("पेज हटाएँ") is its own tool on Home, next to Take out pages, with a red bin icon (the "Remove"
colour, decision 034).
1. **Pick a PDF** (the shared pick step, decision 021; locked PDFs are refused like in the other page tools).
2. **Remove pages screen**: "Tap the pages you want to remove. A new PDF is saved without them." and the pages as
   small pictures (the same grid as Take out pages). A tapped page **fades, gets a red border and a red cross**; tap
   again to keep it. The big button says what it will do: "Save PDF without 2 pages" (greyed "Save new PDF" until a
   page is tapped).
3. Progress ("Removing pages…", Cancel) → the Done screen with the new PDF.

- **Every page can't be removed**: when every page is tapped, the help text turns red: "A PDF needs at least one
  page. Tap a page again to keep it." and the button is greyed.
- **A new file**, named after the PDF: "Bills_pages_removed.pdf". The PDF itself never changes (PRD §3.6, CLAUDE.md).
- TalkBack reads each page as "Page 3, Will be removed" or "Page 3, Will be kept", instead of "ticked", which would be
  unclear here.

Why:
- The name says the job. Smallpdf and iLovePDF both have "Delete pages" as its own tool; "Remove" is the word the app
  already uses for taking something away ("Remove password"), and PRD §7 now lists it.
- People think "this page is wrong, get rid of it" more often than "keep these pages". Take out pages asks for the
  pages to keep; asking the opposite in the same tool would need a switch, one more thing to understand.
- It costs little: the page grid and tile are Take out pages', and the saving is Arrange PDF pages' (`PdfArranger`),
  given only the pages that stay, so the new PDF keeps everything those pages have, bookmarks and links too
  (decision 024).
- Other options we looked at: a switch inside Take out pages ("keep these / remove these": two meanings for one tap);
  only Arrange PDF pages, which can already delete pages (hard to find, and it is a busier screen for one job).

## How
- `:core:data` `RemovePages` / `ArrangerRemovePages`: checks there is a page to remove and one to keep, then calls
  `WorkFolderArrangePdfPages.arrange(document, keptPages, "_pages_removed", onProgress)` (the arrange step now takes
  the name ending; "Arrange PDF pages" still uses "_arranged").
- `:feature:tools` `removepages/RemovePagesViewModel` (tapped pages saved in `SavedStateHandle`) and
  `RemovePagesScreen`; `PageTile` got a `ChosenLook` (`Ticked` for Take out pages and PDF to photos, `Removed` here).
- `PdfTool.RemovePages`, `RemovePagesDestination`, `HomeButton.RemovePages`, `ToolLook.RemovePages` (`ic_delete`).
  The page tools' navigation moved into `pageToolScreens` (detekt's function length).

## Tests
- JVM: `WorkFolderArrangePdfPagesTest` (+2: the pages that stay, in order, and the name; nothing to remove, every
  page, or a page not in the PDF is refused), `RemovePagesViewModelTest` (5), `HomeViewModelTest` (the tile opens the
  tool).
- Instrumented: `RemovePagesScreenTest` (4: hint and greyed button, a tap, "Will be removed"/"Will be kept" and the
  count on the button, every page tapped), `ToolsAccessibilityTest` (+2, light/dark/200%), `HomeScreenTest` (the new
  tile in its place), `TakeOutPagesScreenTest` and `PdfToPhotosScreenTest` (the shared tile).
- Results (27 Nov 2026, `Low_end_2GB_API_31`): all the new tests pass. `ToolsAccessibilityTest` still has the 2 older
  failures on this small screen (decision 033's follow-up).
- By hand on the same emulator: a 2-page PDF, page 2 tapped → "Save PDF without 1 page" → Done
  "…_pages_removed.pdf, 1 page". A 50-page scanned PDF (39 MB), pages 1, 2 and 50 tapped → 47 pages, 37 MB, in about
  6 s (debug build), app memory ~135 MB, no problem.
