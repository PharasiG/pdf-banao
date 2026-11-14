# Questions for the owner

Questions that don't need an answer straight away (CLAUDE.md, "When to ask the owner").
For each one, Claude picked a safe default that is easy to change, so work didn't stop.
Answer them here or in chat at the milestone check. The next session then acts on the answers and moves them to "Answered".

Each question says: what was chosen for now, where (file or decision), and the other options.

## Open

None.

## Answered

### 5. Should Delete on a PDF opened from elsewhere only take it off My PDFs? (task 3.4)
- **Answer (owner, 15 Nov 2026):** yes. Its menu says **"Remove from list"**, the question says the file stays on the
  phone, and the app never deletes a file it didn't make.
- **Where:** `RoomDocumentRepository.delete` in `core/data/.../DocumentRepository.kt`, the menu and question in
  `feature/library/.../LibraryParts.kt` (decision 020). Nothing to change.

### 6. Should a PDF opened from WhatsApp be kept in My PDFs? (task 3.4)
- **Answer (owner, 15 Nov 2026):** no copy is made. A PDF opened from another app shows in the viewer and is kept in My
  PDFs only if that app allows it (WhatsApp and the Files app usually don't). PDFs picked with "Open a PDF" in My PDFs
  are always kept.
- **Where:** `DocumentRepository.addOpened` and `ViewerViewModel` (decision 020). Nothing to change.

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
