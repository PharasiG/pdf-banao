# Questions for the owner

Questions that don't need an answer straight away (CLAUDE.md, "When to ask the owner").
For each one, Claude picked a safe default that is easy to change, so work didn't stop.
Answer them here or in chat at the milestone check. The next session then acts on the answers and moves them to "Answered".

Each question says: what was chosen for now, where (file or decision), and the other options.

## Open

None.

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
