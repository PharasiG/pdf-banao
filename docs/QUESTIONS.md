# Questions for the owner

Questions that don't need an answer straight away (CLAUDE.md, "When to ask the owner").
For each one, Claude picked a safe default that is easy to change, so work didn't stop.
Answer them here or in chat at the milestone check. The next session then acts on the answers and moves them to "Answered".

Each question says: what was chosen for now, where (file or decision), and the other options.

## Open

### 7. Which choice should Make PDF smaller start with? (task 4.5)
- **Chosen for now:** **Medium** (150 DPI, JPEG 60): clearly smaller and still good to read and print. One tap
  changes it.
- **Where:** `MakeSmallerUiState.option` (default) in `feature/tools/.../smaller/MakeSmallerViewModel.kt`
  (decision 025).
- **Other options:** start with **Under 200 kB** (the commonest portal limit, but it can turn text into pictures);
  or **remember the last choice** (handy for someone who always uploads to the same portal, but one more thing that
  changes by itself).

### 8. Should Lock with password ask for a password of a certain length? (task 4.6)
- **Chosen for now:** **no rule**: any password of at least 1 character, typed twice. PRD F15 doesn't say; a rule is
  one more thing to explain, and the owner of the file picks how safe it must be.
- **Where:** `LockUiState.canStart` in `feature/tools/.../lock/LockViewModel.kt` (decision 026).
- **Other options:** at least **4** characters (stops a 1-letter slip, still easy for older users); at least **6**
  (safer, but some people will pick something they then forget, and nobody can open the file then).

### 9. Where do the photos go when the same PDF is turned into photos again? (task 4.7)
- **Chosen for now:** a **new folder each time**: the first time `Pictures/PDF Banao/Bills/`, the next time
  `Pictures/PDF Banao/Bills (1)/`, like PDFs get "Bills (1).pdf". In the Gallery each time is its own album, and the
  photos keep simple names ("Bills_page_1.jpg").
- **Where:** `PdfNames.unique(…, extension = "")` in `MediaStorePhotoFolder` / `LegacyPhotoFolder`
  (`core/data/.../`, decision 027).
- **Other options:** the **same folder** every time (one "Bills" album; photos made again get names like
  "Bills_page_1 (1).jpg" and sit next to the old ones); or **replace** the old photos (simplest Gallery, but the app
  would delete photos the user may have edited or still needs).

### 10. Who checks the Hindi? (task 5.1)
- **Chosen for now:** the Hindi stays marked `TODO review` and task 5.1 stays open until someone whose first
  language is Hindi has read it. Everything else for 5.1 is done (decision 028).
- **Where:** `docs/hindi-review.md`: every text numbered, English next to Hindi, with what to check. Answer with line
  numbers and a better Hindi (like "57: …"), or "all fine"; then the `TODO review` marks come out.
- **Other options:** you check it yourself on the phone (Settings → हिन्दी, then use every screen; easier but misses
  rare messages like errors); or a family member or friend in the target age group reads the list (best: they are
  the users).

### 11. In which order should photos come from Android's older file picker? (task 5.3)
- **What happens:** on phones without Google's photo picker (some Android 8–10 phones; both test emulators), "Photos
  to PDF" opens Android's file picker. It gives the photos in its own list order (usually newest first), not the order
  they were tapped: tapping photos 100, 99, 86 made pages 99, 100, 86. Pages can be dragged into place, but 30 pages
  in reverse is a lot of dragging. Phones with Google's photo picker keep the tap order (decision 004).
- **Chosen for now:** nothing changed: the order Android's file picker gives.
- **Where:** `SelectedPhotosViewModel` / `ArrangePagesViewModel` (`feature/create/.../arrange/`), decision 030.
- **Other options:** when the phone has no photo picker, put the photos in the order they were **taken**, oldest first
  (pages photographed one after another come out in page order; Claude's suggestion); or by **file name** (for camera
  photos, nearly the same).

### 12. Which email address should "Send feedback" write to? (task 5.5)
- **Chosen for now:** none, so Settings doesn't show "Send feedback" yet. Everything else is built: it opens the
  phone's email app with "PDF Banao feedback" as the subject and the app's and Android's versions under the message.
- **Where:** `FEEDBACK_EMAIL` in `feature/settings/.../AboutThisApp.kt` (decision 032). Setting it shows the button.
- **Other options:** your own address (it becomes public: anyone with the app can see it in their email app); a new
  address only for the app (for example a new Gmail), which keeps your own private; or no feedback by email (people
  can still review on Play Store).
- **Owner (18 Nov 2026):** leave it for now; ask again later, with the other open questions. Needed before release
  (Milestone 6), and before task 5.5 is ticked.

### 13. Is the new app icon right? (task 5.5)
- **Chosen for now:** a white page with a small photo and "PDF" on it, on the app's blue, with the marigold of the app's
  theme in the photo: it says "photos become a PDF" without words in any language. The splash screen shows the same.
- **Where:** `app/src/main/res/drawable/ic_launcher_foreground.xml` (and `ic_launcher_monochrome.xml`, `ic_splash.xml`,
  the blue in `values/ic_launcher_background.xml`); decision 032.
- **Other options:** "PDF बनाओ" written on it (but small text is hard to read at icon size); a red background like many
  PDF apps (stands out less among them); a camera on the page (but most PDFs are made from photos already taken).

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
