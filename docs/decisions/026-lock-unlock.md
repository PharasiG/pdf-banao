# 026 — Lock with password / Remove password

Decided in task 4.6 (15 Nov 2026).

Home's **Lock with password** and **Remove password** tiles now open their tools (PRD F15: "Bank and personal
documents"). Both are built on the shared tool steps (decision 021) and never change the PDF itself: they save a new
copy, like every tool.

## Lock with password
1. **Pick a PDF** (the shared pick step). A PDF that already has a password isn't locked again: tapping it says
   "“Bank.pdf” already has a password. To change it, first remove it with “Remove password”." (Changing a password is
   rare; two steps keep each tool simple.)
2. **Lock screen**: the PDF (first page, name, "3 pages · 420 kB"), "Type a password for the new PDF. It will open
   only with this password.", then two big boxes: **New password** and **Type the password again**, each with its own
   **Show** button (words, not an eye icon, like the viewer's box, decision 019). The letters are hidden as dots until
   Show is tapped, and are bigger than usual (Material "title large") so they are easy to count. Under the boxes, the
   warning from PRD F15 on a red card: **"If you forget this password, nobody can open this file — not even us."** and
   "Write it down and keep it somewhere safe." It is always on the screen (not a popup to tap away), so it is read
   before the button.
3. The big **Lock with password** button works once both boxes have something in them. If the two are different, it
   locks nothing and says under the second box: "The two passwords are not the same. Please type them again." The
   note goes when either box is typed in again. The keyboard's **Next** key goes straight to the second box (found by
   hand: without this, on a hardware keyboard Next went to the first box's Show button and the typing stayed in the
   first box), and Done in the second box is the same as the big button.
4. "Locking your PDF…" (a moving bar: a PDF is locked in one go, so there are no pages to count), Cancel.
5. The **Done** screen for the new PDF, **"Bills_locked.pdf"**, **without the Print button**: Android's print screen
   can't print a PDF locked with a password, and it doesn't just fail, it closes the app ("Cannot print a password
   protected PDF file", thrown in the app's own process; found by hand on the emulator). Share, Open (asks for the
   password), Save as and Make another stay. In My PDFs it shows as locked (the lock picture, opened with its password
   in the viewer).

