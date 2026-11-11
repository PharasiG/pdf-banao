# 014 — ID card mode

Decided in task 2.6 (7 Nov 2026).

"ID card" in Tools opens one screen (PRD F8): a box for the **Front side** and one for the **Back side**, each with
**Photo from gallery** or **Scan with camera** (the scanner, one page). An added side has **Turn right**, **Crop** and
**Change** (gallery, camera, or Remove). Below: the **Make bigger** switch and a small picture of the A4 page as it will
print. **Make PDF** → name dialog → Done screen, like Photos to PDF (the same `MakePdfFlow`, now shared by both screens).

## The page
- One portrait A4 page. Each side gets a frame of the card's real size, 85.6 × 54 mm (ISO/IEC 7810 ID-1), lying down for
  a wide photo and standing up for a tall one. The photo fits inside its frame keeping its shape, so a photo cut to the
  card's edges prints at real size. Front above back, 20 mm apart, the pair centred on the page (`layoutIdCard`).
- **Make bigger:** both frames grow by the same amount, as much as fits inside a 15 mm margin (two lying cards: 180 mm
  wide, about 2.1 times real size).
- Photos are stored at the default quality's DPI (Medium, 200 DPI; task 2.7's default setting can change it), only as
  many pixels as the printed size needs: a real-size side is 674 × 425 pixels. The sample card PDF was 99 kB.
- Default name: `ID_card_07-Nov-2026_14-30`, so it is easy to find in My PDFs.

## Choices made without asking (QUESTIONS.md)
- **The back is optional** (the owner agreed, 11 Nov 2026): the PDF can be made with only the front ("Leave it empty if the back has nothing on it").
- One screen with both sides, not two separate steps: it follows PRD's order (front, back, page, name, done) top to
  bottom, and the user can see and fix both sides before making the PDF.

## Tests
- JVM: `IdCardLayoutTest` (8: real size, centred, other shapes fit, upright cards, front only, make bigger, pixels
  needed), `WorkFolderPhotosToPdfTest` (+2), `PdfNamesTest` (+1), `IdCardViewModelTest` (21), `HomeViewModelTest` (+1).
- Instrumented on `Pixel_6_Pro_API_33`: `IdCardPdfTest` (6) draws the page the way a printer does (144 DPI) and measures
  the cards: 85.6 × 54 mm ± 0.5 mm, 20 mm apart, 180 mm wide with Make bigger, upright cards upright, 674 × 425 pixels
  from a 4000-pixel photo. `IdCardScreenTest` (9).
- By hand on the emulator: front from gallery (a card photographed on a table), cropped to the card, back from gallery,
  page picture, Make bigger, app closed by Android in the background and reopened (everything came back), Make PDF →
  Done (1 page, 99 kB).
- **Not checked yet:** printing on a real printer at 100% (Milestone 2 check), the 200% font layout of this screen on a
  phone, and scanning a card with the camera on a real phone.
