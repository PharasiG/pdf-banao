# 030 — Low-end phone pass (task 5.3)

Decided in task 5.3 (18 Nov 2026).

Roadmap: "2 GB RAM / Android 8 emulator: 100 photos, 50-page merge, rotate phone mid-job, switch apps mid-job. Fix
all crashes and freezes." PRD §8: no crash with 100 photos of 12 MP on a 2 GB phone, the UI never freezes, Android 8
and newer.

## Where it was tried
- **`Low_end_2GB_API_26`**: Android 8.0, 2 GB RAM, 2 cores, 720 × 1280, no Play Store. The app's memory limit was set
  to 128 MB, like cheap Android Go phones (`adb root`, `setprop dalvik.vm.heapgrowthlimit 128m`, restart). This was
  the first time the app ran on Android 8, its oldest version (minSdk 26).
- **`Low_end_2GB_API_31`**: Android 12, the same phone otherwise, also 128 MB (the Milestone 4 check's emulator).
- **Test files**, made with Python/Pillow scripts in the session's scratchpad: 100 photos of 12 MP (4000 × 3000,
  about 2.6 MB each, every 10th one upright, every 7th one turned by its EXIF), "Fifty pages.pdf" (50 text pages,
  135 kB) and "Fifty scanned pages.pdf" (50 full-page JPEG scans, 39 MB).
- The debug build for most cases (it also logs errors). The release build, signed with the debug key, for the speed
  numbers: a debug build runs several times slower than what users get.
- Neither emulator has Google's photo picker, so "Photos to PDF" opened Android's file picker (decision 004).

## What was tried, and what happened
Android 8 unless it says otherwise. No crash and no "not responding" in any case, on both emulators (logcat, crash
buffer and `/data/anr` empty), except the bugs below, which are fixed.

- **100 photos → PDF**: picked all 100 in the file picker, scrolled the pages, made the PDF: 100 pages, 56 MB, in
  about 18 s with the release build (75 s with the debug build). The app's memory stayed at about 11 MB Java and
  90 MB in all for the pictures (160–200 MB in all). Android 12 at 128 MB: about 15 s, at most 15 MB Java and 55 MB
  for pictures. The work folder was empty afterwards.
