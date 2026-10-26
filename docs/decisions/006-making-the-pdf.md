# 006 — Making the PDF

Decided in task 1.3 (27 Oct 2026).

Tapping **Make PDF** on the Selected photos screen makes one PDF from all the photos, one page at a time.
The whole screen shows "Making your PDF…", a progress bar, "Page 7 of 30" and a Cancel button.
When it is done, a short note says "Your PDF is ready: 12 pages, 2.4 MB." The PDF stays in the app's
work folder for now. Task 1.4 saves it with a name, and task 1.5 shows the Done screen instead of the note.

## Who does what
- `:core:model`: `PdfOptions` (page size, margin, quality), `PageSource` (one photo), `JobProgress` ("page 7 of 30")
  and `AppError` (the simple problem types).
- `:core:pdf`: `PdfCreator`, made by `PdfBoxCreator`. It turns photos into PDF pages.
- `:core:data`: `JobRunner` runs one job at a time and can cancel it. `FileStore` makes and deletes the work
  folders. `PhotosToPdf` puts these together: a new work folder, the PDF made inside it, clean-up if anything goes wrong.
- `:feature:create`: `SelectedPhotosViewModel` starts the job, follows its progress and shows the result.
  `SelectedPhotosScreen` shows the list or the progress screen (`ProgressScreen` from `:core:ui`).

## The options and their numbers
Decision: `PdfOptions()` is A4, small margin, Medium quality (PRD F4). The types already have all of PRD F4's
choices, so task 2.3 only has to add the options sheet:
- Page size: A4 (210 × 297 mm), Letter (8.5 × 11 in), Legal (8.5 × 14 in). "Same as photo" and the target size come with task 2.3.
- Margin: None (0), Small (18 points, about 6 mm), Big (36 points, about 13 mm, half an inch). Big was not
  decided anywhere before. Task 2.3 can change it.
- Quality: High = 300 DPI and JPEG 85, Medium = 200 DPI and JPEG 75, Small file = 150 DPI and JPEG 60 (ARCHITECTURE §6).

## How many pixels a photo keeps
Decision: a photo is made just small enough to fit **the space inside the margins** at the quality's DPI.
For the default (A4, small margin, Medium), that is at most 1554 × 2239 pixels. Without a margin it is exactly
ARCHITECTURE §6's numbers (1654 × 2339 for Medium). The maths is in `core/pdf/.../PageLayout.kt` (`photoSizeLimit`).
Why: DPI means "pixels per inch of printed photo". The photo is only printed inside the margins, so more pixels
than that make the file bigger without looking any sharper: about 12% bigger at the small margin.
A photo with fewer pixels keeps its size (`ImageProcessor` never makes a photo bigger, decision 005).

## The page
- A landscape photo gets a landscape page, and any other photo (portrait or square) gets a portrait page (PRD F4).
- The photo is made as big as fits inside the margins, keeping its shape, and is centred. A small photo is
  drawn bigger to fill the page. Its pixels don't change, so the file doesn't get bigger.
- The JPEG from `ImageProcessor.encodeJpeg` goes into the PDF as it is (`JPEGFactory.createFromByteArray`), so the
  photo isn't compressed twice. EXIF photos come out the right way up, because `ImageProcessor` turns them (decision 005).

## Memory: unfinished pages go to a temporary file
Decision: `PdfBoxCreator` makes its `PDDocument` with `MemoryUsageSetting.setupTempFileOnly()`, with the temporary
file in the job's work folder. That is why `createFromImages` takes a `workFolder` (ARCHITECTURE §3 is updated).
PdfBox deletes the file when the PDF is finished. If Android closes the app first, the clean-up at the next start deletes it.

