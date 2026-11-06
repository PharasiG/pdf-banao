# 007 — Naming and saving the PDF

Decided in task 1.4 (6 Nov 2026).

Tapping **Make PDF** now opens a small "Name your PDF" box. After the user taps **Make PDF** in it, the app
makes the PDF, saves it in the phone's `Documents/PDF Banao` folder and adds it to the My PDFs list.
Until the Done screen (task 1.5), a short note says "Your PDF is ready: 12 pages, 2.4 MB."

## Name first, then making (PRD §5)
Decision: the name comes **before** making, as PRD §5 draws it: Name → Making… → Done.
Why:
- People name a PDF while they still have the papers in mind ("Aadhaar", "School form"). After the wait,
  the PDF is simply ready, with no question to answer.
- The job can save the PDF as soon as it is made, so the PDF is never left half-way (made but not saved).

Other options we looked at: making first and asking for the name on the Done screen. The user would wait,
then still have one more step, and a PDF closed before naming would need a "not saved yet" state.

## The name box
- **Default name** `PDF_Banao_16-Oct-2026_14-30`: the date and time when the box opens, no spaces
  (PRD F5). The day, hour and minute always have 2 digits (`05-Mar-2026_09-07`), and the clock is 24-hour.
  The month is always in short English letters, also when the app is in Hindi: job and exam portals
  sometimes reject other letters in file names, and the name looks the same on every phone and computer.
- **All the text is selected and the keyboard opens**, so typing replaces the name (PRD F5). Tapping
  **Make PDF** straight away keeps it. ".pdf" is shown after the box; the app adds it.
- **Characters files can't have** (`/ \ : * ? " < > |`) are removed silently when the user taps Make PDF,
  not while typing. Typing then works normally (a key that does nothing looks broken), and the Done screen
  shows the real name. Also removed: invisible control characters, a ".pdf" the user typed at the end,
  and spaces or dots at the start and end (a name starting with a dot would be a hidden file).
- **Nothing left** (for example only "???" or spaces): the PDF gets the suggested name.
- **Very long names**: the box takes up to 100 characters. The saved name is cut to 200 bytes, between whole
  letters, so a Hindi letter never loses its vowel sign (कि stays कि). A file name can be 255 bytes, and Android
  adds a hidden prefix while the file is being written, plus the room for " (12)". Hindi letters take 3 bytes each,
  so about 66 Hindi characters fit.
- **A name already in the folder** gets " (1)", " (2)" … (PRD F5), with a space, like Android's Files app,
  Windows and Chrome: `Bills (1).pdf`. Upper and lower case count as the same name ("BILLS.pdf" = "bills.pdf"),
  because the phone's storage treats them the same. This is checked when saving, not in the box, because
  only then is the folder's content certain. The Done screen shows the final name.
- The rules are plain Kotlin in `core/data/.../PdfNames.kt`, tested on the computer (`PdfNamesTest`).
  The ViewModel gets the time from a `java.time.Clock` (given by Hilt), so tests use a fixed time.

## Saving into `Documents/PDF Banao` (ARCHITECTURE §5)
The PDF is still made in the job's work folder (decision 006), then **copied** into the folder, and the work
folder is deleted at the end, whatever happens. `PdfFolder` does the saving, in two ways:

- **Android 10 and newer** (`MediaStorePdfFolder`): through MediaStore, with `RELATIVE_PATH`
  `Documents/PDF Banao/`. The new file is "pending" (`IS_PENDING = 1`) while it is copied, so other apps
  can't see it. It is made visible only when it is complete. No permission is needed for the app's own files.
  Android shows the app only its own files in the folder. For other files with the same name (for example
  from before the app was reinstalled), Android picks a free name by itself, and the app reads back the real name.
- **Android 8 and 9** (`LegacyPdfFolder`): MediaStore has no documents folder there, so the app writes the
  file itself. This needs the storage permission, `WRITE_EXTERNAL_STORAGE` with `maxSdkVersion="28"` in the
  manifest, so newer phones never see it. The file is written as `.<name>.pdf.part` (hidden, because of the dot)
  and then renamed. The rename fails instead of replacing a file that appeared in the meantime. The media
  scanner is told about the new file. Other apps open it through a `FileProvider` (`<app id>.files`) that can
  only give out files from `Documents/PDF Banao`.
  The manifest also declares `READ_EXTERNAL_STORAGE` with `maxSdkVersion="28"`. Without it, Gradle's manifest
  merger adds `READ_EXTERNAL_STORAGE` by itself ("implied" by the write permission) for **every** Android version,
  which CLAUDE.md forbids. Found in task 1.5. Check the final app with `aapt2 dump permissions app-debug.apk`.

