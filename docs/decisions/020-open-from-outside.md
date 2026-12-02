# 020 — Opening PDFs from outside the app

Decided in task 3.4 (14 Nov 2026).

PDF Banao can now open PDFs that aren't its own (PRD F9, F10):
- **"Open with PDF Banao"**: tapping a PDF in WhatsApp, the Files app, Chrome's downloads and so on offers PDF Banao.
- **"Share → PDF Banao"** for one PDF.
- **"Open a PDF"**: a big button at the bottom of My PDFs opens Android's own "open" screen to pick a PDF on the phone.

Each one opens the PDF in the viewer (decision 019), on top of the screen shown (Home when the app wasn't open), the
same way shared photos open on Arrange pages (decision 013). Back goes to that screen, and Back again to the other app.

## Which PDFs stay in My PDFs
- A PDF picked with **"Open a PDF"** is added to My PDFs and stays there: Android lets the app keep opening files picked
  in its "open" screen (`takePersistableUriPermission`, docs/ARCHITECTURE.md §5). The file stays where it is; nothing
  is copied.
- A PDF opened **from another app** is added only if that app lets PDF Banao keep opening it. Most apps (WhatsApp, the
  Files app) give permission only while the PDF is open, so such a PDF is shown but not kept: it would vanish from the
  list the next time the app checks the files. The owner chose not to keep a copy instead
  (question #6 in `docs/QUESTIONS.md`, answered 15 Nov 2026).
  (2 Dec 2026, question 14, decision 041: the user can now **choose** to keep a copy with "Save to My PDFs" in the
  viewer, or by tapping a tool; still never by itself.)
- The same PDF isn't added twice: the same address, or the same name and size (a PDF the app made, picked through the
  Files app, has another address but is the same file).
- A **locked** PDF is added with "Locked · 90 kB" instead of its pages: they can't be counted without the password, and
  the password is never kept (ARCHITECTURE §8).

## What can be done with them (kept simple)
- **Delete only takes them off the list** ("Remove from list"; confirmed by the owner, question #5).
  The app never deletes a file it didn't make. The question says so: "Remove
  from My PDFs? “Statement.pdf” stays on your phone. It is only taken off this list." The button isn't red. When the
  chosen PDFs are a mix, the delete question says what happens to each.
- **No "Change name"** for them: renaming another app's file can break that app (WhatsApp, a bank app) and isn't
  possible for many of them. Share, Save as and Details work as for the app's own PDFs. Details says "Added on 14 Nov
  2026" and no folder.
- (Built on 27 Nov 2026: decision 036.) **The PRD's quick tools menu** (share-in "with quick tools menu", and the viewer's Tools button) waits for the tools
  (Milestone 4), as in decision 019.
- Several PDFs shared at once aren't taken yet: that is for Join PDFs (Milestone 4).

## How
- `:app` `sharedPdf(intent)`: `ACTION_VIEW` or `ACTION_SEND` of `application/pdf` (asking the other app for the type
  when only the address was given). Like photos, only other apps' `content://` addresses: never `file://`, never the
  app's own files. Not when opened again from the recent apps (the permission is gone by then).
- Manifest: one more intent filter (VIEW + SEND, `application/pdf`). No new permission.
- `DocumentRepository.addOpened(uri)`: counts the pages first (a file that isn't a PDF fails before anything is kept),
  then `PdfFiles.keep(uri)`, then a `documents` row with `source = Imported` (the column was there since task 3.1; no
  database change). `delete` gives the permission back (`PdfFiles.letGo`) instead of deleting the file.
- The viewer, for a PDF from another app, looks up its name (the other app gives it) and calls `addOpened` in a
  `JobRunner` job; a failure there doesn't show a message, the viewer's own opening says what's wrong.
- `PdfDocumentInfo.isImported`; `pagesAndSize()` in `:core:ui` for the row and Details.
- "Open a PDF" is an `ExtendedFloatingActionButton` with its icon and text as content: the version with `text = {…}`
  hides the text from TalkBack (it would say only "Button"). The screen test found this.
- Home's My PDFs card now says "See your PDFs" (it said "See the PDFs you made").

## Tests
- JVM: `LibraryViewModelTest` (+5: a picked PDF is added then opened, one that can't be kept or opened says so, removing
  says "removed", a mix says "deleted"), `ViewerViewModelTest` (+4: a PDF from the list isn't added again, a PDF from
  another app is kept and gets its name, one that can't be kept still gets its name, a file that isn't a PDF says why).
- Instrumented on the `Pixel_6_Pro_API_33` emulator (Gradle stopped, `am instrument`): `RoomDocumentRepositoryTest`
  (+9: added with its name, pages and date; locked; Android doesn't let it be kept; not a PDF; gone; not twice; a PDF
  the app made through the Files app; removing only takes it off the list; no new name), `ContentResolverPdfFilesTest`
  (+1: a file no app allowed to keep isn't kept), `SharedPdfTest` (8), `SharedPhotosTest` (7), `LibraryScreenTest`
  (22, +8), `ViewerScreenTest` (8).
- By hand on the emulator, with two PDFs put in `Download` (a locked one with password `test123`, made by a small
  script):
  - My PDFs → "Open a PDF" → Android's "open" screen showed only PDFs → "Shop bill.pdf" opened in the viewer → Back:
    it was first in My PDFs with its first page. Its menu had no Change name and "Remove from list" → "Remove from My
    PDFs?" → Remove → "1 PDF removed from My PDFs", and the file was still in `Download`.
  - Files app → `Download` → "Bank statement.pdf" → "Open with": PDF Banao was offered → the viewer showed its name
    and asked for the password → a wrong one said "That password isn't right" → `test123` opened it → Go to page 3
    worked → Back went to PDF Banao's Home (the unlocked copy was deleted), and Back again to the Files app. The Files
    app didn't let PDF Banao keep it, so it wasn't added to My PDFs (question #6).
- **Not checked by hand yet:** "Share → PDF Banao" of a PDF (the intent is tested), a PDF from WhatsApp, the phone,
  Android 8–9.