The test: `core/pdf/src/androidTest/.../PdfCreatorMemoryTest.kt` makes a 30-page PDF from 12 MP photos
(4000 × 3000, made from the sample photos with a little random noise, like a camera's) both ways. It checks the
Java memory in use before every page. On the `Pixel_6_Pro_API_33` emulator (Android 13, 192 MB memory limit per app),
27 Oct 2026:

| | Most memory held | Time for 30 pages | File |
|---|---|---|---|
| PdfBox's default (pages in memory) | 12,263 KB (about 400 KB a page) | 6.8 s | 11,939 KB |
| **App: pages in a temporary file** | **24 KB** | **5.8 s** | 11,939 KB (the same) |

A second run gave the same picture: 12,253 KB against 0 KB, and 5.6 s against 5.5 s.

Why: with the default, memory grows with every page. 100 photos would hold about 40 MB until the PDF is saved,
on top of the photo being worked on. That is a big part of what a cheap phone allows one app. With the
temporary file, memory stays flat however many pages there are, and it was not slower. Run it again with
`./gradlew :core:pdf:connectedDebugAndroidTest`, then `adb logcat -d -s PdfCreatorMemory`.

Speed: 30 photos of 12 MP took about 6 seconds on the emulator. PRD F1 asks for under ~20 s on a 2 GB phone.
That still has to be checked on the low-end emulator (task 5.3) or a cheap phone.

## Progress: "Page 7 of 30"
Decision: `JobProgress(current, total)` gives the page being made now, from 1 to `total`. `PdfCreator` reports it
just before it starts each page. `JobProgress` has no message, unlike ARCHITECTURE §3's first sketch: the words come
from `strings.xml` on screen, so they can be in Hindi. Until the first page starts (for example while another job
finishes), there is no progress yet, and `ProgressScreen` shows a moving bar without a page number (decision 003).

## Cancel
- `PdfCreator` checks for Cancel before each page and before saving. A page that has started is finished first
  (reading a photo can't be stopped half-way), so Cancel takes effect within about a second.
- The screen goes back to the list at once. The job stops in the background.
- Nothing is left behind: `PhotosToPdf` deletes the job's work folder when the job fails or is cancelled
  (`withContext(NonCancellable)`, because a cancelled coroutine would otherwise skip the clean-up).
- The phone's Back button does the same as Cancel while the PDF is being made (`BackHandler`).
- No "Are you sure?" question: the photos are still there, and making the PDF again is one tap.

## JobRunner
- One job at a time, with a `Mutex`. A second job **waits** for the first instead of being refused, so the screens
  have no "busy" case to handle. For example, tapping Cancel and then Make PDF straight away is fine.
- Jobs run in an app-wide scope (`SupervisorJob` + `Dispatchers.Default`), not in a screen's (ARCHITECTURE §6).
  `SelectedPhotosViewModel` still cancels its job when it is cleared, because nobody could see the result.
- A job's status is a `StateFlow<JobStatus>`: `Running(progress)`, `Done(result)`, `Failed(appError)` or `Cancelled`.
- Errors become an `AppError` **in one place**, `toAppError()` in `:core:data`, not in each ViewModel as
  ARCHITECTURE §7 first said (updated). Why: every screen that runs a job needs the same mapping, and the error
  types come from core modules that screens shouldn't need to know.
- `OutOfMemoryError` becomes `TooLargeForPhone` (decision 005 left this open): the failed photo's memory is already
  free again, so the app can safely say so instead of crashing. Other serious errors (like a stack overflow, which
  means a bug) still crash the app, so they show up in the Play Console's Android vitals.
- The real error is logged with `Log.e` in debug builds only (ARCHITECTURE §7). A library module has no
  `BuildConfig.DEBUG`, so `JobRunnerModule` checks the app's "debuggable" flag.

## Problems and their messages
| Error | `AppError` | Message (English) |
|---|---|---|
| Message has `ENOSPC` (checked first, also in the error's cause) | `StorageFull` | Phone storage is full. Delete some files and try again. (PRD §7) |
| `FileNotFoundException`, `SecurityException` | `FileNotFound` | A file could not be opened. It may have been moved or deleted. Please pick it again. |
| `UnreadablePhotoException` (decision 005) | `UnreadablePhoto` (new, added to ARCHITECTURE §7) | A photo could not be read. It may be damaged. Please pick a different photo. |
| `OutOfMemoryError` | `TooLargeForPhone` | Your phone ran out of memory. Please try again with fewer pages. |
| anything else | `Unknown` | Something went wrong. Please try again. (PRD §7) |

`AppError.messageRes` in `:core:ui` gives each message, so all text stays in `strings.xml`. The messages are general,
so later tasks (like the viewer) can use them too. The Hindi ones are marked `TODO review`.
Messages and the "PDF is ready" note are Snackbars at the bottom. They stay 10 seconds and have a close button.

## Photo access after Android closes the app (the open issue from decision 004)
Decision: **not fixed in 1.3. Task 2.1 (Arrange pages) should fix it**, because it will own the page list.
For now, if the photos can't be opened any more, the user gets the "A file could not be opened… Please pick it
again" message instead of a crash. Android then throws a `SecurityException`, which is why that error maps to `FileNotFound`.
Why wait:
- The two fixes both cost something. `takePersistableUriPermission` needs bookkeeping to give the access back later
  (and Android keeps at most 512 such grants per app). Copying the photos into the work folder takes time and storage:
  100 photos can be hundreds of MB on a phone with little space.
- It only happens if Android closes the app while the photo list is open and the user comes back later. While
  the PDF is being made, the app is open, so the access is still there.

## Other choices
- **The progress is part of the Selected photos screen**, not a separate screen. This is the pattern in
  ARCHITECTURE §4 (`isWorking`, `progress`, `error` in the screen's state). Tasks 1.4 (name dialog before making)
  and 1.5 (Done screen after) slot in without a navigation result.
- **PdfBox is set up when Hilt makes `PdfBoxCreator`**, not at app start (ARCHITECTURE §3 updated).
  `PDFBoxResourceLoader.init` only remembers the app's files, so calling it again is harmless. There is nothing to
  forget, and the app starts a tiny bit faster. Later PdfBox classes (`PdfBoxTools`) should do the same.
- **Work folders**: `cacheDir/work/<random id>/`, the PDF is `output.pdf` inside. The app deletes all work folders
  when it starts. This clean-up runs as the first `JobRunner` job, so it can't delete a real job's folder.
  In 1.3 a made PDF stays there until the next start. Task 1.4 moves it to `Documents/PDF Banao`.
- **Long jobs and the background**: if the user leaves the app while the PDF is being made, the job keeps going,
  but Android may close the app and the job is lost. The foreground-service choice is task 4.1 (ARCHITECTURE §6).
- `formatFileSize` (in `:core:ui`) shows sizes with Android's own `Formatter`, like "2.4 MB". Task 1.5's Done
  screen and 3.1's list can use it too.

## Libraries
- `kotlinx-coroutines` 1.11.0 (the newest stable): `kotlinx-coroutines-core` for `:core:pdf` and `:core:data`,
  `kotlinx-coroutines-test` for the JVM tests. The app already had coroutines through AndroidX (1.10.2).
- PdfBox-Android is now a real dependency of `:core:pdf` (`implementation`, not only for tests). Its R8 rules are task 6.1.
- `:core:ui` now depends on `:core:model` (for `AppError`). `:core:pdf` uses Hilt.

## Tests
- JVM unit tests: page maths (`PageLayoutTest`), `JobRunner` (`JobRunnerTest`), error mapping (`AppErrorsTest`),
  work folders and clean-up (`WorkFolderPhotosToPdfTest`, with a fake `PdfCreator`), and the ViewModel
  (`SelectedPhotosViewModelTest`, with a fake `PhotosToPdf`).
- Instrumented tests on the Pixel emulator:
  - `PdfBoxCreatorTest`: real PDFs, opened with Android's own `PdfRenderer` and with PdfBox. It checks page order,
    A4 sizes, pages that turn with the photo, the margin, EXIF photos upright (four-colour test pictures, copied from
    `:core:image`'s `TestPhotos.kt`), the stored pixel size, progress, the temporary file, Cancel, and the errors.
  - `PdfCreatorMemoryTest`: the memory measurement above.
  - `SelectedPhotosScreenTest`: the Make PDF button, the progress screen, Cancel, the phone's Back button, and the notes.
- Results (27 Oct 2026): all 75 JVM tests pass (43 of them new). All instrumented tests pass on the
  `Pixel_6_Pro_API_33` emulator (Android 13): `:core:pdf` 14 (12 new, plus the memory test and the 0.4 spike) and
  `:feature:create` 19 (6 new). `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug` pass.
- Checked by hand in the real app on the emulator, with Android's real photo picker:
  - 7 photos (the 4 samples plus 3 emulator camera photos stored sideways with EXIF 90°) became a 7-page, 1.00 MB PDF.
    It opens in Google Drive's PDF viewer with every page the right way up and turned to fit the photo.
  - 12 large photos (27 MP) showed "Page 4 of 12" and finished in about 3 seconds (4.6 MB).
  - Cancel went straight back to the list, and the job's work folder was deleted.
  - Closing and reopening the app deleted the old work folders.
  - Android 13's photo picker on the emulator does not keep the tap order (decision 004 already says older pickers
    ignore it), so the pages followed the gallery's order.

## Lint and BouncyCastle
Decision: a new shared Lint file, `config/lint/lint.xml` (wired in `build-logic/.../AndroidLint.kt` with `lintConfig`).
It ignores `TrustAllX509TrustManager` **only for BouncyCastle's files**.
Why: once PdfBox became a real dependency, Lint (where warnings fail the build, decision 002) also checked the libraries
it brings. BouncyCastle 1.72 has internet tools with a "trust every certificate" class. The app has no internet
permission and never uses them, and R8 will remove them from the release build (task 6.1). Our own code is still checked.
Other options we looked at: turning the check off everywhere (it would also stop checking our own code); removing
BouncyCastle (PdfBox needs it for passwords; task 4.6 looks at BouncyCastle again).

## Detekt: smaller files
`SelectedPhotosScreen.kt` went over Detekt's limit of 11 functions per file (preview functions count too), so the
"Make PDF" parts moved to `MakePdfParts.kt`. Later screens may need the same kind of split.
