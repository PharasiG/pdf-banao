# 036 — Tools in the PDF viewer (task 5b.5)

Decided on 27 Nov 2026. In the research on iLovePDF and similar apps (idea "Do more with this PDF"), the owner approved
a **Tools** button in the viewer. PRD F10 always had it ("a Tools button for quick actions on this file") and PRD F7 a
small tools menu for PDFs shared into the app; decisions 019 and 020 left both for after the tools were built, and
they never were.

## Decision
- The viewer's top bar has **Tools** (a tools picture and the word, like "Options" on the tool screens), between the
  name and Share. It shows once the PDF is open, for a PDF that is in My PDFs.
- It opens **"Tools for this PDF"**: a sheet with one big row per tool, with the same coloured icon as on Home
  (decision 034) and the tool's name, in Home's order: Make PDF smaller, Join PDFs, Arrange PDF pages, Take out pages,
  Remove pages, PDF to photos, Lock with password. A locked PDF offers only **Remove password** (the other tools need a
  PDF without a password, as in their pick step).
- A tap opens that tool **straight on this PDF**, without the "pick your PDF" step. Back returns to the viewer; the
  tool ends on the Done screen as usual. Join starts with this PDF and says "Add at least 2 PDFs or photos" with its
  "Add PDFs" button.

Why:
- People look at a PDF first, then decide what to do with it ("too big for the form", "page 3 shouldn't be there").
  iLovePDF lets you go on to another tool with the same file. Now the viewer is where that happens, without crowding
  the Done screen.
- The same pictures and colours as Home, so nothing new to learn.
- It also covers PRD F7's menu for PDFs shared into the app, when the PDF can be kept (below).

### A PDF from WhatsApp that can't be kept
The tools work on PDFs in My PDFs (by their id). A PDF opened from WhatsApp or the Files app usually can't be kept
there: those apps let PDF Banao read it only while it is open, and the owner chose not to keep a copy (question 6).
So for such a PDF the Tools button **doesn't show** for now. Question 14 asks the owner about it; until then people
can still reach the tools from Home → the tool → "Pick from your phone".

**Changed on 2 Dec 2026 (question 14, decision 041):** such a PDF now has the Tools button too, and "Save to My PDFs"
at the bottom. A tool first saves a copy in My PDFs and opens on the copy. `toolsFor` now takes `isLocked`, and a tap
on a tool always goes through the ViewModel (`ViewerUiState.toolToOpen`).

## How
- `ViewerViewModel` follows the PDF in My PDFs (`ViewerUiState.document`): found by its address, or, for a PDF from
  another app, by the id `addOpened` kept it under (the same file may already be in the list with another address,
  decision 020). `ViewerUiState.tools` is empty without it, or before the PDF is open.
- Events `ToolsClick`, `ToolsDismiss`, `ToolClick(tool)`; `ViewerRoute` opens the tool through
  `onToolOpen(tool, documentId)` (once: a second quick tap does nothing while another screen opens).
- `ViewerTools.kt`: `toolsFor(document)`, `ToolsButton`, `ToolsSheet` (scrolls on a small phone with big text).
- `:feature:tools` `NavController.navigateToTool(tool, documentId)` opens a tool's own screen with one PDF (the pick
  step's `goOnWith` uses the same `openTool`). `:app` maps `ToolLook` to `PdfTool`.
- Strings: "Tools for this PDF" (new); the button reuses "Tools".

## Tests
- JVM: `ViewerViewModelTest` (+5: a PDF in My PDFs offers its 7 tools; a locked one only Remove password, and only once
  open; a PDF that isn't in My PDFs offers none and the list doesn't open; a PDF from another app kept under another
  address still offers them; the list opens, closes, and closes when a tool is tapped).
- Instrumented: `ViewerScreenTest` (+3: the button with a PDF in My PDFs, none without, the list and a tap on a
  tool), `ViewerAccessibilityTest` (+2: the list, and a locked PDF's list; light/dark/200%).
- Results (27 Nov 2026, `Low_end_2GB_API_31`): all 18 viewer device tests pass.
- By hand on the same emulator: My PDFs → a 47-page PDF → Tools → the 7 tools with their colours → Make PDF smaller
  opened on that PDF ("47 pages · 37 MB") → Back → the viewer, list closed.
