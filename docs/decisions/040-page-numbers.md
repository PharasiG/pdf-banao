# 040 — Add page numbers (task 5b.9)

Decided on 2 Dec 2026. The owner approved "Add page numbers" ("all your picks"): offices and courts ask for numbered
pages, and joined PDFs have none.

## The steps
1. Home → **Add page numbers** (पेज नंबर जोड़ें), or the viewer's Tools → the shared pick step (locked PDFs refused).
2. "Numbers 1, 2, 3… go at the bottom of every page.", page 1 with its "1" where it will go, and **Where?**: **Bottom,
   in the middle** (the start) or **Bottom, on the right**.
3. **Add page numbers** → "Adding page numbers…" → the Done screen with "Report_numbered.pdf". The PDF itself never
   changes.

Why:
- One choice only, where the number goes, as the research proposed: the middle is how most documents are numbered,
  the right how many offices number them. No "start at", no "Page 1 of 12", no top: rarely needed, and each is one more
  thing to understand.
- **Real text**, not a picture: sharp at any zoom, a few bytes per page, and a PDF reader can find "12". Digits need no
  Hindi letters, so PdfBox's standard Helvetica (not put into the file) is enough.
- Small and black, like a printed page number: 1.3% of the page's height (11 points on A4), 8 to 14 points on very small
  or big pages, about 1 cm from the bottom (3.5% of the height). On a sideways page it is at the bottom **as the page
  shows**, the right way up.
- The preview's "1" is drawn bigger than on the PDF, so it can be seen on the small picture.

## How
- `PdfStamper.numberPages` (`:core:pdf`), next to the pictures of Sign and Write on copies; the page-turn arithmetic is
  now one small helper (`SeenPage`) that both use.
- `:core:model` `PageNumberPlace`; `:core:data` `AddPageNumbers` / `StamperAddPageNumbers` ("…_numbered", saved by
  `NewPdfSaver`); `:feature:tools` `numbers/PageNumbersViewModel` (the place in `SavedStateHandle`) and
  `PageNumbersScreen`.
- `PdfTool.PageNumbers`, `PageNumbersDestination`, `HomeButton.PageNumbers`, `ToolLook.PageNumbers` (the WriteOn slate
  colour, icon `format_list_numbered`); the viewer's Tools list has 10 tools for a PDF without a password. The three
  page-writing tools' navigation is in `pageWritingScreens` (detekt's function length).

## Accessibility checks made steadier
- The previews of Write on copies and Add page numbers are one picture for TalkBack ("Page 1, as it will be"): the
  words drawn on them are part of the page, not text to read, and the contrast check had flagged the see-through words
  (`clearAndSetSemantics`).
- On the slower emulator (1.5 GB, the PC was short of memory), checks of bottom sheets measured the sheet before its
  window was on the screen (1.3 : 1). The viewer's two Tools checks and Take out pages' "ways" check now wait for the
  sheet to settle, also in real time, since the check takes a picture of the real screen. All pass now.

## Tests
- Instrumented: `PdfStamperTest` (+2: each page's number at the bottom middle and nowhere else, and as text; on the
  right, and on a sideways page at the bottom as it shows), `PageNumbersScreenTest`, `ToolsAccessibilityTest` (+1),
  `HomeScreenTest`, the viewer's tests (18/18).
- JVM: `PageNumbersViewModelTest` (3), `HomeViewModelTest`, `ViewerViewModelTest`.
- `ToolsAccessibilityTest` keeps only its 2 older failures on this small screen (decision 033's follow-up).
- By hand on `Low_end_2GB_API_31`: Home → Add page numbers → the 47-page scanned PDF (37 MB) → Bottom, on the right →
  about 13 s (debug build) → Done "…_numbered.pdf, 47 pages" → page 47 in the viewer shows "47" at the bottom right.
