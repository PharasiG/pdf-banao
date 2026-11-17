# 028 — Hindi pass (task 5.1)

Decided in task 5.1 (16 Nov 2026).

PRD F17: English and Hindi; "Hindi text must be reviewed by a native speaker before release". Task 5.1: all strings
translated, `TODO review` removed after a native speaker checks them, no text cut off in Hindi.

## What was checked
- **Every text has its Hindi** (262 of them; `app_name` and the few marked `translatable="false"` aside), and every
  `%1$d` / `%1$s` the English has is in the Hindi too. Checked with a script over both `strings.xml` files.
- **Read through, English next to Hindi**, for meaning, PRD §7's words, and the same word for the same thing:
  - "PDF" is feminine everywhere ("आपकी PDF"), except Settings said "नए PDF" / "हर नया PDF … होगा": now "नई PDF" /
    "हर नई PDF … होगी".
  - Buttons are "दबाएँ" (press) and things on screen (pages, PDFs) "टैप करें" (tap). Three hints said "… पर टैप
    करें" for a button ("आगे", "फ़ोन से चुनें"): now "“आगे” दबाएँ", "“फ़ोन से चुनें” दबाएँ".
  - Where one and several need different Hindi verbs, they now have their own lines: several PDFs saved
    ("…फ़ोल्डर में सेव हुईं", `saved_pdfs_saved_in`; it reused the one-PDF line "…सेव हुई"), and one photo saved
    ("…सेव हुई", "आप इसे…", `saved_photo_where`/`saved_photo_gallery`; it used the several-photos lines). The
    English for one photo says "see it" instead of "see them".
- **Every screen in Hindi at 200% font size on a 360 dp wide screen** (a cheap phone's width; the Pixel 6 Pro
  emulator with its display density set to 640 for the check, then put back), with the app's own language switch:
  Home, Settings, My PDFs (list, menu, Details, Delete and Change name questions, selecting), the viewer (Go to page,
  password), Photos to PDF (Arrange pages, the page sheet, Crop, PDF options, the leave question, Name, Done), ID
  card, and every tool with its sheets and end screens ("PDFs saved", "photos saved"). Found and fixed:
  - **File sizes were in Hindi letters** ("141 केबी", "1.8 एमबी"): Android's own formatter writes them in the phone's
    language, but PRD §7 keeps "KB" and "MB" in English, and Make PDF smaller already said "200 kB से कम".
    `formatFileSize` now writes the number like Android does (the same rounding; checked on the emulator against
    Android's own for 21 sizes) with "B", "kB", "MB", "GB" always in English (`fileSizeText` in
    `core/ui/.../text/FileSize.kt`).
  - **The Crop screen's title was cut** ("पेज 1 क्रॉप…"): it may now use two lines, like the tools' titles.
  - **Make PDF smaller's "Other size" box was squeezed** next to kB / MB, and its hint stood one word per line: kB /
    MB now go under the box when they would leave it narrower than 140 dp (`BoxWithUnits`, a small layout that
    measures kB / MB first). On a 360 dp phone (most cheap phones) that is at every font size, which reads better
    than the old 100 dp box with its hint on three lines; on wider phones they stay side by side at the normal size.
    (A `FlowRow` was tried first, but it breaks lines by the box's natural width, hint included; the screen test
    caught it.)
  Everything else fits; some buttons use two lines at 200% ("और जोड़ें", "PDF बनाएँ", "शेयर करें"), which reads fine.
  A PDF's own name can still end in "…" in a list or the viewer's title, which is fine for a file name.

## Still to do: a native speaker's check
The Hindi stays marked `TODO review` until a native speaker has read it (PRD F17). To make that easy,
`docs/hindi-review.md` lists every text, numbered, English next to Hindi, with what each is for and what to check;
the reviewer answers with line numbers and a better Hindi, or "all fine". Open question 10 asks who does it. Task
5.1 is ticked only after that.

## Tests
- JVM: `FileSizeTest` (4: Android's way of writing sizes, half rounds up, the units stay English in Hindi, the
  number in the language's way).
- Instrumented: `FileSizeAndroidTest` (2: exactly Android's own in English for 21 sizes; Hindi keeps "kB" where
  Android's own doesn't), with the screens whose text or sizes changed: `MakeSmallerScreenTest`,
  `SavedPdfsScreenTest`, `SavedPhotosScreenTest`, `PdfToPhotosScreenTest`, `TakeOutPagesScreenTest` (23),
  `DoneScreenTest` + `ArrangePagesScreenTest` (50), `LibraryScreenTest` (22). All pass on the Pixel 6 Pro emulator
  and on the low-end one (360 × 640 dp). Two tests tapped things a small screen shows only after scrolling (MB under
  the box; page 3 on the second row of 2): they now scroll to MB and tap page 2.
