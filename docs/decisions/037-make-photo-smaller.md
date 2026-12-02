# 037 — Make photo smaller (task 5b.6)

Decided on 27 Nov–2 Dec 2026. The owner asked whether to add photo tools ("compress, resize, conversion"); the research
picked one tool, "Make photo smaller", with a signature mode inside it, and the owner approved it ("all your picks").
Exam, job and scholarship websites in India ask for things like "photo 20–50 KB, JPG, 200 × 230 pixels" and
"signature 10–20 KB"; dozens of Indian apps do this with ads.

## The steps
1. Home → **Make photo smaller** (फ़ोटो छोटी करें), a green tile like Make PDF smaller (same kind of job, decision 034).
2. Android's photo picker opens by itself (no storage permission; on phones without Google's photo picker, Android's
   file picker). Closing it without a photo goes back to Home.
3. The screen: the photo as it will be made (160 dp tall), "Now: 2.6 MB", and **Turn right**, **Crop**, **Other
   photo**. Under it **"Make it under"**: 10, 20, **50** (the default, the most common limit for exam photos), 100 or
   200 kB, one big row each. The big button says the size: **"Make it under 50 kB"**.
4. **Options** (top right), for what fewer people need:
   - **Make the paper white** ("For a signature on paper: the paper becomes white and the ink dark."): the photo goes
     through the app's Black & white filter (decision 010), which makes paper white and ink dark and keeps the file
     small. The screen then says "Signature: the paper is made white."
   - **Exact size** ("When a form asks for a size, like 200 × 230 pixels or 3.5 × 4.5 cm."): Width and Height boxes,
     **Pixels** or **cm**. The photo is cut to that shape from its middle (Crop first to choose the part). The screen
     says "Exact size: 413 × 531 pixels"; if a side is missing, it says so in red and the big button waits.
5. Progress ("Making your photo smaller…") → the **"photos saved" screen** of PDF to photos (decision 027), with one more
   line: **"49.7 kB · 486 × 648 pixels"**, and Share on WhatsApp (with WhatsApp's icon, decision 033), Share and Done.

## How it is made small
`PhotoShrinker` in `:core:image`. The photo is read once (at most 2048 pixels long, turned, cut and coloured as the
user chose, `ImageProcessor`) and every try is made in memory:
- It keeps the picture as clear as it can: first the best JPEG quality that fits, from 92 down to 50 (halving the
  range, about 6 tries); only if even 50 is too big, a quarter fewer pixels each way and again, down to 160 pixels
  long, where the quality may go down to 10.
- **Exact size:** the photo is scaled to cover the size and cut from the middle, then only the quality is searched.
- **cm:** 300 dots per inch, the usual print sharpness (3.5 cm = 413 pixels), and the JPEG's header says 300 DPI, so
  it prints at that size.
- **1 KB = 1000 bytes**, like Make PDF smaller (decision 011): a photo of at most 50,000 bytes is under 50 KB for
  websites that count 1000 or 1024. The size on the saved screen is rounded *down* with one decimal ("49.7 kB", never
  "50 kB", which would look as if it isn't under), `limitSizeText` in `:core:ui`.
- If even the smallest try is too big: "Could not reach 10 kB. Smallest possible: 14 kB. Choose a bigger size."
  (`AppError.TargetSizeNotReached`, Make PDF smaller's message).
- The output is always a JPEG: PNG, WebP and the like come in and a JPEG comes out, so "converting" needs no tool of its
  own. HEIC photos (iPhone) open on Android 9 and newer, where Android can read them.

## Where it is saved
`Pictures/PDF Banao/Small photos/Photo_02-Dec-2026_14-30.jpg` ("… (1).jpg" for a second one in the same minute). One
folder for all of them, so the Gallery shows one album "Small photos", instead of PDF to photos' new folder each time
(question 9 was about PDF to photos). `PhotoFolder.saveInto` (MediaStore on Android 10+, the file and the media
scanner on 8–9). The photo the user picked never changes.

## Shared pieces that moved
- The crop screen (`CropPageDialog`) and the page look on screen (`PageLookTransformation`, `pageLookOf`, `cropOf`,
  `regionOf`) moved from `:feature:create` to `:core:ui` (`photo/`), so a tool can use them (features never use each
  other). `:core:ui` now uses `:core:image` and Krop; `:feature:create` doesn't need them directly any more. The crop
  screen's reset button can say "Whole photo" instead of "Whole page".
- `PagePhotos` got `madeSmaller` (`PhotoDetails`: bytes, width, height) and `PagePhoto.NOT_A_PAGE`; the "photos saved"
  screen shows the details line, and no "Page 1" under a photo that isn't a page.
- `PdfFiles.stateOf` now runs on a background thread itself ("Now: 2.6 MB" is asked from the screen).

## Other options we looked at
- A screen for "photo" or "signature" first: one more step for everyone; most people want a photo.
- Asking for KB by typing: the five usual sizes cover the forms we saw; Exact size covers the rest.
- Two photos as one JPG and passport photo sheets: later (the research ranked them lower).

## Tests
- Instrumented: `PhotoShrinkerTest` (6: under 10/20/50 kB and the pixels it says, a bigger limit keeps more pixels,
  an exact size cut from the middle, 300 DPI in the JPEG for cm, a signature with white paper under 10 kB, a size that
  can't be reached says the smallest), `MediaStorePhotoFolderTest` and `LegacyPhotoFolderTest` (+1 each: one folder,
  the same name numbered), `MakePhotoSmallerScreenTest` (5), `SavedPhotosScreenTest` (+1), `ToolsAccessibilityTest`
  (+2: the screen and Options, light/dark/200%), `HomeScreenTest` (the new tile).
- JVM: `PhotoSizeTest` (4), `MakePhotoSmallerViewModelTest` (7), `FileSizeTest` (+1, rounded down), `PageLookTest`
  (the crop tests that moved), `HomeViewModelTest`.
- By hand on `Low_end_2GB_API_31` (720 × 1280): Home → Make photo smaller → the file picker → a 2.6 MB photo →
  "Make it under 50 kB" → about 7 s (debug build) → "49,789 bytes, 486 × 648 pixels" in `Pictures/PDF Banao/Small
  photos/`. A scanned page, Crop opened ("Whole photo"), Options → Make the paper white, "Under 10 kB" → "9.8 kB ·
  194 × 274 pixels". Device tests on the same emulator: all of the above pass; Arrange pages (39) and ID card (11)
  screen tests, which use the moved crop screen, pass too. `ToolsAccessibilityTest` keeps its 2 older small-screen
  failures (decision 033).
