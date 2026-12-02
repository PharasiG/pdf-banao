# 041 — Save to My PDFs, and the tools for a PDF from WhatsApp (question 14)

Decided on 2 Dec 2026. The owner answered question 14: "the option to save a external pdf and also use tools on it".

A PDF opened from another app ("Open with PDF Banao" or Share, from WhatsApp, the Files app, Chrome's downloads …) is
shown in the viewer. Most such apps let PDF Banao read it only while it is shown, so it usually can't be kept in My
PDFs (decision 020), and until now the viewer's Tools button didn't show for it (decision 036).

## Decision
For such a PDF, once it is open:
- A big **"Save to My PDFs"** button sits at the bottom of the viewer (PRD §7 style; Hindi "मेरी PDF में सेव करें").
  It saves a **copy** in `Documents/PDF Banao`, through the same saver as every new PDF, under the PDF's own name
  ("Admission form.pdf", or "Admission form (1).pdf" if that name is taken; a dated name if the other app gave none).
  While it saves, the button says "Saving to My PDFs…" with a turning circle; then the button goes away and a note
  says "Saved to My PDFs". The copy is first in My PDFs, like a PDF the app made.
- The **Tools** button shows too, with the same tools as for a PDF in My PDFs (a locked PDF: only Remove password).
  The list says "A copy is saved in My PDFs first." A tap on a tool saves the copy (the button at the bottom says
  "Saving to My PDFs…") and then opens the tool **on the copy**. Back from the tool returns to the viewer, where the
  PDF is now in My PDFs.
- Only when the user taps one of these: question 6 still holds, so **no copy is made by itself**.
- **The other app's file is only read**: never changed, moved or deleted.

Why this shape (the one the brief suggested):
- One clear button that says what it does, where the thumb is, and only for PDFs that need it. A Save button in the
  top bar would crowd the name, Tools and Share on a small phone with big text.
- Tools work exactly like for any PDF in My PDFs: every tool already opens a PDF by its id in My PDFs (decision 036),
  so it is the saved copy they work on. The other choice, letting each tool work on a PDF that isn't kept (question
  14's "about a day of work"), would change every tool and still leave nothing in My PDFs.
- A copy is the only way to keep it: WhatsApp's address stops working once the viewer closes.

### Small choices
- **The copy belongs to the app** (`source = Created`): it is in the app's folder, so it can get a new name and be
  deleted like the app's own PDFs. Deleting it deletes only the copy.
- **Not saved twice:** opening the same WhatsApp PDF again finds the saved copy (same name and size, decision 020), so
  Save doesn't show and the tools work on the copy at once. (If the copy got "(1)" because the name was taken, it isn't
  found and Save shows again; rare, and harmless.)
- **A locked PDF** is copied as it is, still locked (the password is never kept, ARCHITECTURE §8). My PDFs shows it as
  "Locked", and its only tool is Remove password, which asks for the password again.
- **Android 8 and 9** ask for the storage permission first, as every save does; after "Don't allow", a note says why it
  is needed, with a Settings button, and Save can be tapped again.
- If saving fails (phone full, the file gone), the note says what to do, nothing is left in the folder, and Save stays.
- A tool tapped while the copy is being saved opens on it once it is saved; a second tap on Save does nothing.
- The button waits for My PDFs to show the copy before it goes away (a few milliseconds), so it doesn't flash back and
  the Tools button stays.
- PDFs that Android lets the app keep (picked with "Open a PDF", or from an app that allows it) don't change: they are
  in My PDFs already.

## How
- `:core:data` `SaveToMyPdfs` (`WorkFolderSaveToMyPdfs`): `PdfFiles.copy(uri, file)` copies the other app's file into a
  work folder (`NewPdfSaver.makeAndSave`), the copy's pages are counted (`pagesUnlessLocked`, now shared with
  `DocumentRepository.addOpened`; a locked PDF has 0 pages and `isLocked`), and the saver puts it in the folder and My
  PDFs. A file that isn't a PDF fails before anything is saved; the work folder is always deleted.
- `ViewerViewModel`: `canSaveCopy` (from another app, not kept), `isSaving`, `isLocked` (opened with a password),
  `toolToOpen`, the permission and the notes. Events `SaveClick`, `ToolOpened`, `PermissionAsked`, `PermissionResult`,
  `AppSettingsClick`, `NoteShown`. `ToolClick` now always goes through the ViewModel: for a PDF in My PDFs it sets
  `toolToOpen` at once; otherwise it saves first.
- `ViewerRoute` opens `toolToOpen` once the screen is in front (`Lifecycle.withResumed`), so a copy saved while the
  user was in another app opens its tool when they come back, and a second quick tap can't open it twice.
- `ViewerTools.kt`: `toolsFor(isLocked)`, `SaveBar`, and the line under the tools' title. `ic_save` (Material Symbols
  Rounded "save").
- Strings (English + Hindi, marked `TODO review`, `docs/hindi-review.md` lines 340–344): "Save to My PDFs", "Saving to
  My PDFs…", "Saved to My PDFs", "A copy is saved in My PDFs first.", and the storage permission note for the viewer.

## Tests
- JVM: `WorkFolderSaveToMyPdfsTest` (6: copied under its own name with its pages; a name with characters files can't
  have; a dated name; a locked PDF stays locked; not a PDF saves nothing; a gone file says so), `ViewerViewModelTest`
  (33, 13 new: Save and the tools offered; not before it is open or when it can't be opened; not for a PDF already
  saved; save, "Saving", the note; no second save; a tool saves first then opens on the copy; a tool tapped while
  saving; a locked PDF; a failed save says why and can be tried again; Android 8 and 9 ask first; a refused
  permission).
- Instrumented: `ContentResolverPdfFilesTest` (+2: the copy has the same content and the file stays as it was; a gone
  file), `AndroidPdfRendererServiceTest` (+1: the copy's address opens, and a locked one asks for its password),
  `ViewerScreenTest` (+8), `ViewerAccessibilityTest` (+3: the button, saving, the tools list of a PDF from WhatsApp;
  light, dark, 200%).
- Results (2 Dec 2026, `Low_end_2GB_API_31`, 720 × 1280): `AndroidPdfRendererServiceTest` 12, `ContentResolverPdfFilesTest`
  + `RoomDocumentRepositoryTest` 30, all 29 viewer device tests pass. `spotlessCheck detekt lintDebug testDebugUnitTest
  assembleDebug assembleDebugAndroidTest` pass.
- By hand on the same emulator, with PDFs put in `Download`:
  - Files app → "Admission form.pdf" → Open with PDF Banao: the viewer showed Tools and "Save to My PDFs". Tools →
    "A copy is saved in My PDFs first." → Make PDF smaller: it opened on "Admission form.pdf, 3 pages · 39 kB". The
    copy was in `Documents/PDF Banao`, byte for byte the same as the file in `Download`, which was unchanged; My PDFs
    had it as the app's own PDF. Back: the viewer, without the Save button, with Tools.
  - "Bank statement.pdf" (locked, `test123`): the password, then Save to My PDFs → "Saved to My PDFs"; the copy is
    locked in My PDFs, and Tools offered only Remove password.
  - Opening "Admission form.pdf" from the Files app again: no Save button (the copy was found), Tools at once.
  - At 200% font size: the name, Tools, Share and the button all fit.
- **Not checked by hand yet:** a PDF from WhatsApp itself (the emulator has no WhatsApp), Android 8–9's permission.