- **No rule for how long a password must be** (PRD F15 doesn't say): any password of 1 or more characters. The owner
  kept it so (question 8, 27 Nov 2026): typing it twice already catches slips, and a rule could make people pick a
  password they then forget, which locks the file for good.
- **The password is used for both "opening" and "owner" rights**, so whoever has it can do everything with the PDF
  (print, copy text, remove the password in another app). No separate restrictions: one password, one idea.

### How the lock is made
- PdfBox `StandardProtectionPolicy(password, password, AccessPermission())` with `encryptionKeyLength = 256` and
  `preferAES`: **AES-256, PDF revision 6** (PDF 2.0's, the strongest; supported by current PDF apps and by Android's
  own PDF reader, which the app's viewer uses). PdfBox prepares
  Unicode passwords the PDF way (SASLprep), so Hindi passwords work in other apps too (checked: "पासवर्ड १२३").
- `PdfBoxLocker.lock` (`:core:pdf`) reads the PDF into a temporary file in the job's work folder
  (`MemoryUsageSetting.setupTempFileOnly`), protects it and writes it to the work folder; `NewPdfSaver` then moves it
  to `Documents/PDF Banao` (decision 021). Pages, text, links, forms and bookmarks stay as they are.
- A PDF with only "owner" restrictions (it opens without a password but, say, can't be printed) is locked with a
  fresh encryption dictionary, so none of its old restrictions are kept.
- **Characters a PDF password can't have.** PDF passwords follow SASLprep: no control characters, and no right-to-left
  letters (Urdu, Arabic) mixed with left-to-right ones (English, Hindi). PdfBox only finds this while saving, so
  `lock` first saves an empty one-page PDF with the password; if that fails, it throws `PdfPasswordNotUsableException`
  → `AppError.PasswordNotUsable` → under the first box: "This password can’t be used for a PDF. Please choose another
  one." (Emoji and Hindi are fine.)

## Remove password
1. **Pick a locked PDF**: the heading says "Pick a locked PDF", and the list under "Your locked PDFs" shows **only the
   locked PDFs** in My PDFs (most PDFs have no password, so a full list would be mostly PDFs this tool can't use).
   With none: "No locked PDFs in the app. Tap “Pick from your phone” to find one." A PDF picked on the phone without a
   password says "“Bills.pdf” has no password. It already opens without one."
2. **Remove password screen**: the PDF (a lock picture instead of its first page, "Locked · 90 kB"), "Type this PDF’s
   password. The new PDF will open without a password.", one big **Password** box with **Show**.
3. The big **Remove password** button (or the keyboard's Done) → "Removing the password…" → the **Done** screen for
   **"Statement_unlocked.pdf"**. The locked PDF stays as it was.
4. **A wrong password** says so right under the box, in the existing words: "That password isn’t right. Please check
   it and try again." What was typed stays (to check it with Show); the note goes when the user types, and the big
   button tries again. Either of a PDF's passwords works (the "open" one or the "owner" one).

- `PdfBoxLocker.unlock` loads the PDF with the password (temp-file memory) and saves it with
  `isAllSecurityToBeRemoved`. A wrong password: PdfBox's `InvalidPasswordException` → `PdfPasswordException(wasWrong =
  true)` → `AppError.WrongPassword`.

## Names
- "Bills.pdf" → **"Bills_locked.pdf"** / **"Bills_unlocked.pdf"** (not translated, like "_joined", decision 022).
- A PDF the app unlocked is locked again as "Bills_locked", not "Bills_unlocked_locked", and the other way round.
  A taken name gets " (1)" as always.

## Passwords are never kept
- They live only in the screen's ViewModel memory (`LockViewModel`, `UnlockViewModel`): **not** in its
  `SavedStateHandle`, so they are gone when Android closes the app in the background (the user types them again), and
  never on disk. They survive turning the phone (the ViewModel stays).
- They are passed to the job and to PdfBox, and to nothing else. Nothing logs them; the UI states' and events'
  `toString()` hide them, in case one is ever printed.
- After Done, the tool's screen is gone (Done replaces it, decision 008), and with it the passwords.

## Shared pieces changed
- `PdfTool.canUse(document)`: Remove password uses only locked PDFs, every other tool only PDFs without a password.
  `PdfTool.refusedNote` is each tool's note for a PDF it can't use. `PickPdfsUiState.refusedPdf` (was `lockedPdf`).
- `ToolJobFlow(fieldErrors)`: problems with what was typed (`WrongPassword`, `PasswordNotUsable`) become
  `ToolJobState.fieldError`, shown under the box instead of as a note at the bottom; `clearFieldError()` when the user
  types; a new start clears it too.
- `MadePdf.isLocked` and `DocumentRepository.addCreated(…, isLocked)`: a locked copy is marked locked in My PDFs.
- `PasswordField` (`:core:ui`) takes a `label`, the keyboard's `imeAction` and a `textStyle`.
- `PasswordField` also takes `onNext`, so Lock's first box can send the keyboard's Next to the second box.
- `PickedPdf` (the PDF at the top of a tool's screen) moved from Make PDF smaller to `feature/tools/PickedPdf.kt`, and
  shows a lock for a locked PDF (like My PDFs' rows).
- Done screen (`:feature:create`): `DoneActions(canPrint = !document.isLocked)`, and the Route ignores Print for a
  locked PDF too.

## Tests
- JVM: `WorkFolderPdfPasswordsTest` (10: names, locked in My PDFs, endings swapped, dated name, work folder deleted,
  empty password, wrong password saves nothing), `AppErrorsTest` (+1), `LockViewModelsTest` (12: both passwords
  needed, same twice locks, different ones say so, typing takes the note away, a password a PDF can't have under the
  box, other problems as notes, passwords not in `toString`, PDF gone; unlock waits for a password, wrong password
  under the box and tried again, nothing without a password, password not in `toString`), `ToolJobFlowTest` (+3),
  `PickPdfsViewModelTest` (+3: Lock refuses a locked PDF, Remove password lists only locked PDFs and refuses one from
  the phone without a password), `HomeViewModelTest` (+1).
- Instrumented (`:core:pdf`) `PdfLockerTest` (15) with the sample `locked_test123.pdf` (RC4-128, made by
  `core/pdf/src/androidTest/make_locked_sample.py`, not PdfBox; see `SOURCES.md`): locked PDFs open only with the
  password and are AES-256 rev 6, open in the app's viewer with it, Hindi password, the PDF itself doesn't change, an
  already locked PDF isn't locked again, an owner-only PDF gets a fresh lock, refused passwords, unlock with the user
  and the owner password, wrong passwords, lock then unlock.
- Instrumented (`:feature:tools`) `LockScreensTest` (12, with Next going to the second box), `PickPdfsScreenTest` (+2);
  (`:feature:create`) `DoneScreenTest` (+1: a locked PDF has no Print); (`:core:data`) `RoomDocumentRepositoryTest`
  (+1: a locked PDF the app made is kept as locked). All run on the `Pixel_6_Pro_API_33` emulator (the phone wasn't
  connected) with Gradle stopped and `am instrument`.
- **By hand on the emulator:** Home → Lock with password → Electricity bill.pdf → two different passwords ("not the
  same" under the second box) → fixed → Done key → Done screen "Electricity bill_locked.pdf, 2 pages · 1.8 MB", no
  Print (before the fix, Print closed the app) → Remove password lists only that PDF, with a lock → wrong password
  ("That password isn’t right…" under the box) → Show → right one → "Electricity bill_unlocked.pdf" with Print → the
  locked copy opens in the viewer with test123, both pages. Lock refuses the locked copy with its note. 200% font:
  the pick list, the Lock screen (it scrolls) and the warning fit.
- **Not checked yet:** the phone (OnePlus, Android 14), Hindi, TalkBack, Android 8–9, opening a locked copy in other
  apps (Chrome, Drive, Adobe), a 50-page PDF (the Milestone 4 check).
