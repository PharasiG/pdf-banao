# Questions for the owner

Questions that don't need an answer straight away (CLAUDE.md, "When to ask the owner").
For each one, Claude picked a safe default that is easy to change, so work didn't stop.
Answer them here or in chat at the milestone check. The next session then acts on the answers and moves them to "Answered".

Each question says: what was chosen for now, where (file or decision), and the other options.

## Open

### 1. How should a second PDF with the same name be named? (task 1.4)
- **Chosen for now:** `Bills (1).pdf`, `Bills (2).pdf`: with a space, like Android's Files app, Windows and Chrome.
- **Where:** `PdfNames.unique` in `core/data/.../PdfNames.kt` (decision 007).
- **Other options:** `Bills(1).pdf` or `Bills_1.pdf`, with no space. Some upload portals dislike spaces, but the user's
  own name can have spaces anyway, and only the default name (`PDF_Banao_16-Oct-2026_14-30`) avoids them.

### 2. WhatsApp and WhatsApp Business on the same phone (task 1.5)
- **Chosen for now:** two buttons on the Done screen, "Share on WhatsApp" and "Share on WhatsApp Business". With only one
  of them installed, there is only that button; with neither, none.
- **Where:** `DoneActions` in `feature/create/.../done/DoneParts.kt`, `WhatsAppApps` in `:core:data` (decision 008).
- **Other options:** one "Share on WhatsApp" button that always opens normal WhatsApp; or one button that asks which
  WhatsApp to use.

### 3. Where does "Make another PDF" go? (task 1.5)
- **Chosen for now:** back to Home, the same as the phone's Back button.
- **Where:** `DoneRoute` and `PdfBanaoNavHost` (decision 008).
- **Other options:** open the photo picker straight away (one tap fewer for photos, but wrong for someone who wants to
  scan next, once Scan exists).

## Answered
None yet.
