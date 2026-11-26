# 027 — PDF to photos

Decided in task 4.7 (16 Nov 2026).

Home's **PDF to photos** tile now opens the tool (PRD F16: "Send a page as image on WhatsApp"). It is built on the
shared tool steps (decision 021). With it, every Home tile opens something, so Home's "Coming soon" note (decisions
003 and 021) was removed after the Milestone 4 check, with its `BUILT_TOOLS` list: Home's `when` now names every tool
button, so a new button can't be forgotten (the app doesn't build until it does something).

## The steps
1. **Pick a PDF** (the shared pick step). Locked PDFs can't be picked, as for the other tools.
2. **PDF to photos screen**: the PDF's pages as small pictures, three or more in a row, each with "Page 3" under it
   (the same page tiles as Take out pages, now shared in `PageTile.kt`).
   - **Every page becomes a photo** unless pages are tapped: "All 7 pages become photos. Or tap only the pages you
     want." The big button says so: **"Make 7 photos"**. This is the PRD's "all pages or selected pages" without a
     choice to make first: the common case (all pages, or "send page 2") needs no extra tap.
   - **Tapping pages** ticks them (thick border and a tick, like Take out pages): "2 pages chosen. Only these pages
     become photos." and "Make 2 photos". An outlined **"Use all pages"** button under the line unticks them all, so
     nobody has to untap ten pages one by one. Ticking every page is the same as all pages.
   - A **1-page PDF**: "The page becomes a photo.", nothing to tap.
   - **Options** (top right, like Take out pages) has the PRD's **photo quality**: **Normal** ("Good for WhatsApp.
     Smaller files.", chosen at first) and **High** ("Sharper, for printing or zooming in. Bigger files."). Hidden
     behind Options because most people never need it (CLAUDE.md: good defaults over options).
3. "Making photos… Page 3 of 7" with Cancel (Back cancels too).
4. The **"photos saved"** screen (below).

Back on the tool's screen goes to the pick step at once; nothing is asked, as nothing is lost.

