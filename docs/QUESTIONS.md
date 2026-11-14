# Questions for the owner

Questions that don't need an answer straight away (CLAUDE.md, "When to ask the owner").
For each one, Claude picked a safe default that is easy to change, so work didn't stop.
Answer them here or in chat at the milestone check. The next session then acts on the answers and moves them to "Answered".

Each question says: what was chosen for now, where (file or decision), and the other options.

## Open

### 5. Should Delete on a PDF opened from elsewhere only take it off My PDFs? (task 3.4)
- **Chosen for now:** yes. For a PDF that came from "Open a PDF" (or another app), the menu says **"Remove from
  list"**, and the question says the file stays on the phone. The app never deletes a file it didn't make.
- **Where:** `RoomDocumentRepository.delete` in `core/data/.../DocumentRepository.kt`, the menu and question in
  `feature/library/.../LibraryParts.kt` (decision 020).
- **Other options:** delete the file too, like for PDFs the app made (risky: it could be someone's only copy of a bank
  statement); or ask each time "Only remove from the list / Delete from phone" (one more choice to understand).

### 6. Should a PDF opened from WhatsApp be kept in My PDFs? (task 3.4)
- **Chosen for now:** it opens in the viewer but is only kept in My PDFs if the other app allows it. WhatsApp and the
  Files app usually don't: Android lets PDF Banao read the file only while it is open. PDFs picked with "Open a PDF"
  in My PDFs are always kept.
- **Where:** `DocumentRepository.addOpened` and `ViewerViewModel` (decision 020).
- **Other options:** save a copy into `Documents/PDF Banao` so it is always in My PDFs (uses phone space; a second copy
  of the same file); or show a "Keep in My PDFs" button in the viewer that saves such a copy only when asked.

## Answered

### 4. Can an ID card PDF be made with only the front? (task 2.6)
- **Answer (owner, 11 Nov 2026, Milestone 2 check):** yes. The back stays optional ("Leave it empty if the back has
  nothing on it"); the front then sits alone in the middle of the page.
- **Where:** `IdCardUiState.canMakePdf` in `feature/create/.../idcard/IdCardViewModel.kt` (decision 014). Nothing to
  change.

### 1. How should a second PDF with the same name be named? (task 1.4)
- **Answer (owner, 6 Nov 2026, Milestone 1 check):** keep `Bills (1).pdf`, `Bills (2).pdf`, with a space.
- **Where:** `PdfNames.unique` in `core/data/.../PdfNames.kt` (decision 007). Nothing to change.

### 2. WhatsApp and WhatsApp Business on the same phone (task 1.5)
- **Answer (owner, 6 Nov 2026):** yes, two buttons, "Share on WhatsApp" and "Share on WhatsApp Business".
- **Where:** `DoneActions` in `feature/create/.../done/DoneParts.kt` (decision 008). Nothing to change.

### 3. Where does "Make another PDF" go? (task 1.5)
- **Answer (owner, 6 Nov 2026):** Home is good.
- **Where:** `DoneRoute` and `PdfBanaoNavHost` (decision 008). Nothing to change.
