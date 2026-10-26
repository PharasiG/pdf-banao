# 005 — Image processing

Decided in task 1.2 (26 Oct 2026).

`ImageProcessor` in `:core:image` gets photos ready for PDF pages:
- `decode(photoUri, limit)` reads a photo only as big as needed and turns it the right way up.
- `encodeJpeg(bitmap, quality, output)` saves the result as a JPEG.

Task 1.3's `PdfCreator` uses both, one page at a time.

## How big: a long side and a short side
Decision: a size limit is `SizeLimit(longSide, shortSide)`, not width × height. For example, an A4 page at
Medium quality (200 DPI) is `SizeLimit(longSide = 2339, shortSide = 1654)`. A photo is made just small enough to fit
inside the limit, keeping its shape. A photo that already fits keeps its size, because making it bigger would only
make the file bigger.
Why: pages turn automatically (a landscape photo gets a landscape page, PRD F4). With long and short sides, one limit
works for both, and the caller doesn't need to know which way up the photo is before reading it.
High, Medium and Small (ARCHITECTURE §6) are not in `:core:image`. Task 1.3 links them to these limits together
with `PdfOptions`.

## Reading a photo at reduced size
Decision: Android's `BitmapFactory` reads the photo in three steps:
1. Read only the photo's width and height. No pixels are loaded yet.
2. Read the pixels at a reduced size (`inSampleSize`). This is the biggest halving (½, ¼, ⅛ …) that still keeps at
   least as many pixels as the limit asks for, so a page never gets less sharp than its quality setting.
3. Draw the picture once at the exact size, turned the right way up (one `Matrix` does the scaling, mirroring and
   turning together).

The same code runs on every Android version from 8 up.

Why:
- **Memory.** Reading a 50 MP photo at half size needs a quarter of the memory. A 12 MP phone photo becoming a
  Medium page is the usual case. It needs about 48 MB for a moment (the photo read at full size), then 15 MB for the
  page. The 48 MB is freed (`recycle()`) before the function returns. The caller must `recycle()` the page bitmap
  once the page is written (ARCHITECTURE §6).
- **Why not `ImageDecoder`** (Android 9 and newer)? It can read straight to an exact size, but inside it also reads
  at a reduced size first and then scales, so it isn't expected to save memory in the usual case. It would also mean
  a second code path for Android 8, and only one of the two could be tested on our emulator.

## Turning photos the right way up (EXIF)
Decision: the EXIF "Orientation" tag is read with `androidx.exifinterface` (1.4.2), and all 8 values are handled,
including the 4 mirrored ones, which are rare but allowed by the standard. The table is in `ExifOrientation.kt`.
Why: phones often save the pixels of a photo as the camera sensor saw them (sideways) and only add this tag (PRD F1).
`BitmapFactory` ignores the tag. This fixes the sideways `photo_exif_rotate90.jpg` from the PDF spike (001).
The tests check every value against the EXIF standard's own description. That check is written separately from the
app's table, so a mistake in the table would show up.

## Small extras
- **See-through parts become white**, like paper. A JPEG can't be see-through. Without this, the see-through parts
  of a PNG (stickers, some screenshots) would turn black in the PDF.
- **Colours are converted to standard sRGB.** Some phones save photos with a wider range of colours (Display P3).
  PDF viewers expect sRGB, so without this, colours could look a little dull or wrong.
- **The JPEG has no EXIF data.** The pixels are already the right way up, and the photo's location (GPS) and
  camera details are not copied into the PDF. This fits "files never leave your phone" and our privacy goal.

## The caller decides which thread
Decision: `decode` and `encodeJpeg` are normal (blocking) functions marked `@WorkerThread`, not `suspend`
functions.
Why: the PDF job (task 1.3, `JobRunner`) already runs off the main thread and works one page at a time. It can
check for Cancel between pages. Android Lint warns if someone calls these functions from the main thread.
If they were `suspend` functions, a page bitmap could be lost (not recycled) when the user taps Cancel at the wrong
moment.

## Libraries added
All in `gradle/libs.versions.toml`, at the latest stable version, and used only by `:core:image` so far:
- `androidx.exifinterface` 1.4.2 reads the EXIF orientation.
- `androidx.annotation` 1.11.0 is for `@WorkerThread`.
- `androidx.core:core-ktx` 1.19.1 is for `toUri()` and `createBitmap()`, which Android Lint asks for instead of
  `Uri.parse()` and `Bitmap.createBitmap()`. The app already has it through other AndroidX libraries (1.18.0), so
  this only moves it to the newest version.
- `:core:image` now uses Hilt (`pdfbanao.hilt`), so `ImageProcessor` can be injected into task 1.3's `PdfCreator`.

## Errors
- The photo is gone or access was lost: Android's own `FileNotFoundException` (task 1.3/2.1: see the open issue in
  004 about photo-picker access after Android closes the app).
- The file is not a photo the phone can read, or it is damaged: `UnreadablePhotoException`.
- Task 1.3 turns these into `AppError`s with simple messages. A photo too big for the phone's memory
  (`OutOfMemoryError`) is not caught here. 1.3 can decide whether to show `TooLargeForPhone`.

## Tests
- JVM unit tests (fast, no phone needed): the size maths (`PixelSizeTest`), the size limit (`SizeLimitTest`), and
  the EXIF table (`ExifOrientationTest`).
- Instrumented tests on the Pixel emulator (`core/image/src/androidTest`):
  - `ImageProcessorTest`: the sample photos, a 12 MP camera-sized photo, a see-through PNG, the JPEG output, and errors.
  - `ExifOrientationDecodeTest`: all 8 orientations, using made-up pictures with four coloured quarters.
- Sample photos: copies of three of the photos in `core/pdf/src/androidTest/assets/`. Git stores identical files
  only once, so the copies don't make the repository bigger.
- Result (26 Oct 2026): all 21 JVM tests pass, and all 29 instrumented tests pass on the `Pixel_6_Pro_API_33`
  emulator (Android 13). Run them with `./gradlew :core:image:testDebugUnitTest` and
  `./gradlew :core:image:connectedDebugAndroidTest` (or install the test APK and use `adb shell am instrument`).
- Not tested: HEIC photos (which Android can read from version 9) and photos from the real photo picker. Those are
  checked by hand in task 1.3 / the Milestone 1 check.

Other options we looked at: `ImageDecoder` (see above); `suspend` functions (see above); one maximum pixel count
instead of long and short sides (it doesn't match a page's shape); Coil, which the app already uses for thumbnails
(it is made for showing pictures on screen, not for giving exact-size pixels to a PDF one page at a time).
