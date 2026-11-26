# 025 — Make PDF smaller

Decided in task 4.5 (15 Nov 2026).

Home's **Make PDF smaller** tile now opens the tool (PRD F11: "Govt/exam/job portals have size limits"). It is built
on the shared tool steps (decision 021).

## The steps
1. **Pick a PDF** (the shared pick step). Locked PDFs can't be picked, as for the other tools.
2. **Make PDF smaller screen**: the PDF's first page, name and "7 pages · 4.2 MB" at the top, then one list of
   choices with round buttons (one tap chooses):
   - **How much smaller?** **Less smaller** ("Best quality. Good for printing."), **Medium** ("Good quality. Good for
     WhatsApp and email.") and **Much smaller** ("Smallest file. Photos look less sharp.").
   - **Or make it fit under a size** ("For forms and websites that ask for a size, like “under 200 KB”."):
     **Under 100 kB**, **Under 200 kB**, **Under 500 kB**, **Under 1 MB** and **Other size**. Other size opens a box
     (ready to type in) with **kB** / **MB** next to it, because portals say both "under 300 KB" and "max 2 MB". It
     takes a number like 300 or 1.5 (also "1,5", and Hindi digits). While the box is empty, the big button is greyed
     and the box says "Type the size, like 300." The keyboard opens by itself only while the box is empty.
   - **Medium is chosen at first** (PRD F11 doesn't say): clearly smaller, still good to read and print. The owner
     kept it (question 7, 27 Nov 2026), rather than "Under 200 kB" or remembering the last choice.
   - A size the PDF is already under (a 150 kB PDF and "Under 200 kB") says "This PDF is already under 200 kB. You
     can use it as it is." right under it, and the big button is greyed: there is nothing to do.
3. The big **Make PDF smaller** button → "Making your PDF smaller… Page 3 of 7" with Cancel. With a size: "Making it
   fit under 200 kB", and "(try 2)" from the second try on (like Photos to PDF, decision 011). A level's second try
   says "Trying a stronger way (try 2)".
4. The **Done** screen, with one more line under "7 pages · 380 kB": **"Before: 4.2 MB → After: 380 kB"** (PRD F11).
   If the pages were turned into pictures and had text: "Text in this PDF may not be selectable after making it this
   small." (PRD F11).

Back goes to the pick step at once; nothing is asked, as nothing is lost.

## The new PDF
- A new file named after the PDF: **"Bills_small.pdf"** (PRD F11; " (1)" if taken; a dated name if the PDF's name has
  nothing usable). The PDF itself never changes (PRD §3.6), checked by a test.
- If it can't be made at least **5% smaller**, nothing is saved, and the user is told: "This PDF can’t be made smaller
  this way. Try “Much smaller”." (after Less smaller or Medium) or "This PDF is already as small as it can be. You can
  use it as it is." (when even Much smaller didn't help). A copy that is hardly smaller would only fill My PDFs.
- If a size can't be reached: "Could not reach 200 kB. Smallest possible: 260 kB. Choose a bigger size." (PRD F4's
  message, with what to do next for this tool), and nothing is saved.

## How it is made smaller (docs/ARCHITECTURE.md "Making an existing PDF smaller")
**The normal way** (`PictureShrinker`, `PdfBoxShrinker.shrinkPictures` in `:core:pdf`): the PDF is read into a
temporary file (temp-file memory) and, page by page, each picture is read only as big as its page needs at the
chosen DPI (as if it filled the page; a smaller picture keeps a few more pixels than needed, which is safe), saved
again as a JPEG of the chosen quality, and put back **in its place**: every page that shows it still does, and a
picture used on 10 pages is done once. Its memory is freed before the next picture. Text, drawings, links and
bookmarks stay as they are. Drawings that a PDF maker left uncompressed are compressed too (only instructions;
nothing on the page changes).
- A picture is changed only if its new JPEG is at most 90% of the old one, and only if this phone can read it well:
  JPEG photos, and plain grey or colour pictures with 8 bits per colour (PNG-like, read row by row and averaged into
  the smaller size, so only the small picture is in memory). Left as they are: pictures under 10 KB (logos),
  black-and-white scans (1 bit, CCITT, JBIG2), JPEG 2000, printing-ink colours (CMYK), colour lists (indexed),
  see-through colour keys and pictures with a "Decode" or "Matte". PdfBox-Android can't read most of these well
  (it turns CMYK into RGB, has no JPEG 2000 or JBIG2), and a JPEG would get them wrong.
- See-through pictures (with a soft mask) keep their mask; only the colours become a JPEG.

**The strong way** (`PdfBoxShrinker.redrawPages`): each page is drawn by Android's `PdfRenderer` at the chosen DPI,
on white, one page at a time, saved as a JPEG and put on a new page of the same size. Much smaller for some PDFs
(PDFs with pictures the normal way can't read, or with heavy drawings or fonts), but text becomes part of a picture:
it can't be selected or searched, and links and bookmarks are gone. Very big pages (posters) are drawn with at most
8.8 million pixels (A4 at 300 DPI).

**When each is used** (`WorkFolderMakePdfSmaller`, `:core:data`):

| Choice | Normal way | Strong way |
|---|---|---|
| Less smaller | 200 DPI, JPEG 75 (Medium's for new PDFs) | only if the PDF has no text |
| Medium | 150 DPI, JPEG 60 (Small file's) | only if the PDF has no text |
| Much smaller | 100 DPI, JPEG 40 (for reading on a phone) | if the normal way isn't 5% smaller |
| Under a size | best step that fits, from 300 DPI/JPEG 85 down to 72/30 (decision 011's list) | if even 72/30 is too big: best of 150/60 … 72/30 |

- **Less smaller and Medium never turn text into pictures**: people who choose quality expect the text to stay.
  A PDF without text (a scan) loses nothing by being redrawn, so it may be redrawn at any level, without the note.
- **Under a size**: the size is what the user needs (an upload form), so the strong way is tried when the normal way
  can't reach it, and the note says so on the Done screen.
- **Tries**: like decision 011, each try is a whole new PDF, and only the best fitting try is kept on the phone. The
  normal way's search starts at the best quality (at most 5 tries). A PDF without pictures the normal way can change
  comes out the same at every step, so it is made once. The strong way's search **tries the smallest step first**
  (`findBestFit(lastFirst = true)`): it only runs when the normal way's smallest was too big, so its best steps
  would most likely be too big too, and a size that can't be reached is known after one try (at most 4 tries).
  So at most 9 tries in all, usually 1–5.
- "Before" is the PDF's real size, counted while it is read.

## How
- `:core:model` `SmallerChoice` (`Level(SmallerLevel)` / `UnderSize(targetBytes)`), `SmallerLevel`;
  `AppError.NotMadeSmaller(canTryMuchSmaller)`; `AppError.TargetSizeNotReached.fromPhotos` (false: this tool's
  message).
- `:core:pdf` `PdfShrinker` / `PdfBoxShrinker` (both ways, `ShrinkReport`: size, pages, pictures it can change, has
  text), `PictureShrinker` (the pictures), `PictureSizes.kt` (how many pixels a picture or redrawn page needs).
- `:core:data` `MakePdfSmaller` / `WorkFolderMakePdfSmaller` (`SmallerPdf`: the new PDF, the size before, whether text
  became pictures), `findBestFit(lastFirst)`, `NotMadeSmallerException`.
- `:feature:tools` `smaller/`: `MakeSmallerViewModel` (`SmallerOption`, `SizeUnit`; the choice is saved in
  `SavedStateHandle`), `MakeSmallerScreen`, `MakeSmallerParts`. `ToolScreen` has a `workingDetail` line.
  `ToolsNavigation`: `MakeSmallerDestination(documentId)`, `toolScreens(onSmallerPdfSave)`.
- `:feature:create`: `DoneDestination(documentId, sizeBeforeBytes, textBecamePictures)`, `MadeSmaller` in the Done
  screen's state. Home: `HomeButton.MakeSmaller` joins `BUILT_TOOLS`.

## Tests
- JVM: `WorkFolderMakePdfSmallerTest` (13), `TargetSizeSearchTest` (+3, lastFirst), `AppErrorsTest` (+2),
  `PictureSizesTest` (7), `MakeSmallerViewModelTest` (9), `DoneViewModelTest` (+1), `HomeViewModelTest` (+1).
- Instrumented: `PdfShrinkerTest` (12, real PDFs with photos and text: a JPEG photo becomes a smaller JPEG that fits
  the page and the text stays, a PNG-like photo, a grey picture stays grey and the right way round, a picture on 3
  pages done once and still shared, a see-through picture keeps its mask, small pictures stay, uncompressed
  drawings compressed, redrawn pages the same size with one picture each and no text, progress, the PDF unchanged,
  locked, not a PDF), `MakeSmallerScreenTest` (7), `DoneScreenTest` (+3).
- On the `Pixel_6_Pro_API_33` emulator (Gradle stopped, `am instrument`; the phone wasn't connected):
  `PdfShrinkerTest` 12/12, all of `:feature:tools` 40/40 (with `MakeSmallerScreenTest` 7), `DoneScreenTest` 12/12.
  `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleDebugAndroidTest` pass.

## Checked by hand on the emulator
- Home → Make PDF smaller → Pick from your phone → a 4-page scan of 8.9 MB (photos at 300 DPI) → Medium (already
  chosen) → Done in a few seconds: **"Scanned bill_small.pdf, Before: 8.9 MB → After: 1.1 MB"**; Open: the pages read
  well.
- A 2-page bill with text and a photo, 1.8 MB → **Under 100 kB** → "Making it fit under 100 kB (try 4)" → **87 kB**,
  text kept (no note). Other size 30 kB → **29 kB**, saved as "Electricity bill_small (1).pdf". Other size 10 kB →
  "Could not reach 10 kB. Smallest possible: 29 kB. Choose a bigger size.", nothing saved.
- Other size: the box gets the number keyboard at once, kB/MB next to it, and the big button waits ("Type the size,
  like 300."). A size bigger than the PDF (3010 kB for a 3.0 MB PDF): "This PDF is already under 3.0 MB. You can use
  it as it is." with the button greyed.
- A leaflet with text and a CMYK (printing-ink) photo, 3.0 MB: Medium → "This PDF can’t be made smaller this way.
  Try “Much smaller”."; Much smaller → the strong way: **3.0 MB → 35 kB** with "Text in this PDF may not be
  selectable after making it this small."; Open: the page looks the same.
- 200% font size: everything fits and scrolls; nothing is cut off.
- Found and fixed while checking: the keyboard opened again by itself when the screen came back after a try (now only
  while the box is empty), and at 200% font the round buttons sat next to the grey line instead of the name (now next
  to the name's first line).
- **Not checked by hand yet:** Cancel while working, the choice coming back after Android closes the app, the Hindi
  screen (only in previews), TalkBack, Android 8–9, a 50-page PDF on a low-end phone (the milestone check), the phone.
