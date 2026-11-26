# Questions for the owner

Questions that don't need an answer straight away (CLAUDE.md, "When to ask the owner").
For each one, Claude picked a safe default that is easy to change, so work didn't stop.
Answer them here or in chat at the milestone check. The next session then acts on the answers and moves them to "Answered".

Each question says: what was chosen for now, where (file or decision), and the other options.

## Open

### 10. Who checks the Hindi? (task 5.1)
- **Chosen for now:** the Hindi stays marked `TODO review` and task 5.1 stays open until someone whose first
  language is Hindi has read it. Everything else for 5.1 is done (decision 028).
- **Where:** `docs/hindi-review.md`: every text numbered, English next to Hindi, with what to check. Answer with line
  numbers and a better Hindi (like "57: …"), or "all fine"; then the `TODO review` marks come out.
- **Other options:** you check it yourself on the phone (Settings → हिन्दी, then use every screen; easier but misses
  rare messages like errors); or a family member or friend in the target age group reads the list (best: they are
  the users).
- **Owner (27 Nov 2026):** later; remind again, with question 12. The list now has 277 lines (277: "Putting your photos
  in order…", from question 11).

### 12. Which email address should "Send feedback" write to? (task 5.5)
- **Chosen for now:** none, so Settings doesn't show "Send feedback" yet. Everything else is built: it opens the
  phone's email app with "PDF Banao feedback" as the subject and the app's and Android's versions under the message.
- **Where:** `FEEDBACK_EMAIL` in `feature/settings/.../AboutThisApp.kt` (decision 032). Setting it shows the button.
- **Other options:** your own address (it becomes public: anyone with the app can see it in their email app); a new
  address only for the app (for example a new Gmail), which keeps your own private; or no feedback by email (people
  can still review on Play Store).
- **Owner (18 Nov 2026):** leave it for now; ask again later, with the other open questions. Needed before release
  (Milestone 6), and before task 5.5 is ticked.
- **Owner (27 Nov 2026):** keep "Send feedback"; the address comes later. Claude suggested names for a new Gmail used
  only for the app (in chat). Until the address is set, the button stays hidden: with no address it would open an
  email with nobody to send it to.

### 14. Tools for a PDF opened from WhatsApp (task 5b.5)
- **Chosen for now:** the viewer's new **Tools** button shows only for PDFs in My PDFs. A PDF opened from WhatsApp
  (or the Files app) usually isn't kept there (question 6), so it has no Tools button; people can still use Home →
  the tool → "Pick from your phone".
- **Where:** `ViewerUiState.tools` in `feature/viewer` (decision 036).
- **Other options:** let the tools work on such a PDF while it is open, without keeping it in My PDFs (the new PDF the
  tool makes is saved and kept as usual; about a day of work, because every tool now finds its PDF in My PDFs); or
  keep a copy of every PDF opened from another app (you said no to this in question 6).

## Answered

### 11. In which order should photos come from Android's older file picker? (task 5.3)
- **Answer (owner, 27 Nov 2026):** on phones without a photo picker (some Android 8–10 phones), the picked photos are
  put in the order they were **taken**, oldest first, so pages photographed one after another come out in page order.
  For that moment, Arrange pages says "Putting your photos in order…". Phones with a photo picker keep the tap order.
- **Where:** `PickedPhotoOrder` (`core/data/.../PickedPhotoOrder.kt`), used by `ArrangePagesViewModel`
  (`feature/create/.../arrange/`) and by "Add photos" in Join PDFs and Arrange PDF pages (decision 030). Done.

### 13. Is the new app icon right? (task 5.5)
- **Answer (owner, 27 Nov 2026):** keep it as it is: a white page with a small photo and "PDF" on it, on the app's
  blue, with the theme's marigold in the photo. The splash screen shows the same.
- **Where:** `app/src/main/res/drawable/ic_launcher_foreground.xml` (and `ic_launcher_monochrome.xml`, `ic_splash.xml`,
  the blue in `values/ic_launcher_background.xml`); decision 032. Nothing to change.

### 9. Where do the photos go when the same PDF is turned into photos again? (task 4.7)
- **Answer (owner, 27 Nov 2026):** a **new folder each time**: the first time `Pictures/PDF Banao/Bills/`, the next
  time `Pictures/PDF Banao/Bills (1)/`, like PDFs get "Bills (1).pdf". Nothing gets mixed up or deleted.
- **Where:** `PdfNames.unique(…, extension = "")` in `MediaStorePhotoFolder` / `LegacyPhotoFolder`
  (`core/data/.../`, decision 027). Nothing to change.

### 8. Should Lock with password ask for a password of a certain length? (task 4.6)
- **Answer (owner, 27 Nov 2026):** **no rule**: any password of at least 1 character, typed twice. Typing it twice
  catches slips, and a forgotten password would lock the file for good.
- **Where:** `LockUiState.canStart` in `feature/tools/.../lock/LockViewModel.kt` (decision 026). Nothing to change.

### 7. Which choice should Make PDF smaller start with? (task 4.5)
- **Answer (owner, 27 Nov 2026):** keep **Medium** (150 DPI, JPEG 60): clearly smaller and still good to read and
  print. "Under 200 kB" is one tap away for portals that need it.
- **Where:** `MakeSmallerUiState.option` in `feature/tools/.../smaller/MakeSmallerViewModel.kt` (decision 025).
  Nothing to change.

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
