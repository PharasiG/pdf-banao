# 022 — Join PDFs

Decided in task 4.2 (15 Nov 2026).

The first tool built on the shared steps (decision 021). Home's **Join PDFs** tile now opens it (the other tools'
tiles still say "Coming soon").

## The steps
1. **Pick the PDFs** (the shared pick step): "Pick the PDFs — Tap at least 2 PDFs, then tap Next." Ticked PDFs keep the
   order they were tapped in. "Pick from your phone" adds any PDF on the phone.
2. **Join PDFs screen**: at the top "The joined PDF will have 7 pages." Then the PDFs (and photos) in order, each with
   its first page, name, pages and size.
   - **Changing the order**: tap a PDF for a small menu with **Move up**, **Move down** and **Remove**; or hold it and
     drag it (like Arrange pages). Both, because dragging is hard for some older users and the menu needs no
     practice.
   - **Add PDFs** opens the pick step again ("Tap at least 1 PDF, then tap Add"); the PDFs go at the end.
   - **Add photos** opens Android's photo picker; each photo becomes one page, at the end (PRD F12).
   - With fewer than 2 things: "Add at least 2 PDFs or photos." and the big button is greyed.
3. The big **Join PDFs** button → "Joining your PDFs… Page 3 of 7" with Cancel → the **Done** screen.

Back from the Join screen goes to the pick step (the ticks are still there), and Back again to Home. Nothing is asked
before leaving: nothing is lost that can't be picked again in a few taps.

## The new PDF
- Named after the first PDF: **"Bills_joined.pdf"** (like PRD F11's `name_small.pdf`; " (1)" if taken). Only photos:
  the usual dated name. It can be renamed in My PDFs.
- A new file in `Documents/PDF Banao`; the PDFs that were joined don't change (PRD §3.6).
- Photos get the default page size, margin and quality from Settings (never a size limit), like Photos to PDF.
- Locked PDFs can't be picked (decision 021), so nothing asks for passwords halfway.

## How
- `:core:pdf` `PdfJoiner` / `PdfBoxJoiner`: PdfBox's `PDFMergerUtility.appendDocument`, one PDF at a time. Each PDF
  is read into a temporary file in the work folder (`MemoryUsageSetting.setupTempFileOnly`), not memory, and all stay
  open until the joined PDF is saved (PdfBox needs that). Photos next to each other are first made into one PDF with
  `PdfCreator.createFromImages`. Progress counts pages; a PDF with only "owner" restrictions is joined without them.
- `:core:data` `JoinPdfs` (`WorkFolderJoinPdfs`): the parts in order, the name, `NewPdfSaver`.
- `:feature:tools` `join/JoinViewModel` (the list is saved in `SavedStateHandle`, so it comes back after Android closes
  the app), `JoinScreen`, `JoinParts`; `navigation/ToolsNavigation` (`toolScreens`, `navigateToTool`,
  `JoinDestination(documentIds)`; "Add PDFs" hands the picked ids back through Join's own saved state).
- Home: `BUILT_TOOLS` lists the tools whose tiles open them; `onToolOpen(HomeButton)` → the app maps it to a `PdfTool`.

## Tests
- JVM: `WorkFolderJoinPdfsTest` (5), `JoinViewModelTest` (7), `PickPdfsViewModelTest` (+1: adding needs 1 PDF),
  `HomeViewModelTest` (+1: the Join tile opens the tool).
- Instrumented on the emulator: `PdfJoinerTest` (5, real PDFs: order, photos in the middle, locked, not a PDF, missing),
  `JoinScreenTest` (5), with `PickPdfsScreenTest` and `ToolScreenTest` (16 in all).
- By hand on the emulator: Home → Join PDFs → ticked 2 PDFs → Next → Move up → Add photos (1) → "6 pages" → Join PDFs
  → Done "Viewer test_joined.pdf, 6 pages" → Open: the pages in the chosen order, the photo last.
- **Not checked by hand yet:** "Add PDFs", dragging, Cancel while joining, the phone.