- **Smoothness** (release build): scrolling the 100 pages, half the frames took 15 ms or less and 99% took 44 ms or
  less; no stalls. Most slow frames are the emulator's software drawing. The app opens in about 0.5 s (debug build:
  about 2 s). The one slow key press seen (2.2 s while typing the PDF's name) didn't come back; it was the debug build
  while my screen-reading tool was busy with the app.
- **Join**: the two 50-page PDFs and the 100-page one, 200 pages, 95 MB, in about 30 s, with the phone turned to
  landscape and back in the middle. Android 12: the same, with the phone turned and a trip to Google Photos.
- **Make smaller** (Medium, 39 MB → 17 MB): switched to Settings and Chrome right after starting; it finished in the
  background (the "Working on your PDF" service was running, decision 021) and the Done screen was there on return.
- **Take out pages**: 3 tapped pages of the scan; then each of the 200 joined pages as its own PDF while Google Photos
  was open, the phone turned in the background, back from Recents: "Your 200 PDFs are saved".
- **Arrange PDF pages**: turned a page, deleted one, saved 49 pages with the phone turned during the save.
- **Lock with password** (38 MB, about 13 s), **open it** with a wrong and then the right password: broke, see bug 1.
  **Remove password**: fine.
- **PDF to photos**, High, 50 pages (about 30 s), turned and Home in the middle: 50 photos in
  `Pictures/PDF Banao/Fifty pages/`, no hidden `.part` files left; a tap on a photo opened it in Google Photos through
  the app's FileProvider. Android 12 at 128 MB: the 50-page scan at High, with a trip Home.
- **Viewer**: flung through the 100-page PDF.
- **Android 8 storage permission**: asked when "Make PDF" is tapped in the name box. **Deny** → the note "To save your
  PDF, PDF Banao needs permission…" with a Settings button; **Allow** → saved in `Documents/PDF Banao`. Bug 3 was
  found here.
- **Sharing on Android 8**: Android's share menu gets a `content://io.github.zav.pdfbanao.files/…` address from the
  FileProvider (never a file path). **Print** shows the 100-page preview. **Save as** wrote a 56 MB copy to Download.
- **Storage permission turned off later in Settings**: broke, see bug 2.

## Bug 1 (fixed): on Android 8.0 and 8.1, one locked PDF broke every PDF until the app was closed
After trying to open a password-locked PDF, typing the right password still gave "This PDF is locked", and from then
on **every** PDF did: the viewer, page counts, new thumbnails and every tool that draws pages, until Android closed
the app. Locked PDFs are common for our users (bank statements, e-Aadhaar), so this would have hit many Android 8
phones.

Why: Android draws PDF pages with its own `PdfRenderer` (pdfium inside). On Android 8.0 and 8.1, after any failed
open (a locked PDF, a file that isn't a PDF), pdfium keeps the error, and Android's code checks that leftover error
each time it starts pdfium again, so the next open fails with the old "password required" error, and that failure
leaves the same error behind. Android 9 removed those checks (AOSP `PdfUtils.cpp` / `PdfRenderer.cpp`, 8.1 → 9.0).
The app can't clear pdfium's error; only a restart does.

Fix: **`PdfRenderer` is never given a file it can't open on Android 8.0 and 8.1.** Every part of the app now opens
it through `openPdfRenderer` (`core/pdf/.../SafePdfRenderer.kt`): the viewer and thumbnails (`PdfRendererService`),
PDF to photos (`RendererPdfPhotoMaker`) and Make smaller's strong way (`PdfBoxShrinker`). On Android 8.0 and 8.1 it
first takes a quick look at the file (`PdfLooks`, `PdfLook.kt`, a few kB read without moving the file's position):
- no "%PDF-" in the first 1024 bytes → "not a PDF this phone can read", without asking Android;
- the newest trailer (found from the last `startxref`; for a linearized PDF, the first page's trailer) has no
  `/Encrypt` → it is opened as before;
- it has `/Encrypt`, or the end of the file isn't laid out the usual way → **PdfBox** opens it with no password
  (the app has PdfBox already). Locked → "This PDF is locked" (the usual password box); only protected against
  changes (an empty user password) → opened as before; PdfBox can't read it → "not a PDF this phone can read".
The password path itself was already safe: PdfBox makes an unlocked copy, and that copy has no `/Encrypt`.

Costs: a few kB read per PDF on Android 8.0 and 8.1 only. A locked PDF is read once by PdfBox before the password box
appears: a few seconds for a 38 MB PDF on the emulator. Android 9 and newer don't run the check at all.
Left over: a damaged file that starts like a PDF, that PdfBox can read but pdfium can't, could still upset Android
8.0/8.1 until the app restarts. Rare: pdfium repairs most damaged PDFs itself.

Other options we looked at: drawing pages in a separate process that is restarted after a failure (a big change for
one Android version); always checking with PdfBox (slow for every thumbnail of a big PDF); always making an unlocked
copy of `/Encrypt` PDFs (a full copy for each thumbnail).

## Bug 2 (fixed): on Android 8 and 9, turning off the storage permission emptied My PDFs
With the permission turned off in Settings (Apps → PDF Banao → Permissions), the app can't see its own files in
`Documents/PDF Banao`, so My PDFs' quiet check (`DocumentRepository.refresh`) took them for deleted and removed all
of them (207 on the emulator). The files were still there, and allowing the permission again didn't bring the list
back. Now, while the permission is missing, the app's own PDFs are left as they are; PDFs opened from other apps are
still checked. They show a plain PDF picture until the permission is back (the next "Make PDF" asks for it).

## Bug 3 (fixed): saying no to the storage permission lost the typed name
"Make PDF" → typed "Electricity bill" → Deny. The next "Make PDF" suggested the date name again, so the name had to be
typed twice. The name box now suggests the name typed before (`MakePdfFlow`, also used by ID card). Once a PDF is
made, the next one gets the date name again.

## Tests
- JVM: `PdfLooksTest` (9: plain, locked, not a PDF, header after a few bytes, a long table, a linearized PDF, a
  cross-reference stream, unusual ends, an object that isn't a cross-reference stream);
  `ArrangePagesViewModelTest` (+1: the typed name comes back after a refusal).
- Instrumented `AndroidPdfRendererServiceTest` (+2): after a locked PDF and a file that isn't a PDF, other PDFs still
  open, draw and unlock; a PDF only protected against changes opens without a password. **Without the fix, on
  Android 8, 4 of its 11 tests failed**, also older ones that pass on newer Android (the error cascades); with the fix
  all pass. `RoomDocumentRepositoryTest` (+1): without the permission the app's own PDFs stay.
- **`LegacyPdfFolderTest` and `LegacyPhotoFolderTest` now run on Android 8 and 9 too** (`LegacySaving.kt`), not only
  on Android 11+: they were switched off below Android 11 because there was no Android 8–9 emulator. Android 10 is
  still skipped (it has neither way). The test app needs the storage permission from the start (`adb install -g`, as
  Gradle does). Photo file times aren't checked on Android 8–9 (see below).
- Results: Android 8 emulator `:core:pdf` 92/92, `:core:data` 40/40; Android 12 low-end emulator `:core:pdf` 92/92,
  `:core:data` 56/56 (run with `am instrument`, Gradle stopped). JVM: 490 tests, 0 failures.
  `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleDebugAndroidTest` pass.
- By hand on Android 8 with the fixed app: the locked PDF asks for its password, a wrong one is said so, the right one
  opens it, and every other PDF still opens; with the storage permission turned off, all 207 PDFs stayed in My PDFs.

## Found, not changed
- **The order of picked photos with Android's file picker** (phones without Google's photo picker, as on both
  emulators): the photos come in the file picker's own order (usually newest first), not the order they were tapped:
  tapping 100, 99, 86 gave 99, 100, 86. People can drag pages, but 30 pages in reverse is a lot of dragging. Most
  Android 8–10 phones with Google Play get Google's photo picker, which keeps the tap order. Question 11 in
  `QUESTIONS.md`; changed later, see "The order of photos from the file picker" below.
- **PDF to photos on Android 8 and 9: the Gallery shows the last page first.** The Gallery's "date taken" there is the
  file's write time (Android 8–9 use the JPEG's own date only when it is more than a day away from the file's time),
  and an app can't change the time of a file in shared storage, so decision 027's page-order trick doesn't work there.
  The app's own "photos saved" screen shows them in order. A follow-up could write the pages last-to-first on Android
  8–9 (still only to the second).
- A locked PDF on Android 8.0/8.1 takes a few seconds longer to ask for its password (bug 1's PdfBox check).

## Not covered
A real Android 8 phone (the owner's check); Google's photo picker on old Android; Android 9 (same storage code as 8;
its PDF code doesn't have bug 1); the 3-minute background limit on Android 14+; WhatsApp (not on the emulators).

## The order of photos from the file picker (question 11, 27 Nov 2026)
The owner chose: on phones without a photo picker, put the picked photos in the order they were **taken**, oldest
first. Pages photographed one after another then come out in page order.
- **Which phones:** `PickedPhotoOrder.keepsTapOrder` asks androidx's own
  `PickVisualMedia.isPhotoPickerAvailable(context)`, the same check androidx uses to choose the picker. With Android's
  or Google Play's photo picker nothing changes: the tap order stays (PRD F1).
- **"When taken"** is what the Gallery shows: the photo's EXIF "date time original" (or "digitized"), with its
  milliseconds and time zone when it has them, else in the phone's time zone; for a photo with no EXIF date (WhatsApp
  removes it, screenshots have none), the time its file last changed (`COLUMN_LAST_MODIFIED` from the file picker).
  Two photos taken at the same moment go by when their files changed; photos with no time at all go last, in the
  order they came. Reading a photo's EXIF opens only its first few kB.
- **Where it applies:** every photo-picker result: "Photos to PDF" from Home, "Add more → Pick from your phone" on
  Arrange pages, and "Add photos" in Join PDFs and Arrange PDF pages. Not scanned pages (their scan order is the page
  order) and not photos shared from another app (that app chose the order). The navigation step carries
  `fromPhotoPicker`, so Arrange pages knows which it got.
- **While it sorts** (a moment: it reads each photo's start), Arrange pages shows "Putting your photos in order…" with a
  spinning circle instead of the pages, so nobody sees the pages jump. Back still works. Join and Arrange PDF pages add
  the photos when they are sorted, as they add PDFs. A screen Android brings back after closing the app keeps the
  pages it had and isn't sorted again.
- `:core:data` now uses `androidx.activity` (already in the app through Compose; nothing added to its size).
- Tests: JVM 520/520 (new: `PickedPhotoOrderTest` 10, `ArrangePagesPhotoOrderTest` 4, Join and Arrange PDF pages +3;
  `ArrangePagesViewModelTest`'s fakes moved to `ArrangePagesFakes.kt` to stay under detekt's size limit). On
  `Low_end_2GB_API_26`: `DateTakenPhotoOrderTest` 3/3 (real JPEGs), `ArrangePagesScreenTest` 39/39 (+2: the
  "Putting your photos in order…" screen, Back), the rest of `:feature:create` 45/45.
- By hand on Android 8: five photos whose EXIF dates say pages 1–4 and a fifth with no date, with file times mixed
  up so the file picker listed 4, 2, 1, 3, 5; tapped 3, 1, 4, 2, 5 → "Putting your photos in order…" for a moment,
  then pages 1, 2, 3, 4, 5. "Add more" with 4 then 2 → added as 2, 4 at the end.
