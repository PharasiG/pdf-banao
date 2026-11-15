# 023 — Take out pages

Decided in task 4.3 (15 Nov 2026).

Home's **Take out pages** tile now opens the tool (PRD F13, "Split / Extract" in PRD §7's words: "Take out pages").

## The steps
1. **Pick a PDF** (the shared pick step, decision 021).
2. **Take out pages screen**: the PDF's pages as small pictures, three or more in a row, each with "Page 3" under it.
   - The way it starts, and the most common need ("send only the needed pages"): **tap the pages you want** ("Tap the
     pages you want in the new PDF."). A tapped page gets a thick border and a tick; tap again to untick. The big
     button says what it will do: "Save 3 pages as a new PDF" (greyed, "Save pages as a new PDF", until a page is
     tapped). The new PDF has the pages in page order.
   - **Options** (top right, like Arrange pages) has the PRD's two other ways, kept out of the main screen because
     they are needed less: **Each page as its own PDF** ("Make 7 PDFs"), and **One PDF for every few pages** with "Pages
     in each PDF: − 2 +" (2 up to one less than the PDF; the last PDF may have fewer). Ways that make no sense are left
     out: a 1-page PDF has no Options, a 2-page PDF no "every few pages".
3. Progress ("Taking out pages… Page 3 of 7", Cancel) → the end screen.

## Several new PDFs: the "PDFs saved" screen
"Each page" and "every few pages" make several PDFs, and the Done screen (decision 008) shows one. So several PDFs end
on a **"PDFs saved"** screen in the same style: a big tick, "Your 7 PDFs are saved", "Saved in Documents › PDF Banao",
a big **Share all** button (Android's share menu with every PDF, which includes WhatsApp), **Done** (to Home; Back does
the same), and the new PDFs (a tap opens one in the viewer). One new PDF still ends on the usual Done screen.

## The new PDFs
- New files; the PDF itself doesn't change (PRD §3.6). Named after it: "Bills_pages.pdf" (tapped pages;
  "Bills_page_3.pdf" when only one), "Bills_page_1.pdf"… (each page), "Bills_part_1.pdf"… (every few pages).
- Each page keeps its size, turn, fonts, pictures and links (PdfBox `importPage`). Some PDFs give a whole group of
  pages one set of fonts and pictures; `importPage` doesn't copy those (it only logs a warning), so the splitter
  gives them to the copy itself. Without that, such pages came out with their text or pictures missing (found and
  fixed after task 4.4, see decision 024).

## How
- `:core:pdf` `PdfSplitter` / `PdfBoxSplitter`: the PDF is read once (into a temporary file, not memory) and each part
  is written to its own file in the work folder; progress counts pages.
- `:core:data` `TakeOutPages` (`PagesToTakeOut`: `Chosen`, `EachPage`, `EveryFew`, and `parts(pageCount)`), and
  `NewPdfSaver.makeAndSaveSeveral` for work that makes several PDFs at once.
- `:feature:tools`: `ToolJobFlow.startSeveral` and `ToolJobState.savedPdfs` (a list; one tool PDF is a list of one);
  `takeout/TakeOutPagesViewModel` (the choices are saved in `SavedStateHandle`), `TakeOutPagesScreen`,
  `TakeOutParts` (page grid, the ways sheet); `saved/SavedPdfsScreen`; `ToolsNavigation` sends one PDF to Done and
  several to "PDFs saved". `ToolScreen` got an `actions` slot for "Options".
- `PdfThumbnail` got a `pageIndex`, so any page can be shown small (the image loader keys it too).

## Tests
- JVM: `WorkFolderTakeOutPagesTest` (7: tapped pages in page order, one page's name, each page, every few pages, no
  pages, progress, pages the PDF doesn't have), `TakeOutPagesViewModelTest` (8), `ToolJobFlowTest` and
  `JoinViewModelTest` (now with a list of saved PDFs), `HomeViewModelTest` (the tile opens the tool).
- Instrumented on the emulator: `PdfSplitterTest` (6, a real 4-page PDF of different page sizes: tapped pages in the
  order given, parts, a page keeping the size, turn and font it takes from its group, the PDF unchanged, a page not in
  it, locked), `TakeOutPagesScreenTest` (7),
  `SavedPdfsScreenTest` (1), with `PdfJoinerTest`, `JoinScreenTest` and `ToolScreenTest` (27 in all).
- By hand on the emulator: Home → Take out pages → a 6-page PDF → the 6 page pictures → tapped pages 1 and 3 → "Save
  2 pages as a new PDF" → Done "Viewer test_joined_pages.pdf, 2 pages". Then that 2-page PDF → Options (only 2 ways:
  no "every few pages" for 2 pages) → Each page → "Make 2 PDFs" → "Your 2 PDFs are saved" with both → Done → Home.
- **Not checked by hand yet:** "every few pages", Share all, Cancel, the phone.
