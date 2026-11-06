# 013 — Share photos into the app

Decided in task 2.5 (7 Nov 2026).

PDF Banao now appears in Android's share menu for photos, one or many (PRD F7). WhatsApp, the gallery, the Files app
or any other app can share photos with it, and they open straight on the **Arrange pages** screen, with **Home**
under it: Back from Arrange pages goes to Home, as if the user had picked the photos there.

## How
- `MainActivity` has one more intent filter: `SEND` and `SEND_MULTIPLE` with `image/*` (ARCHITECTURE §3: the app module
  routes incoming intents). Sharing PDFs into the app (F7's second part, the small Tools menu) comes with the viewer
  and tools in later milestones.
- `sharedPhotos(intent, context)` in `:app` reads the photos: `EXTRA_STREAM` (one address or a list), or the intent's
  `ClipData` for the few apps that only fill that. Each photo is kept once, in the order it was shared.
- The Activity hands the photos to the navigation map through a `Channel`; the map opens Arrange pages for each share.
  A share is read only when the Activity is new (`savedInstanceState == null`) or gets a new intent: after the phone
  turns, or when Android brings the app back after closing it in the background, navigation already shows the
  shared photos, so they are not opened twice.
- More than 100 photos: Arrange pages keeps the first 100 and says the others were not added (as for picked photos).
  `navigateToArrangePages` keeps at most 101 addresses, so a share of thousands of photos can't make the saved screen
  state too big for Android.

## Safety: only other apps' photos
- Only `content://` addresses are taken. A `file://` address, or a `content://` address of one of PDF Banao's own
  providers, is left out: another app could otherwise make PDF Banao put its own private files (its database, work
  files) into a PDF. Old apps that still share `file://` addresses (Android 7 stopped allowing it) won't work; that is
  very rare.
- A share opened again from the recent apps after it was finished (`FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY`) is ignored:
  Android has taken back the right to read those photos by then.
- If none of the shared photos can be used, the app simply opens on Home (no message: this almost never happens).

## The right to read the photos
The sharing app gives PDF Banao a temporary right to read the photos. Android keeps it as long as the PDF Banao
screen that got the share exists, even when Android closes the app in the background, so nothing else is needed (no
copy of the photos). Checked on the emulator: shared, sent the app to the background, closed its process
(`am kill`), came back from the recent apps, made the PDF: both photos were read.

## Tests
- Instrumented on the `Pixel_6_Pro_API_33` emulator (`:app`, 9 tests): `SharedPhotosTest` (one photo, many in order
  and each once, photos only in the ClipData, not a share of photos, `file://` and the app's own files left out,
  opened again from the recent apps, other image types), `ShareIntoAppTest` (a real share of two gallery photos
  opens Arrange pages with 2 pages and Back goes to Home; turning the phone doesn't open them twice).
- By hand on the emulator: in the Files app, selected two photos → Share → PDF Banao → Arrange pages showed both →
  Make PDF → Done (2 pages, 383 kB). Again with the app closed in the background in between: same result.
- `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug` pass.
- **Not checked yet:** sharing from WhatsApp on a real phone (the Milestone 2 check).
