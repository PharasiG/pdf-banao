# 018 — My PDFs: what can be done with a PDF

Decided in task 3.2 (14 Nov 2026).

Each PDF in My PDFs has a **⋮ button** with a menu (PRD F9): **Open**, **Share**, **Change name**, **Save as**,
**Details**, **Delete** (red, at the end). A **long press** chooses PDFs: the top bar then says "2 selected" with a ✕,
taps choose or un-choose, and the bottom has two big buttons, **Delete** and **Share**. Back (or the ✕) stops choosing.
PRD F9 also lists Join for chosen PDFs: that comes with the Join tool (task 4.x).

## Kept simple (the 55–60-year-old yardstick)
- Every action for one PDF is in its ⋮ menu, each with an icon and words (PRD §3.3), so nobody has to discover the long
  press; the long press is only for doing several at once.
- PRD §7's words: "Change name", not "Rename".
- Change name uses the same dialog as making a PDF (the name selected, the keyboard open, ".pdf" shown after it),
  with Save instead of Make PDF. It moved from `:feature:create` to `:core:ui` (`PdfNameDialog`) to be shared. A name
  with nothing left after removing the characters files can't have ("???") keeps the old name. A taken name gets
  " (1)", like when saving (decision 007).
- Delete always asks first (PRD §3.6), naming the PDF: "Delete this PDF? “Bills.pdf” will be deleted from your phone.
  You can't get it back." For several: "Delete 3 PDFs?". Delete is red. After it: "1 PDF deleted".
- Details is a short dialog: pages and size, "Made on 12 Nov 2026", and "Saved in Documents › PDF Banao".

## How
- `PdfFolder.rename` and `PdfFolder.delete`: on Android 10+ through MediaStore (the address stays the same; Android
  renames the file on disk); on Android 8–9 by moving or deleting the file (the address changes, so the list stores the
  new one). Only a file name from the address is used, so an address can't point outside `Documents/PDF Banao`.
- `DocumentRepository.rename` and `.delete` change the file and the list together; a file already gone outside the
  app just leaves the list.
- Rename, delete and Save as run with `JobRunner`, so problems become the usual simple messages.
- Sharing several PDFs: Android's share menu with all of them as files (`sharePdfsIntent`).
- Only PDFs the app made are in the list so far, so deleting deletes the file. PDFs opened from elsewhere (task 3.4)
  will need a choice there: remove them from the list only, or delete the file too.

## Tests
- JVM: `LibraryViewModelTest` (18, +11: change name, a name with nothing left, a problem shown, delete asks first,
  cancel, choosing with a long press and taps, deleting the chosen PDFs together, a chosen PDF deleted outside the app,
  Save as, a "save to" result with nothing asked, details).
- Instrumented on the `Pixel_6_Pro_API_33` emulator (Gradle stopped, `am instrument`): `RoomDocumentRepositoryTest`
  (+5), `MediaStorePdfFolderTest` (+3) and `LegacyPdfFolderTest` (+3) with real files (rename, a taken name, delete and
  delete again), `LibraryScreenTest` (14, +8: the menu's six actions, Change name, the delete questions, details, long
  press, choosing, Back while choosing), and the create feature's screens (48) after the name dialog moved.
- By hand on the emulator: ⋮ menu; Change name "Bijli bill" → "Electricity bill" (also renamed in
  `Documents/PDF Banao`); long press → "1 selected" → Delete → the question named the PDF → the file was gone and
  "1 PDF deleted" showed.
- **Not checked by hand yet:** Share (one and several), Save as, Details; and Android 8–9.
