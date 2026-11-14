# 017 — My PDFs list

Decided in task 3.1 (14 Nov 2026).

The **My PDFs** card on Home now opens the list of PDFs the app made (PRD F9), and Home's **Recent PDFs** shows the
three newest. Each PDF is one row: a small picture of its first page, its name, pages and size, and the date it was
made. Tapping a row opens the PDF in another app for now (like the Done screen's Open); the app's own viewer comes in
task 3.3, and the per-file menu and multi-select in task 3.2.

## Kept simple (the 55–60-year-old yardstick)
- The search box is always there at the top ("Search by name"), not hidden behind an icon: easier to find. It
  doesn't open the keyboard by itself. Search ignores capitals and works with Hindi names.
- The order is one small button under it ("Newest first ▾") with three choices: **Newest first** (the default),
  **By name (A to Z)**, **Biggest first** (PRD F9: date, name, size). The search and the order only show when there
  is at least one PDF.
- With no PDFs: "No PDFs yet. The PDFs you make will show here." With a search that finds nothing: "No PDF has “xyz”
  in its name."

## Files deleted or renamed outside the app
Each time My PDFs or Home shows (also when coming back from another app), `DocumentRepository.refresh()` checks every
PDF in the list against the phone (ARCHITECTURE §5): a file that is gone, or that the app may no longer open, leaves
the list quietly; a name or size changed outside the app (for example in the Files app) is taken over. The check opens
each file (`PdfFiles`, through Android's content addresses): on Android 8 and 9 the app's own file provider still
answers questions about a deleted file, so asking alone would not notice. It runs on the IO threads, outside
`JobRunner`: it is a few quick look-ups, not heavy work, and must not wait behind a long PDF job.

## First-page pictures
- `PdfRendererService` in `:core:pdf` (ARCHITECTURE §3) with Android's own `PdfRenderer`: nothing added to the app's
  size. It draws a page only as wide as asked, on white like paper; task 3.3's viewer will use it too.
- Screens ask the image loader (Coil) for a `PdfThumbnail(uri, size)`, like a photo. The app's image loader
  (`PdfBanaoApp` as `SingletonImageLoader.Factory`) has a fetcher that draws the first page at the size shown (about
  150 pixels here, never more than 1080) and keeps it in memory, so scrolling doesn't draw it again. The file's size is
  part of the picture's name, so a changed file gets a new picture.
- While a picture is drawn, and for a PDF that can't be drawn (damaged), a PDF icon shows; a locked PDF shows a lock
  (locked PDFs come with task 4.x).
- The row (`PdfDocumentRow`) and the date format (`formatDate`, in the app's language) are in `:core:ui`, shared by
  Home and My PDFs.

## Tests
- JVM: `LibraryViewModelTest` (7), `SearchAndSortTest` (4), `HomeViewModelTest` (+5: the three newest, following the
  list, checking the phone each time Home shows, My PDFs opens, no app to open PDFs).
- Instrumented on the `Pixel_6_Pro_API_33` emulator (the owner's phone wasn't connected; Gradle stopped and the tests
  run with `am instrument` to keep memory free): `AndroidPdfRendererServiceTest` (4: page count, size and shape, the
  right page, a missing PDF), `RoomDocumentRepositoryTest` (+3: deleted files leave, renamed files are taken over,
  unchanged stay), `ContentResolverPdfFilesTest` (3, with real files in `Documents/PDF Banao`), `LibraryScreenTest`
  (6), `HomeScreenTest` (+2), and `:app` (9).
- By hand on the emulator: made "Bijli bill" (2 pages) and "Aadhaar" (1 page): both showed on Home and in My PDFs with
  their first pages; searching "bill" kept only Bijli bill; deleting Aadhaar.pdf outside the app, then coming back,
  took it out of the list.
- **Not checked yet:** on the owner's phone, and on Android 8–9 (where deleted files are found by opening them).
