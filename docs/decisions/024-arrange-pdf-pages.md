# 024 — Arrange PDF pages

Decided in task 4.4 (15 Nov 2026).

Home's **Arrange PDF pages** tile now opens the tool (PRD F14: "Fix a PDF received from someone"). It is built on the
shared tool steps (decision 021).

## The steps
1. **Pick a PDF** (the shared pick step). Locked PDFs can't be picked, as for the other tools.
2. **Arrange PDF pages screen**: the PDF's pages as small pictures with their numbers, three or more in a row, like
   the Arrange pages screen for photos (PRD F14: "same screen design as F3"), so people learn it once. At the top:
   "Tap a page to turn, move or delete it. You can also hold a page and drag it."
   - **Tap a page** for its sheet: **Turn right**, **Move to page 2** / **Move to page 4** (as far as there are pages
     before and after) and **Delete page**. Like Arrange pages; Crop, Colours and Replace photo are left out, as they
     are about photos. The sheet stays open after a turn or a move, so a page can be turned or moved again with one
     more tap.
   - **Hold a page and drag it** to move it further. Both ways, because dragging is hard for some older users and the
     sheet needs no practice (as in Join, decision 022). The sheet says "Move to page 2" rather than Join's "Move up":
     in a grid, "up" could mean a row up. TalkBack users get "Move to page N" actions on each page.
   - **Delete page** shows "Page 3 deleted" with **Undo**, like Arrange pages. With every page deleted: "No pages left.
     Tap “Add photos” to add pages." and the big button is greyed.
   - **Add photos** (under the pages, like Join's buttons) opens Android's photo picker; each photo becomes a page at
     the end, made with the default page size, margin and quality from Settings (never a size limit), like Join.
     Then it can be moved like any page.
3. The big **Save as a new PDF** button → "Making the new PDF… Page 3 of 7" with Cancel → the **Done** screen.

**Back** with nothing changed goes back to the pick step at once. With changes, it asks first, like Arrange pages
(decision 016): "Leave without saving? The PDF stays as it was. Your changes will not be kept." **Stay** is the main
button. Turning a page all the way round, or moving it back, counts as no change.

The big button works as soon as the screen opens, even with no changes (it then makes a copy): a greyed button would
need explaining, and a copy does no harm.

## The new PDF
- A new file, named after the PDF: **"Bills_arranged.pdf"** (" (1)" if taken; a dated name if the PDF's name has
  nothing usable). The PDF itself never changes (PRD §3.6).
- The PDF is read once into a temporary file in the work folder (not memory), and **its own list of pages is put in
  the new order**; then it is saved as the new file. So each page keeps everything it has (size, pictures, links,
  form fields) and the PDF keeps its bookmarks, which still go to their pages. (Take out pages copies pages into a
  new, empty PDF instead; that loses bookmarks, which doesn't matter there.)
- A page can take its size, turn and pictures from the group of pages it is in; these are copied onto the page
  before it moves, so it keeps them.
- Page labels (like "i, ii, 1, 2…") are removed, as they would no longer match the new order.
- Turning adds to the page's own turn (a page already turned 90° and turned right once more ends at 180°).
- A PDF with only "owner" restrictions is saved without them, like the other tools.

## How
- `:core:model` `ArrangedPage` (`FromPdf(pageIndex, turn)`, `FromPhoto(photo)`): one page of the new PDF.
  Serializable, so the screen's pages are saved in `SavedStateHandle` and come back after Android closes the app.
- `:core:pdf` `PdfArranger` / `PdfBoxArranger`: photos are first made into one PDF with
  `PdfCreator.createFromImages`, and their pages copied in where they belong. Progress counts the photos' pages, then
  the PDF's pages.
- `:core:data` `ArrangePdfPages` (`WorkFolderArrangePdfPages`): the name, the photo options, `NewPdfSaver`.
- `:feature:tools` `arrange/`: `ArrangePdfViewModel` (the pages are the PDF's own until the first change),
  `ArrangePdfScreen`, `ArrangePdfParts` (page grid with Reorderable, page sheet, leave question, a Coil
  transformation that shows each page turned), `ArrangePdfPages.kt` (plain list changes, like create's `Pages.kt`;
  copied, because features can't use each other). `ToolsNavigation`: `ArrangePdfDestination(documentId)`.
- Home: `HomeButton.ArrangePages` joins `BUILT_TOOLS`.

## Tests
- JVM: `ArrangePdfViewModelTest` (15), `WorkFolderArrangePdfPagesTest` (5), `ArrangedPageTest` (5),
  `HomeViewModelTest` (+1: the tile opens the tool).
- Instrumented on the emulator (`Pixel_6_Pro_API_33`, Gradle stopped, `am instrument`): `PdfArrangerTest` (8, real
  PDFs: new order and pages left out, turns added to the page's own, photos where they are put, a page keeping what
  it takes from its group, bookmarks, the PDF unchanged, wrong pages, locked) and `ArrangePdfScreenTest` (9), with
  `PdfSplitterTest`, `PdfJoinerTest`, `ToolScreenTest` and `TakeOutPagesScreenTest` (38 in all).
- By hand on the emulator: Home → Arrange PDF pages → a 6-page PDF → page 2 (a sideways book photo): Turn right,
  Move to page 1 (the sheet stayed open as "Page 1") → deleted page 6 ("Page 6 deleted · Undo") → dragged page 4 to
  page 2 → Back asked "Leave without saving?" → Stay → Save as a new PDF → Done "Viewer test_joined_arranged.pdf, 5
  pages" → Open: the pages in that order, the book page upright. Then a 1-page PDF → Add photos (1) → turned the
  photo and moved it to page 1 → saved: "…_arranged.pdf, 2 pages", the photo first and turned. The screen and the
  page sheet also look right at 200% font size.
- **Not checked by hand yet:** Cancel while saving, the pages coming back after Android closes the app, the Hindi
  screen (only in previews), TalkBack's move actions, Android 8–9, the phone.

## Found in passing (fixed after this task)
PdfBox's `importPage` doesn't copy the fonts and pictures a page takes from its group of pages (it only logs a
warning). Take out pages (`PdfBoxSplitter`, task 4.3) uses it, so for some PDFs the new pages lost their text or
pictures. Arrange doesn't have this problem (it keeps the PDF's own pages). Fixed in a commit of its own after this
task: the splitter now gives the copy those fonts and pictures, and `PdfSplitterTest` checks it (the test failed
before the fix). The test PDF with such a group is made by `putFirstPageInAGroup` (core/pdf androidTest), shared
with `PdfArrangerTest`.
