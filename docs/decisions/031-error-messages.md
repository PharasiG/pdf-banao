# 031 — Error messages (task 5.4)

Decided in task 5.4 (18 Nov 2026).

Roadmap: "Every `AppError` has a simple message that says what to do next. Test storage-full and wrong-password
cases." PRD §7: error messages always say what to do next; no technical words.

## Every message, and what it tells the person to do
| `AppError` | Message (English) | Where it shows |
|---|---|---|
| `StorageFull` | Phone storage is full. Delete some files and try again. (PRD §7) | any job |
| `FileNotFound` | A file could not be opened. It may have been moved or deleted. Please pick it again. | making a PDF, tools, My PDFs |
| `UnreadablePhoto` | A photo could not be read. It may be damaged. Please pick a different photo. | making a PDF |
| `TooLargeForPhone` | **This is too big for your phone. Close other apps and try again, or use fewer pages.** | any job |
| `TargetSizeNotReached` | Could not reach 200 kB. Smallest possible: 260 kB. Choose a bigger size limit, Black & white, or fewer pages. (Make smaller: "Choose a bigger size.") | size limit |
| `NotMadeSmaller` | This PDF can't be made smaller this way. Try "Much smaller". / This PDF is already as small as it can be. You can use it as it is. | Make smaller |
| `PdfLocked` | **This PDF is locked with a password. First remove its password with "Remove password".** | tools (the viewer asks for the password itself) |
| `WrongPassword` | That password isn't right. Please check it and try again. | viewer, Remove password (under the box) |
| `PasswordNotUsable` | This password can't be used for a PDF. Please choose another one. | Lock with password (under the box) |
| `NotAPdf` | **This file can't be opened. It may be damaged, or it may not be a PDF. Ask for the PDF again, or pick another one.** | opening a PDF, tools |
| `Unknown` | Something went wrong. Please try again. (PRD §7) | anything else |

Three changed (in bold), each with its Hindi (marked `TODO review`, and updated in `docs/hindi-review.md`, rows 85, 90,
93):
- **Not a PDF** said what was wrong but not what to do. Usually the file came from someone else (WhatsApp, a
  download), so: ask for it again, or pick another one.
- **Too big for your phone** said "ran out of memory". In Hindi "मेमोरी" is also the word people use for storage (PRD §7
  itself says "फ़ोन की मेमोरी भरी है" for a full phone), so the two messages sounded alike but need different actions.
  Now it says "too big for your phone" and the action that helps on a cheap phone: close other apps, or fewer pages.
- **Locked** said "Type its password to open it", but it only shows inside a tool, where there is no box to type in.
  It now says the same as the pick step: first use "Remove password".

## A full phone now says "Phone storage is full" (not "Something went wrong")
Tried on the Android 12 low-end emulator with its storage filled by `fallocate` (40 MB, 2.5 MB and 1 MB left):

| What | Before this task | Now |
|---|---|---|
| PDF to photos, photo copied into Pictures | "storage is full" (ENOSPC in the error) | same |
| PDF to photos, with 1 MB left: the photo's work file | "Something went wrong": Android's JPEG writer hides the error and only says it failed | "storage is full" |
| Photos to PDF, with 1 MB left: the work folder can't be made | "Something went wrong" ("Could not make the work folder") | "storage is full" |
| Photos to PDF, with 2.5 MB left: writing the PDF | "storage is full" | same |
| Viewer: unlocking a locked PDF; Remove password | "storage is full" (the error's cause) | same |

Every time, nothing half-made was left (no PDF, no photos, no empty album, empty work folder) and the space came
back. The app also starts normally on a full phone. "Save as" still worked with no space left for apps: the copy is
written by Android's own storage service, which may use the space Android keeps back for itself.

How:
- `toAppError` also knows "No space left on device" without the ENOSPC code, and "SQLITE_FULL" (Android's database,
  for My PDFs and MediaStore, says "database or disk is full").
- **A file error that doesn't say why, on a nearly full phone, is "storage is full"**: `JobRunner(isStorageLow)` is
  asked only for an `IOException` that would otherwise be "Something went wrong". Nearly full = what Android itself
  calls low ("Storage space running out"): less than 5% free, at most 500 MB (`isStorageLow` in `AppErrors.kt`). On
  such a phone, "Delete some files" is the likely fix and more help than "Please try again". It uses the free space
  (`usableSpace`), not `StorageManager.getAllocatableBytes` (lint `UsableSpace`, suppressed with the reason): the
  failed write could only use the space that was free.
- **PDF to photos** makes each JPEG in memory first and then writes the file (`RendererPdfPhotoMaker`): written straight
  to the file, `Bitmap.compress` swallows the "no space" error and only returns false. Making a PDF and Make smaller
  already make their JPEGs in memory.

## Wrong password
Already covered before this task: `ViewerViewModelTest`, `LockViewModelsTest` (Remove password, under the box),
`ToolJobFlowTest`, `WorkFolderPdfPasswordsTest` (a wrong password saves nothing and leaves nothing),
`AndroidPdfRendererServiceTest` and `PdfLockerTest` with real locked PDFs, `ViewerScreenTest` and `LockScreensTest`.
Checked by hand: Remove password with a wrong password says "That password isn't right. Please check it and try
again." and leaves no work files (Android 12 emulator); the viewer the same (Android 8, task 5.3). On a full phone a
wrong password can come out as "storage is full", because the PDF is copied before the password is checked; that
is still the right thing to fix first.

## Tests
- JVM: `AppErrorsTest` (+4: the words only, a full database, a file error on a nearly full phone and not on one, what
  "nearly full" is), `JobRunnerTest` (+2: the same through a job). 496 tests, 0 failures.
- Instrumented on the Android 12 low-end emulator: `:core:pdf` 92/92 (with `PdfPhotoMakerTest`).
- `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleDebugAndroidTest` pass.
- By hand on the full emulator: the cases in the table above; "not a PDF" (a web page saved as `Broken.pdf`, opened
  with "Open a PDF") shows the new message.

## Not changed
- `PdfLocked` in the viewer, `WrongPassword` and `PasswordNotUsable` under their boxes already said what to do.
- Messages that aren't `AppError`s (the notes for a missing app, the storage permission note) already say what to do
  (tasks 1.5, 1.4).
