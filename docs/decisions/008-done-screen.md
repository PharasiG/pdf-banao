# 008 — The Done screen

Decided in task 1.5 (6 Nov 2026).

After the PDF is saved (decision 007), the **Done screen** opens (PRD F6): a big tick, "Your PDF is saved", the
file name, "12 pages · 2.4 MB" and "Saved in Documents › PDF Banao". Under that, one big button per line:
**Share on WhatsApp** (only if WhatsApp is on the phone), **Share**, **Open**, **Save as**, **Print** and
**Make another PDF**.

## Its own screen, found by the PDF's id
Decision: the Done screen is its own navigation step, `DoneDestination(documentId)` in `:feature:create`. Its
ViewModel reads the PDF from My PDFs by that id.
Why:
- After Android closes the app in the background, the screen comes back with the right PDF (the id is saved with
  the navigation step, like the photo list in decision 004).
- PRD §5 says every tool ends on a Done screen. Tools (Milestone 4) live in `:feature:tools`, which can't use
  `:feature:create`, but the app's navigation can open this screen for any PDF in My PDFs. ARCHITECTURE §3 listed
  `DoneScreen` among `:core:ui`'s shared pieces; since this is a whole screen with a ViewModel, it is in
  `:feature:create` (ARCHITECTURE updated). If a tool needs a different Done screen (PDF to photos), the drawing
  parts can move to `:core:ui` then.

## Back goes to Home
Decision: opening the Done screen closes the Selected photos screen. The phone's Back button and
**Make another PDF** both go to Home.
Why: the PDF is saved. Going back to the photos would only invite making the same PDF twice ("Bills (1).pdf").
Home is where every way of making a PDF starts (photos, scan, ID card).
Other options we looked at: Make another PDF opening the photo picker straight away (one tap fewer, but wrong for
someone who wants to scan next). It's in `docs/QUESTIONS.md`.

## The buttons
- **Order**: WhatsApp first, because that is where most of our users send PDFs (PRD §2). It is the main (filled)
  button. Without WhatsApp, Share is the main button. Open, Save as, Print and Make another PDF are outlined.
  Every button has an icon and a text label (PRD §3), is full width and at least 56 dp tall, and the text wraps,
  so it works at 200% font size and with long Hindi words. The screen scrolls when it doesn't fit.
- **Share on WhatsApp** is shown only if WhatsApp can receive a PDF. Since Android 11 an app can only see the
  other apps it names in its manifest, so `:core:data`'s manifest has `<queries>` for `com.whatsapp` and
  `com.whatsapp.w4b` (WhatsApp Business). No permission to see all apps is needed.
  The PDF goes to WhatsApp as a file (`ACTION_SEND` with `EXTRA_STREAM`), so WhatsApp sends it as a document,
  not a link (PRD F6). If WhatsApp was removed in the meantime, Android's share menu opens instead.
- **WhatsApp Business**: shop owners (Ramesh in PRD §2) often have both apps. If both are on the phone, there are
  two buttons, "Share on WhatsApp" and "Share on WhatsApp Business". It's in `docs/QUESTIONS.md`.
- The WhatsApp buttons use a chat-bubble icon, not WhatsApp's logo, which belongs to WhatsApp. (Changed on 27 Nov
  2026: they show WhatsApp's own icon from the phone, decision 033.)
- **Share** opens Android's share menu, titled "Share PDF".
- **Open** opens the PDF in a PDF viewer app. If the phone has none, a note says so and suggests Share.
  Task 3.3/3.4 brings the app's own viewer.
- **Save as** opens Android's "save to" screen (`CreateDocument`), with the PDF's name filled in (PRD §7 word:
  "Save as", not "Export"). The copy runs as a `JobRunner` job. While it runs, the button says "Saving…" and can't
  be tapped twice. Then a note says "A copy of your PDF was saved." If it fails, the new (empty) file is deleted
  again where the place allows it, and the usual problem message shows. The copy is not added to My PDFs: My PDFs
  keeps the one in `Documents/PDF Banao`.
- **Print** opens Android's print screen (`PrintManager`). The PDF is handed over as it is, nothing is redrawn,
  and the print screen picks the pages and paper itself. On the emulator, "Save as PDF" works as a printer.

## Who does what
- `:core:data`: `PdfIntents.kt` makes the messages for Share, WhatsApp and Open. Each one lets the other app read
  only this PDF (`FLAG_GRANT_READ_URI_PERMISSION`, with the PDF also in `ClipData`). The address is the MediaStore
  one (Android 10+) or the FileProvider one (Android 8–9, decision 007), so no file is copied for sharing.
  `PdfPrinting.kt` is the print helper. `WhatsAppApps` says which WhatsApp apps are there. `SaveAs` makes the copy.
- `DoneViewModel` holds the PDF, the WhatsApp apps, the Save as job and the notes. `DoneRoute` starts the other
  apps (it needs the Activity). Taps that only open another app are `DoneEvent`s that the Route handles, like
  `BackClick` in decision 004.
- No `INTERNET` permission was added (checked in the final manifest).

## Tests
- JVM: `DoneViewModelTest` (the PDF, a PDF gone from My PDFs, WhatsApp buttons, Save as with its notes and errors).
- Instrumented: `DoneScreenTest` (what it shows, each button, Save as busy, notes), `PdfIntentsTest` and
  `ContentResolverSaveAsTest` in `:core:data`.
- Results (6 Nov 2026): all 122 JVM tests pass (`DoneViewModelTest` 10 new). Instrumented on the
  `Pixel_6_Pro_API_33` emulator: `:core:data` 19 (6 new) and `:feature:create` 34 (`DoneScreenTest` 10 new). All
  pass. `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug` pass.
- Checked by hand in the real app on the emulator, with Android's real photo picker:
  - 4 photos, named "Ration card" → Done screen with the tick, "Ration card.pdf", "4 pages · 779 kB" and the folder.
    The keyboard's Done key works in the name box.
  - **WhatsApp is not installed on the emulator**, so no WhatsApp button showed, and Share was the main button.
    WhatsApp sharing must be checked on a real phone (Milestone 1 check).
  - Share: Android's share menu showed "Ration card.pdf" as a file (nothing was sent).
  - Open: Google Drive's PDF viewer opened the PDF.
  - Save as: the "save to" screen had "Ration card.pdf" filled in. The copy in Downloads is identical to the
    original (same checksum), and the note "A copy of your PDF was saved." showed.
  - Print: the print screen showed the 4 pages. "Save as PDF" printed them to a 780 KB PDF. The paper said Letter,
    because the emulator is set to US English; phones set to India get A4 from Android.
  - Make another PDF and the phone's Back button both went to Home, and Back on Home left the app.
  - A PDF with the default name showed "PDF_Banao_06-Nov-2026_19-40.pdf" and "1 page · 200 kB".
  - The 4 PDFs made by hand are 4 rows in the `documents` table, each with its MediaStore address.
- The final app's permissions (`aapt2 dump permissions`): only `WRITE_EXTERNAL_STORAGE` and `READ_EXTERNAL_STORAGE`,
  both for Android 9 and older (see decision 007 for the second one), and no `INTERNET`.