## The photos
- **Sharpness** (`PhotoQuality` in `:core:model`): Normal = **150 DPI, JPEG 85** (an A4 page is 1240 × 1754 pixels,
  about 0.3–0.6 MB: easy to read on a phone, and WhatsApp's own resizing to about 1600 pixels hardly changes it);
  High = **300 DPI, JPEG 90** (2480 × 3508, for printing or zooming in). JPEG quality is higher than for PDF pages
  (decision 011) because a photo of a page is mostly text, which shows JPEG smudges first. Very big pages (posters)
  get at most 8.8 million pixels, the app's limit for one picture in memory (`redrawSize`, decision 025).
- **Drawn by Android's `PdfRenderer`** (`RendererPdfPhotoMaker` in `:core:pdf`), the same way the viewer shows pages,
  on white like paper, **one page at a time**: the page is drawn, saved as a JPEG into the job's work folder, the
  picture's memory is freed (`recycle()`), the JPEG is copied to its place, and the work file is deleted before the
  next page. So a 50-page PDF needs memory for one page and work space for one photo. Turned pages give turned photos.
- **Where**: `Pictures/PDF Banao/<PDF's name>/` (PRD F16), so the Gallery shows them as an album named after the PDF.
  Each photo is named after the PDF and its page: **"Bills_page_1.jpg"**, "Bills_page_3.jpg" (not translated, like
  Take out pages' "_page_3"). A PDF whose name has nothing usable gets a dated name.
- **Making it again** (the same PDF a second time) makes a **new folder**, "Bills (1)", like a second "Bills.pdf"
  becomes "Bills (1).pdf" (owner's answer to question 1). The owner kept it so (question 9, 27 Nov 2026), rather than
  one folder per PDF or replacing the old photos: nothing gets mixed up, and the app never deletes the user's photos.
- **All or nothing**: the photos are hidden while they are made (MediaStore "pending" on Android 10+, hidden
  ".Bills_page_1.part.jpg" files on Android 8–9) and all show up together at the end. A problem or Cancel deletes the
  photos made so far, and nothing shows up in the Gallery; on Android 11+ the emptied folder is removed too (Android
  10 doesn't let the app; an empty folder there is harmless). Once every photo is made, they are shown even if Cancel
  comes in that moment. The hidden names end in ".jpg" because newer Android versions refuse other files in
  `Pictures` (found on the emulator: ".jpg.part" failed with "Operation not permitted").
- **Page order in the Gallery**: galleries show the newest photos first, and photos made in the same second have no
  order. So each photo is marked as taken 1 second before the one before it: page 1 is the newest and shows first.
  The time is written **inside each JPEG** (EXIF "date taken", with milliseconds and time zone; `PhotoTimes.kt`):
  MediaStore ignores a "date taken" the app gives it and reads the photo's own (found on the emulator, where it came
  out empty). On Android 8–9 the file's time is set too. Checked on the emulator: the Gallery's "date taken" is
  page 1 newest, then page 2, 3 …  `androidx.exifinterface` was already in the app (`:core:image`), so the app is no
  bigger.
- If Android closes the app in the middle (after the 3-minute background limit, decision 021): on Android 10+
  MediaStore deletes the hidden photos by itself after a week; on Android 8–9 the hidden ".part.jpg" files stay in the
  folder (hidden from the Gallery), like the PDF folder's ".part" files (decision 007).
- The photos are not PDFs, so they don't go into My PDFs. The PDF itself never changes (PRD §3.6).

## The "photos saved" screen
Like the Done screen (PRD F6) and "PDFs saved" (decision 023): a big tick, **"Your 7 photos are saved"**, "Saved in
Pictures › PDF Banao › Bills" and "You can also see them in your Gallery." (the Gallery is where older users look for
photos), then big buttons:
- **Share on WhatsApp** (and **Share on WhatsApp Business** if it is there, owner's answer to question 2) first, as
  PRD F16 asks: all the photos go straight to WhatsApp, which asks who to send them to. They are sent as photos.
- **Share all** ("Share" for one photo): Android's share menu with all the photos.
- **Done** (and Back): to Home.
Under the buttons, the photos themselves with "Page 3" under each; a tap shows the photo big in the phone's Gallery
(or other photo app).

## Storage permission
- Android 10 and newer save through MediaStore: no permission (the app writes only its own photos). Android 8 and 9
  need `WRITE_EXTERNAL_STORAGE` (already asked for before any tool works, `ToolJobFlow`, `maxSdkVersion="28"`). No
  `READ_MEDIA_*` or `MANAGE_EXTERNAL_STORAGE`.
- On Android 8 and 9 other apps get the photos through the app's FileProvider, which now also gives out files in
  `Pictures/PDF Banao/` (`pdf_banao_file_paths.xml`).

## How
- `:core:model` `PhotoQuality` (Normal / High, DPI and JPEG quality).
- `:core:pdf` `PdfPhotoMaker` / `RendererPdfPhotoMaker`: `makePhotos(uri, pages, quality, workFolder, onProgress,
  onPhoto)`; locked → `PdfPasswordException`, not a PDF → `UnreadablePdfException`.
- `:core:data` `PhotoFolder` (`saveAll(folderName) { keeper -> … }`, `PhotoKeeper`, `SavedPhotos`) with
  `MediaStorePhotoFolder` (Android 10+) and `LegacyPhotoFolder` (8–9); `PdfToPhotos` / `WorkFolderPdfToPhotos`
  (`PagePhotos`, `PagePhoto(uri, pageIndex)`); `PhotoIntents.kt` (share, share with WhatsApp, open); `PhotoTimes.kt` (`markTakenAt`, EXIF);
  `PdfNames.unique(…, extension)` for folder names.
- `:feature:tools`: `ToolJobFlow.startPhotos` and `ToolJobState.savedPhotos` (`ToolJobEvent.SavedPhotosOpened`;
  internally the work ends in PDFs or photos), `ToolJobEffects(onPhotosSave)`; `photos/PdfToPhotosViewModel`
  (choices saved in `SavedStateHandle`), `PdfToPhotosScreen`, `PdfToPhotosParts` (page grid, quality sheet),
  `SavedPhotosScreen` (+ ViewModel with the WhatsApp apps); `PdfToPhotosDestination(documentId)` and
  `SavedPhotosDestination(folderName, photoUris, pageIndexes)` in `ToolsNavigation`; `PageTile.kt` shared with Take
  out pages. WhatsApp is offered when it can take PDFs (it takes photos too), so `WhatsAppApps` didn't change.
- Home: `HomeButton.PdfToPhotos` joins `BUILT_TOOLS`.

## Tests
- JVM (477 in all, 0 failures): `WorkFolderPdfToPhotosTest` (7: names and folder, a dated name, progress, the work
  folder deleted, a problem and Cancel leave nothing, no pages), `PdfToPhotosViewModelTest` (10), `ToolJobFlowTest`
  (+1: photos end with the saved photos), `PdfNamesTest` (+1: folder names), `HomeViewModelTest` (the tile opens the
  tool; no tile says Coming soon any more). The choices coming back after Android closed the app can't be tested on
  the computer (`saved()` needs Android's Bundle, decision 025); checked by hand instead.
- Instrumented, on the `Pixel_6_Pro_API_33` emulator (Gradle stopped, `am instrument`; the phone wasn't connected):
  `PdfPhotoMakerTest` 11/11 (real PDFs: JPEGs in the order given, Normal and High sizes, a poster kept under 8.8 MP,
  the page drawn the right way on white, a turned page, no work file left, Cancel stops before the next page, the PDF
  unchanged, a page it doesn't have, locked, not a PDF; sizes may be up to 5 pixels short because `PdfRenderer` gives
  page sizes in whole points), `MediaStorePhotoFolderTest` 5/5 (hidden while made, then all shown; the date taken in
  page order; a new folder the second time; a problem and Cancel leave no photo and no folder),
  `LegacyPhotoFolderTest` 3/3, with `MediaStorePdfFolderTest` and `LegacyPdfFolderTest` (22 in all);
  `PdfToPhotosScreenTest` 6/6, `SavedPhotosScreenTest` 2/2, `TakeOutPagesScreenTest` 7/7 (the shared page tile),
  `ToolScreenTest` 4/4.
- `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleDebugAndroidTest` pass.

## Checked by hand on the emulator (Android 13)
- Home → **PDF to photos** → the pick step; the locked PDF says it must first have its password removed.
- A 6-page PDF: "All 6 pages become photos…", "Make 6 photos"; tapped pages 1 and 3 → ticked, "2 pages chosen…",
  "Use all pages", "Make 2 photos"; Options → Normal chosen → Done → **"Your 2 photos are saved"**, "Saved in
  Pictures › PDF Banao › Viewer test_joined", the two photos. Files: "Viewer test_joined_page_1.jpg" (a landscape
  page: 1752 × 1240, 320 kB) and "…_page_3.jpg" (1240 × 1752). **Share all** → Android's share menu with both
  photos; a tap on a photo → it opens big in Google Photos; **Done** → Home.
- A 4-page scan at **High**: 2479 × 3508 photos of about 2 MB each.
- A plain 50-page PDF (made by the scratchpad script `make_fifty_pages.py`, now in the emulator's Download folder):
  High → "Making photos… Page 9 of 50" → **Cancel** → back on the tool's screen; no photo, no folder and no work file
  left. Normal → all **50 photos in about 25 seconds**, 11 MB in all, page 1 newest in the Gallery's order.
- 200% font size: the tool's screen, the Options sheet and the "photos saved" screen fit; nothing is cut off.
- Android closing the app in the background (`am kill`) and coming back from Recents: page 2 still ticked and High
  still chosen.
- **Not checked by hand yet:** Share on WhatsApp (no WhatsApp on the emulator), Android 8–9, the Hindi screens (only
  in previews), TalkBack, the phone, the low-end emulator (the milestone check).
