# 010 — Turn, crop and colours for each page

Decided in task 2.2 (7 Nov 2026).

Tapping a page on the Arrange pages screen now offers, in this order: **Turn right**, **Crop**, **Colours**
(Original / Black & white / Grey, plus **Use for all pages**), **Replace photo**, Move to page N, and Delete page
(PRD F3: "Tap a page → Rotate, Crop, Delete, Replace", "Simple filter per page or all pages").
The small pictures in the grid show each page as it will be in the PDF.

## What a page remembers
Decision: `PageSource` (`:core:model`) now has `rotation` (0, 90, 180 or 270, clockwise), `crop` (a `CropRect`, or
null for the whole photo) and `filter`. They are applied in this order: EXIF turn (decision 005), the user's turn,
the crop, the filter. The crop is stored as **fractions** of the turned photo (0 to 1), not pixels, so the same crop
works for the small picture on screen and the big one in the PDF.
Turning a cropped page turns the crop with it (`CropRect.turnedRight()`), so it keeps the same part of the photo.
"Replace photo" gives the page a new, untouched photo but keeps its colours.
Everything is saved with the screen, like the page order (decision 009).

## Turn
"Turn right" turns the page a quarter clockwise each tap; the sheet stays open, so four taps go all the way round.
Only one direction, to keep the sheet short: three taps turn left.

## Crop: the Krop library
Decision: the crop screen uses **Krop** (`com.attafitamim.krop:ui` 0.2.0, the latest stable; Apache 2.0; last
release October 2025; about 350 KB before R8 shrinks it), with our own top bar (✕, "Crop page 3", Done) and a
"Whole page" button. The frame has handles on the corners and sides, with a large touch area, and any shape (papers
aren't all the same shape). The frame starts where the page's crop is now.
Why: ARCHITECTURE §2 says to use a crop library instead of writing one. Krop is made for Compose, so it fits the
app's look and needs no extra Android parts.
Size: Krop's two parts are 200 KB + 128 KB as library files. It also brings Compose's basic icon set
(`material-icons-core`, 808 KB as a library file), but R8 keeps only the few icons Krop uses, so the real cost should
be well under 500 KB. Task 6.1 (release build with R8) measures it; if it is more, ask the owner.

Other options we looked at:
- **Android-Image-Cropper** (`com.vanniktech:android-image-cropper` 4.7.0, the CanHub one ARCHITECTURE names): mature,
  but built on the old View system and it brings AppCompat, which could add more than 500 KB (CLAUDE.md: ask first).
- easycrop: not updated since 2023.

How it fits: the crop screen loads the page's photo with Coil at screen size (at most 1600 pixels), already turned as
the page is. Krop only gives back where the frame is (`CropState.region`), which becomes fractions (`cropOf`). Krop's
own "cut the picture" step is not used, so no cut copy of the photo is kept: the PDF is cut from the photo itself.

## Colours
- **Grey**: the colours are taken out (saturation 0) while the page is drawn.
- **Black & white**: like a photocopy. Each pixel becomes black only if it is clearly (15%) darker than the paper
  around it, measured in blocks of about 1/40 of the page, mixed smoothly ("adaptive threshold", as in Bradley and
  Roth). Why: photos of paper are often lighter on one side and have shadows. With one fixed level, the dark side
  would turn black; this way shadows stay white and text stays black. Plain Kotlin (`BlackAndWhite.kt`), tested on the
  computer.
- Black & white pages are still stored as JPEG in the PDF. A 1-bit format (CCITT G4) would make them much smaller;
  that can come with the options sheet and target size (task 2.3) or "Make PDF smaller" (4.5).
- "Use for all pages" gives every page the colours chosen for this one and closes the sheet, so the user sees all the
  pages change.

## Drawing the page (`:core:image`)
- `ImageProcessor.decode(page, limit)` reads only as many of the photo's pixels as the kept part needs
  (`PagePlan.sampleSize`): a small crop of a 12 MP photo is read at full size so it stays sharp, an uncropped page is
  read at reduced size as before. Mirroring, both turns, the crop and the scaling are one drawing step, so only one
  extra bitmap is made (as in decision 005). The maths is plain Kotlin (`PagePlan.kt`), tested on the computer.
- `PageLook.applyTo(bitmap, page)` does the same for small pictures: Coil loads the photo at the grid's size and a
  Coil `Transformation` (`PageLookTransformation`) turns, cuts and colours it. Untouched pages get no transformation,
  so Coil can reuse its pictures.
- `:core:image` now uses `:core:model` (for `PageSource`), and `:feature:create` uses `:core:image` (for `PageLook`).

## Small choices
- The page options sheet opens all the way (no half-open step), so every option shows without dragging it up.
- `ArrangePagesViewModel` got too many small functions again, so the changes are plain functions on the screen's
  state in `PageEdits.kt` (tested on the computer). The ViewModel applies them and saves the pages.

## Tests
- JVM: `PageSourceTest` (8: turning, the crop turning with the page), `PagePlanTest` (9: sizes, turns, how much of the
  photo to read for a crop), `BlackAndWhiteTest` (6: ink, paper, a shadow, tiny pictures), `PageEditsTest` (13: the
  state changes, frame ↔ fractions), `ArrangePagesViewModelTest` (38, 7 new: turn, crop, colours, replace, and the PDF
  made with the changes).
- Instrumented on the `Pixel_6_Pro_API_33` emulator: `PageLookTest` (10, in `:core:image`: turns, EXIF plus turn,
  crops, a small crop of a 12 MP photo staying sharp, grey, black & white, the small pictures), and two new
  `ArrangePagesScreenTest` tests for the page options. `:core:image` 39, `:core:pdf` 14, `:feature:create` 42: all pass.
  `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug` pass.
- Checked by hand in the real app: Black & white and Turn right on a book page showed in the grid at once (paper white,
  text black); the crop screen opened full screen with the page's photo, the corner could be dragged, Done cut the
  picture in the grid, and ✕ left the page as it was. The PDF made from these pages had page 2 cut (813 × 566 pixels
  from the 1100 × 825 photo, so none of its sharpness was lost) and page 4 upright and black & white (825 × 1100).
