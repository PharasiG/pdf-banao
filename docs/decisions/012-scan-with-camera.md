# 012 — Scan with camera

Decided in task 2.4 (7 Nov 2026). **The owner approved the ML Kit scanner with the internet blocked** (7 Nov 2026).

**Scan with camera** on Home, and **Add more → Scan with camera** on the Arrange pages screen, open Google's
document scanner (PRD F2): the camera finds the paper's edges, crops it and cleans it up, page after page. The scanned
pages go onto the Arrange pages screen like picked photos, so everything there (order, turn, crop, colours, options)
works for them too.

## The library: ML Kit's document scanner
`com.google.android.gms:play-services-mlkit-document-scanner` 16.0.0 (the first stable version), as ARCHITECTURE §2
planned. The scanner itself runs inside Google Play services, which downloads it; the app only starts it, so the app
needs no camera permission. Options: full mode (edges, crop and clean-up filters), at most as many pages as still fit
(100 in all), JPEG pictures, and no "import from gallery" inside the scanner ("Photos to PDF" already does that).

### What it brings, and what we did about it (asked first: CLAUDE.md "Rules — never")
The library comes with:
- Google's **datatransport** library (`transport-backend-cct`), which sends ML Kit usage reports to Google, and with it
  the **`INTERNET`** and `ACCESS_NETWORK_STATE` permissions;
- two small **Firebase** helper libraries (`firebase-components`, `firebase-encoders`): building blocks only, no
  Firebase service;
- **AppCompat** and Play services' base libraries: about 2.9 MB of library files before shrinking, probably around 1 MB
  in the release app (task 6.1 measures it).

Decision (owner's choice): keep the ML Kit scanner, and **take the `INTERNET` permission out again** in the app's
manifest (`tools:node="remove"`). Without it, Android itself blocks the app from opening any connection, so the usage
reports can never leave the phone, and the Play Store's Data safety form can still say "no data collected".
`ACCESS_NETWORK_STATE` stays: it only tells whether the phone is online, and the reporting library's background
scheduler would crash without it. The final app's permissions were checked (`aapt2 dump permissions`): no `INTERNET`.
Other options the owner was offered: the phone's own camera app, one photo at a time, with the app's own crop and
Black & white (no new libraries, but no automatic edges); or scanning later.

## When the scanner can't start
If Google Play services is missing or too old, the scanner can't start. Then a dialog says "Scanning isn't available.
Scanning needs Google Play services, which is missing or too old on this phone. You can pick photos of your papers from
the gallery instead." with **Pick from gallery** and Cancel (PRD F2). Pick from gallery opens the photo picker.

## "Add more": gallery or camera
"Add more" on the Arrange pages screen now opens a small menu: **Photos from gallery** and **Scan with camera**
(PRD F3: "+ Add more button (gallery or camera)").

## The scanned pictures are deleted
The scanner saves its pictures in the app's cache (`cache/mlkit_docscan_ui_client/`). They are photos of the user's
papers (Aadhaar, bank papers), so:
- when the Arrange pages screen closes (after the PDF is saved, or Back to Home), the scanned pictures it had are
  deleted, as a `JobRunner` job (`ScanFiles.deleteScans`); gallery photos are never touched;
- when the app starts, scanned pictures older than a day are deleted (left behind if Android closed the app and the
  user never came back). Newer ones may still belong to an Arrange pages screen that Android brings back.

## Tests
- JVM: `HomeViewModelTest` (3 new: Scan opens the scanner once, the gallery offered when it can't start, the dialog
  closed), `ArrangePagesViewModelTest` (49, 4 new: Add more's choice, the scanner for the pages that fit, the gallery
  when it can't start, the scanned pictures deleted when the screen closes), `ScanFilesTest` (3: the scanner's pictures
  deleted, other photos left alone, only pictures older than a day deleted at app start).
- Instrumented on the `Pixel_6_Pro_API_33` emulator: the dialog on Home and on Arrange pages, and Add more's menu;
  `:feature:create` 52 pass. `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug` pass.
- The final app's permissions (`aapt2 dump permissions app-debug.apk`): `WRITE_EXTERNAL_STORAGE` and
  `READ_EXTERNAL_STORAGE` (both Android 9 and older only) and `ACCESS_NETWORK_STATE`. **No `INTERNET`.**
- Checked by hand on the emulator: tapping Scan with camera made Google Play services start downloading the scanner
  (`ChimeraConfigurator: urgentFeatures: mlkit.docscan.ui …`), in its own process, so the app's missing `INTERNET`
  permission doesn't stop that. But the emulator's Play services is from December 2022 (22.50), older than the
  scanner, and the download never finished, so the scanner couldn't start: the "Scanning isn't available" dialog
  showed, and Pick from gallery opened the photo picker.
- **Not checked yet: real scanning.** It needs a phone with current Google Play services (the Milestone 2 check):
  scan a few pages, check they arrive on the Arrange pages screen, make the PDF, and check the app still has no
  internet access (Settings → Apps → PDF Banao shows no "Network access").
