# 019 — The PDF viewer

Decided in task 3.3 (14 Nov 2026).

Tapping a PDF anywhere in the app (Done → Open, Recent PDFs on Home, My PDFs → Open) now opens it **inside the app**
instead of in another app (PRD F10). The viewer shows the PDF's name, a back arrow and **Share** at the top, the pages
one under the other, and a big **"Page 2 of 3"** button at the bottom.

## Kept simple (the 55–60-year-old yardstick)
- Pages scroll up and down like a list; nothing to learn.
- **Zoom:** pinch, or **double tap** a page (double tap again to go back). Each page zooms on its own and stays inside
  its own frame, so the pages around it don't get covered. Once zoomed in, the page is drawn again at twice the detail
  so small text is sharp.
- **"Page 2 of 3"** is a real button (48 dp+), not a small label: tapping it opens **Go to page**, a dialog with a
  number field ("1 to 12") and Go. A number outside the PDF does nothing.
- **Locked PDFs:** "This PDF is locked. Type its password to open it." with a password field, **Show/Hide**, and Open.
  A wrong password says "That password isn't right." in the same dialog. Cancel (or Back) leaves the viewer.
- A file that isn't a PDF, or is damaged: "This file can't be opened. It may not be a PDF, or it may be damaged."
- (Built on 27 Nov 2026: decision 036.) The PRD's **Tools** button (quick actions on this file) waits for the tools themselves (Milestone 4): an empty button
  now would only confuse.

## How
- `PdfRendererService.open(uri, password)` in `:core:pdf` returns an `OpenedPdf` (page count, each page's shape, and
  `render(index, widthPx)`). Android's `PdfRenderer` draws the pages, one at a time (a lock), on white.
- **Locked PDFs on every Android version:** `PdfRenderer` only takes passwords on Android 15+, so a locked PDF is unlocked
  with PdfBox (already in the app) into a copy in `cache/work/view-<id>/`. The copy is deleted when the viewer closes,
  and all of `cache/work/` is deleted when the app starts (in case Android closed the app). A wrong password leaves no
  copy behind. The password is only passed to the opening job: never kept in the screen state, saved or logged.
- Opening runs with `JobRunner`, so problems become the usual simple messages (`AppError.PdfLocked`,
  `WrongPassword`, `NotAPdf`). The open PDF is closed by a last `JobRunner` job when the screen is gone, so a PDF that
  finishes opening after the user left is closed too.
- Pages are drawn as big as the screen is wide (at most 2400 px), only for the pages on screen (`LazyColumn`).
- **Zoom library:** `net.engawapg.lib:zoomable` 2.16.0 (Apache 2.0, about 160 KB; it doesn't change the Compose
  version). It handles pinch, double tap, and passing the scroll to the list at a page's edge. Writing this by hand
  would be a lot of fiddly gesture code.
- "Open" no longer needs another app, so the "No app on your phone can open PDFs" message and its code are gone
  (`openPdfIntent` stays for task 3.4).
- `PasswordField` is in `:core:ui`, ready for Lock/Unlock PDF (task 4.x).

## Tests
- JVM: `ViewerViewModelTest` (11: opening and "Opening…", a locked PDF asks and opens with its password, a wrong
  password asks again, an empty password isn't tried, not a PDF, Go to page in and out of range, a page that can't be
  drawn stays white, no page drawn before the PDF is open, leaving closes the PDF).
- Instrumented on the `Pixel_6_Pro_API_33` emulator (Gradle stopped, `am instrument`): `AndroidPdfRendererServiceTest`
  (9, +5 with real PDFs: open and draw, a locked PDF asks, a wrong password leaves no copy, the right password opens it
  and closing deletes the copy, not a PDF), `ViewerScreenTest` (8), and the Done, Home and My PDFs screens (32) after
  "Open" changed.
- By hand on the emulator: made a 3-page PDF → Open → pages, name, Share, "Page 2 of 3"; double tap zoomed in and
  sharpened, stayed inside its frame, and zoomed back out.
- **Not checked by hand yet:** opening a locked PDF (instrumented only: the app can't open outside PDFs until task
  3.4), Go to page, Share from the viewer; the phone; Android 8–9.
