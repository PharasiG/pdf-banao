# 038 — Sign a PDF (task 5b.7)

Decided on 2 Dec 2026. The owner approved "Sign a PDF" as the first of the new PDF tools ("all your picks"): forms,
offer letters and declarations need a signature, and people today print, sign and scan them again.

## The steps
1. Home → **Sign a PDF** (PDF पर हस्ताक्षर करें), or the viewer's Tools (decision 036) → the shared pick step (a locked
   PDF is refused, like the other page tools).
2. The first time, **"Draw your signature"** opens by itself: the whole screen white like paper, with a line to sign on,
   "Sign on the line with your finger. It is kept only on this phone." **Clear** and **Use this signature** (greyed
   until something is drawn); ✕ or Back closes it, and without a signature that also leaves the tool.
3. The Sign screen: "Tap the page where your signature goes. Drag it to move it.", **page 1** as big as fits, with the
   signature at the bottom right in a blue frame, a third of the page wide. A tap on the page moves it there; dragging
   it moves it; **Smaller** / **Bigger**; ‹ **Page 2 of 3** › for other pages; **Draw again** for a new signature.
4. **Save signed PDF** → "Signing your PDF…" → the Done screen with "Offer letter_signed.pdf". The PDF itself never
   changes.

Why:
- "Tap where it goes" is how people place things on paper; dragging and two big buttons for the size are easier for
  older hands than pinching.
- It starts on page 1 (a known starting point, like opening a document); the arrows reach the other pages.
- The signature is drawn once and kept, so signing the next form is two taps. It is kept in the app's own folder that
  is never backed up (`noBackupFilesDir`, and the app has backups off anyway) and is used only when the user signs.
- It is a picture of the signature, like signing on paper and scanning it, not a "digital signature" with a
  certificate. We don't say "digital" anywhere.
- One place on one page for now. Initials on every page could come later if people ask.

## How
- `:core:pdf` **`PdfStamper`** / `PdfBoxStamper`: puts pictures (`PageStamp`: page, PNG or JPEG, `PagePlace`, opacity) on
  a PDF's pages and saves a new PDF; everything else stays (text, links, bookmarks, forms). The place is in fractions
  of the page **as it shows** (turned by its "Rotate"), and the picture is drawn turned with the page, so it lands
  where the user tapped on a sideways page too. A picture used on many pages goes into the PDF once. "Write on copies"
  (task 5b.8) uses the same stamper.
- `:core:model` `PagePlace`, `SignatureStroke` (the finger's points).
- `:core:image` `SignatureDrawing`: the strokes as **dark blue ink, like a ballpoint pen**, on a see-through background,
  cut to the ink with a small margin, at most 1200 pixels long.
- `:core:data` `SignatureStore` / `FileSignatureStore` (`signature.png`, written next to it and then put in place) and
  `SignPdf` / `StamperSignPdf` (named "…_signed", saved by `NewPdfSaver`). The "name after the PDF" helper is now shared
  with Arrange and Remove pages (`nameAfter`).
- `:feature:tools` `sign/`: `SignViewModel` (the position is saved in `SavedStateHandle`; the signature's height follows
  its own shape and the page's), `SignScreen`, `SignParts`, `SignaturePad`.
- Its colour: a new kind, **WriteOn** (Sign, Write on copies, Page numbers), a soft slate ("pencil") grey-blue, light
  `#D9E4ED` / `#4B6170`, dark `#3E484F` / `#B3CADB` (5 : 1 and 5.5 : 1). The other candidates tried in decision 034
  (teal, brown, indigo, sky) were too close to existing colours; this one is the only grey one. Icon: Material
  Symbols `signature`.
- Home's grid gets "Sign a PDF" after the password tools; the viewer's Tools list gets it after Lock (decision 036 now
  offers 8 tools for a PDF without a password).

## Tests
- Instrumented: `PdfStamperTest` (5: the picture lands where asked and nowhere else, on a sideways page where it shows,
  one picture used on two pages, see-through, the original unchanged; checked by drawing the pages with Android's own
  renderer), `SignatureDrawingTest` (4), `FileSignatureStoreTest` (2), `SignScreenTest` (6: hint, page, signature,
  button; a tap places it; dragging moves it; the buttons; the pad; drawing on the pad), `ToolsAccessibilityTest` (+2:
  the screen and the pad, light/dark/200%), `HomeScreenTest`, the viewer's tests.
- JVM: `StamperSignPdfTest` (2), `SignViewModelTest` (7), `ExtraColorsTest` (the new kind's colours), `HomeViewModelTest`,
  `ViewerViewModelTest`.
- Results (2 Dec 2026, `Low_end_2GB_API_31`): all pass; `ToolsAccessibilityTest` keeps its 2 older small-screen
  failures (decision 033).
- By hand on the same emulator: Home → Sign a PDF → a PDF → the pad opened → a drawn zigzag → Use this signature → the
  page with the signature at the bottom right → a tap at the top left moved it → Save signed PDF → Done
  "…_signed.pdf" → its page in the viewer shows the blue signature at the top left.
