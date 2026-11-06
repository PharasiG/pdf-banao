# 011 — PDF options and the size limit

Decided in task 2.3 (7 Nov 2026).

An **Options** button (with a "tune" icon) in the Arrange pages screen's top bar opens **PDF options** (PRD F4), a
sheet at the bottom of the screen:

| Option | Choices | Default |
|---|---|---|
| Page size | A4, Letter, Legal, Same as photo | A4 |
| Margin | None, Small, Big | Small |
| Quality | High, Medium, Small file | Medium |
| Size limit | No limit, 100 kB, 200 kB, 500 kB, 1 MB, 2 MB | No limit |

Under the choices: "About 2.4 MB", and "It will be made smaller to fit under 200 kB." when the estimate is over the
limit. Every tap is used at once; **Done** or Back closes the sheet. The choices are saved with the screen (like the
pages, decision 009) and used when Make PDF is tapped. Defaults from Settings come with task 2.7.

## "Same as photo"
Decision: each page has its photo's shape, with the margin around it. The photo keeps as many pixels as it would on
A4 at the chosen quality, so the file is about as big as with A4, and the page's printed size follows from the
quality's DPI (a 1554 × 2239-pixel photo at Medium, 200 DPI, is a 7.8 × 11.2-inch page).
Why: it's the obvious meaning ("no white space"), and it keeps file sizes the same as the other page sizes.

## 1 KB = 1000 bytes
Decision: "200 kB" means at most 200,000 bytes. Sizes are shown with Android's own formatter, which counts the same
way (it writes "kB").
Why: upload forms count either way; 200,000 bytes is under both 200 × 1000 and 200 × 1024, so it always passes.

## Making the PDF fit the size limit (ARCHITECTURE §6)
Decision: when a size limit is set, the PDF is made at the chosen quality first. If it is too big, it is made again
with smaller settings, chosen from a fixed list of steps (`encodingSteps` in `core/data/.../TargetSizeSearch.kt`):

| Step | DPI | JPEG quality |
|---|---|---|
| High | 300 | 85 |
| | 300 | 70 |
| Medium | 200 | 75 |
| | 200 | 60 |
| Small file | 150 | 60 |
| | 150 | 45 |
| | 120 | 40 |
| | 100 | 35 |
| smallest | 72 | 30 |

The search starts at the chosen quality's step: first lower JPEG quality, then fewer pixels as well. It tries the
first step, then the smallest (if even that is too big, it stops), then halves the steps in between until it finds
the best step that fits ("binary search", `findBestFit`): **at most 5 tries** (ARCHITECTURE: about 6). Only the best
fitting try is kept on the phone, so the work folder holds at most two tries at a time.
If even the smallest step is too big, nothing is saved and the user sees "Could not reach 200 kB. Smallest possible:
260 kB. Choose a bigger size limit, Black & white, or fewer pages." (PRD F4; the last sentence says what to do next,
PRD §7). The smallest step, 72 DPI and JPEG 30, is still readable on a phone screen but blurry when printed; going
lower would make pages useless.
While it works, the progress screen says "Making it fit under 200 kB", and "(try 2)" from the second try on. The page
count starts again with each try.
Why tries of the whole PDF, not of a few pages: every page adds to the size, and pages differ a lot (a photo of text
against a photo of a crowd). Measuring the real PDF is the only exact way, and the search keeps the tries few.
Other options we looked at: guessing the settings from a few pages (faster, but can miss the limit, and then the user
uploads a PDF the form rejects).

## The estimate
Decision: `SamplePagesEstimator` (`:core:pdf`) makes the JPEGs of up to three pages exactly as the PDF would (the
first, middle and last page) and counts their bytes without keeping them. The estimate is the average page times the
number of pages, plus a little for the PDF's own parts. It runs as a `JobRunner` job (it reads photos) 0.3 seconds
after the last change, so quick taps are estimated once, and only while the sheet is open. The size limit doesn't
change the estimate: it shows how big the PDF would be, and the note says it will be made smaller.
Why: a formula from the pixel count can be far off, because photos compress very differently; three real pages are
quick (well under a second on the emulator) and close.

## Other choices
- `PdfOptions` is `@Serializable` and has `targetSizeBytes`; `PageEncoding` (DPI and JPEG quality) is what the PDF maker
  now takes, so the search can try settings between the three qualities (`Quality.encoding` gives each quality's own).
- `JobProgress` has `attempt` (1, 2 …).
- `AppError.TargetSizeNotReached(targetBytes, smallestBytes)`; its message needs the two sizes filled in, so error
  messages are now shown with `AppError.message()` in `:core:ui`.
- `ProgressScreen` can show one more line (`detail`).
- `:feature:create` now uses `:core:pdf` (for the estimator).

## Tests
- JVM: `TargetSizeSearchTest` (8: the steps, fits at once, can't be reached, the best step, at most 5 tries for every
  answer), `WorkFolderPhotosToPdfTest` (17, 5 new: one try without a limit, tries until it fits with the best one
  saved, the try number in the progress, nothing saved when it can't be reached), `AppErrorsTest`, `PageLayoutTest`
  (4 new: tried settings, Same as photo), `ArrangePagesViewModelTest` (45, 7 new: the sheet, the PDF made with the
  choices, the estimate while the sheet is open, quick taps estimated once, the size limit not changing it).
- Instrumented on the `Pixel_6_Pro_API_33` emulator: `PdfOptionsTest` in `:core:pdf` (4) with 10 camera-sized
  (12 MP) photos, and 7 new `ArrangePagesScreenTest` tests for the sheet and the progress line. `:core:pdf` 18 and
  `:feature:create` 49 pass. `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug` pass.
- Measured (`PdfOptionsTest`, 10 pages of 12 MP photos): **High 10.4 MB, Medium 4.1 MB, Small file 1.9 MB**, so
  Small file is 5½ times smaller than High (PRD F4: "clearly smaller"). The estimate was 2% off for each quality.
  On 4 pages, each step of the search's list made a smaller PDF: 1.63, 1.23, 0.75, 0.62, 0.41, 0.28, 0.14 MB.
- Checked by hand in the real app: the sheet showed the defaults ticked and "About 785 kB" for the 4 sample photos
  (they made 779 kB in task 1.4). Choosing 200 kB added "It will be made smaller to fit under 200 kB."; Make PDF showed
  "Making it fit under 200 kB" and saved `Under200.pdf` at 152 kB (152,230 bytes).
- Not checked by hand: a limit that can't be reached (the 4 sample photos are small enough for 100 kB); the JVM
  tests cover it.