When the copy fails or is cancelled before the file is visible, it is deleted: no half-written PDF ever
appears. If Cancel comes after the file is visible, the PDF is still added to My PDFs, so the list matches the folder.

### The permission on Android 8 and 9
Decision: the app asks for it when the user taps **Make PDF** in the name box, and only on Android 8 and 9,
and only if it doesn't have it yet. If the user says no, a note explains why it is needed and has a
**Settings** button that opens the app's page in the phone's Settings (for when Android stops asking, after
"Don't ask again").
Why: asked at the moment it is needed, Android's question makes sense to the user.

## The My PDFs list (Room)
- **Room 3.0.3** (`androidx.room3`), the newest stable Room (July 2026). It is the same Room with a new
  package name, built for coroutines (every database call is a `suspend` function or a `Flow`) and KSP, which
  the project already uses for Hilt. Room 2.8.5 is still updated but is the older line.
- Room 3 needs a "driver" for SQLite. `AndroidSQLiteDriver` (`androidx.sqlite:sqlite-framework` 2.7.1) uses the
  SQLite built into Android, so the app doesn't carry its own copy (the other driver would add about 1 MB per
  phone type). Database calls run on `Dispatchers.IO`.
- **Table `documents`** has ARCHITECTURE §5's columns: `id, uri, displayName, sizeBytes, pageCount, createdAt,
  lastOpenedAt, source, isLocked`. Times are milliseconds since 1970 (UTC). `source` is the text `Created` or
  `Imported`. There is one row per file (a unique index on `uri`). A new row for the same `uri` replaces the old
  one (a file deleted outside the app, then a new file with the same name on Android 8–9).
- The database's shape is saved in `core/data/schemas/` (in git). When a later task changes a table, raise the
  version and add a migration, so people keep their list.
- `PdfDocumentInfo` (`:core:model`) is what screens get: `id, uri, name, sizeBytes, pageCount, createdAt, isLocked`.
  `name` is the file name with ".pdf".
- `DocumentRepository` (`:core:data`) has only what tasks 1.4 and 1.5 need: `addCreated`, `get(id)` and
  `observeAll()` (newest first). Task 3.1 adds searching and removing rows whose files are gone; 3.2 adds rename
  and delete.

## Who does what
- `PhotosToPdf.makePdf(pages, options, name, onProgress)` now makes, saves and records the PDF in one job, and
  returns the `PdfDocumentInfo`. `MadePdf` (the work-folder result from 1.3) is gone.
- `SelectedPhotosViewModel`: `MakePdfClick` → name box (`suggestedName`); `NameConfirm(name)` → permission
  check (`permissionToAsk`, Android 8–9) → the job. The Route asks Android for the permission and opens the
  phone's Settings; the ViewModel only says what to ask.

## Tests
- JVM: `PdfNamesTest` (default name, cleaning, " (1)"), `WorkFolderPhotosToPdfTest` (saving, clean-up, Cancel
  before and after saving), `SelectedPhotosViewModelTest` (name box, permission, making).
- Instrumented on the `Pixel_6_Pro_API_33` emulator: `MediaStorePdfFolderTest` (real files in
  `Documents/PDF Banao`, visible only when complete, " (1)", nothing left after a failure),
  `LegacyPdfFolderTest` (the Android 8–9 way: since Android 11 an app may write its own files in `Documents`
  directly, so the same code runs there), `RoomDocumentRepositoryTest`, and the name box in `SelectedPhotosScreenTest`.
- Results (6 Nov 2026): all 112 JVM tests pass (`PdfNamesTest` 24, `WorkFolderPhotosToPdfTest` 12,
  `SelectedPhotosViewModelTest` 19, and the older ones). Instrumented on the emulator: `:core:data` 13
  (MediaStore 4, Android 8–9 way 4, Room 5) and `:feature:create` 25 (Home 6, Selected photos 19). All pass.
  `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug` pass.
- Checked by hand in the real app on the emulator, with Android's real photo picker: 4 photos, the name box
  opened with `PDF_Banao_06-Nov-2026_19-23` selected and the keyboard open; typing "Bill 12/10/2026" saved
  `Documents/PDF Banao/Bill 12102026.pdf` (779 KB, visible, owned by the app), and the work folder was empty
  afterwards. The same name again gave `Bill 12102026 (1).pdf`. The keyboard's Done key works like Make PDF.
- The box first showed the name on one line that scrolled sideways, which hid the start of the default name.
  It now wraps onto up to 3 lines, and a line break (the Enter key on a keyboard without Done) adds nothing.
- **Not tested on a real Android 8 or 9 phone** (there is no such emulator yet): the permission question and the
  legacy folder there. This is on the Milestone 1 check list.
