# 032 — First-run touches (task 5.5)

Decided in task 5.5 (18 Nov 2026).

Roadmap: "App icon, splash, empty states with helpful text. Finish Settings: About, open-source licenses, 'Where
files are saved', Send feedback (email)." PRD F18 lists the Settings parts; the privacy policy is task 6.2.

## App icon
A white page with its top right corner folded, a small photo on it (marigold, with a blue hill and a white sun) and
"PDF" under the photo, on the app's blue (`#005CBB`, `primary` in `Color.kt`). It says "photos become a PDF" without
words in any language; "PDF" is the one word the users already know (PRD §7). Blue and marigold are the app's theme
colours (decision 003), so the icon looks like the app it opens; most PDF apps are red.
- An adaptive icon (`mipmap-anydpi/ic_launcher.xml`, minSdk 26 has them everywhere) with vector layers, so it is sharp
  at every size and adds almost nothing to the app. Everything is inside the 66 dp middle circle that every launcher
  shape keeps. The letters are drawn as shapes (no font).
- A one-colour layer (`ic_launcher_monochrome.xml`) for Android 13+ themed icons: the page with the photo and "PDF" cut
  out.
- Checked on the emulators' launchers (Android 8 and 12). The owner kept it as it is (question 13, 27 Nov 2026).
- The Play Store's 512 px icon and feature graphic come with the store listing (task 6.4).

## Splash screen
`androidx.core:core-splashscreen` 1.2.0 (AndroidX, Apache 2.0, small): the same splash on Android 8–11 as Android 12+
shows by itself: the icon on a blue circle (`ic_splash.xml`, one vector, so it scales to the size Android draws it)
on the app's background ("paper" `#FDF9F4`, dark `#16130E` at night).
- It stays only until the theme is read from the settings file (`setKeepOnScreenCondition`, a few milliseconds;
  decision 015's "nothing drawn until the theme is known" now shows the splash instead of an empty window). No waiting
  on purpose.
- The first try used a layer-list (circle + the icon's foreground); Android 12's splash drew it at the wrong size,
  with the page in a corner. One vector fixed it. Checked on Android 8 and 12 by opening the app from the launcher
  (started with `am start`, Android 12 shows the background only).

## Empty states
Most already said what to do (Home: "No PDFs yet. Tap “Photos to PDF” to make your first one."; the tools' pick step;
Arrange with no pages left). Two didn't, and now do:
- My PDFs, empty: "No PDFs yet. Tap “Open a PDF” to find one on your phone, or make one from photos on the Home
  screen."
- My PDFs, nothing matches the search: "… Check the spelling, or type fewer letters."

## Settings: the rest of PRD F18
Under "New PDFs", two more parts, in the same simple style (one scrolling page, nothing in menus):
- **Where your files are saved**: "PDFs: Documents › PDF Banao", "Photos made from PDFs: Pictures › PDF Banao",
  "They stay on your phone. You can also find them in your phone’s Files app." and **Open the folder**, which opens
  the phone's Files app at `Documents/PDF Banao` (`openPdfFolderIntent` in `:core:data`).
  The button shows only where it works: Android 8's own Files app says it can open a folder, then **crashes**
  ("Invalid URI": it only opens whole storages); Android 12's and 13's open it. Android 9–11 weren't tried, so the button
  shows from Android 12 (`AboutThisApp.canOpenPdfFolder`) and only if a Files app answers (`<queries>` in
  `:feature:settings`' manifest, for Android 11+'s package visibility). Older phones keep the words.
- **About PDF Banao**: "Version 0.1.0", "Free, with no ads. Works without the internet. Your files stay on your phone."
  (PRD §3: trust), then:
  - **Send feedback**: the phone's email app, with "PDF Banao feedback" as the subject and "PDF Banao 0.1.0 · Android
    12" under the space for the message (nothing personal; the person sees it all before sending). The address is the
    owner's choice (question 12): until there is one, the button isn't shown (`FEEDBACK_EMAIL` is empty). It also
    hides on a phone with no email app.
  - **Open-source licenses**: a new screen (below).

## Open-source licenses
- **The list is made while building** by the AboutLibraries Gradle plugin 15.3.0 (`com.mikepenz.aboutlibraries.plugin.
  android`, Apache 2.0) from each library's own Maven information, into `res/raw/aboutlibraries.json`. So it stays
  right when libraries change, with nothing to keep up by hand.
- **Offline** (`offlineMode`, no fetching of licenses or funding): builds never use the internet (GitHub is very slow
  on this PC) and give the same result everywhere. Offline, the plugin only knows license names and links, so the
  **full texts** of the open-source licenses are in `app/aboutlibraries/licenses/`: Apache 2.0 (161 libraries; text
  from Gradle's own LICENSE file), BSD-3-Clause (DataStore's protobuf; Google's protobuf text from the Android SDK's
  NOTICE file), Bouncy Castle (PdfBox-Android's encryption; printed by the library's own `org.bouncycastle.LICENSE`).
  Google's ML Kit and SDK terms are web pages: the app shows their address.
- **The screen is the app's own** (`LicensesScreen`, with only `aboutlibraries-core` 15.3.0, 55 kB, to read the
  list), not the library's ready-made one: that one brings JetBrains' Compose copies, small chips and dialogs. Ours:
  "PDF Banao is made with these free libraries. Tap one to read its license.", then each library A to Z with "Version
  1.13.0 · The Apache Software License, Version 2.0"; a tap shows the license in a dialog that scrolls (Close). The
  texts are reflowed into paragraphs that fill the phone's width (`reflow`), not the 80-column page they are written
  for. The same library listed twice (for Android and for other platforms) shows once.
- `res/raw/keep.xml` keeps the list when task 6.1 turns on resource shrinking (the app reads it by name, which the
  shrinker can't see).
- About 170 entries (AndroidX is many small parts). The plugin's "merge" options didn't shorten it; few people open
  this screen, and it is complete.

## Size
The release APK (not minified yet) grew from 20,982,300 to 21,136,970 bytes (+151 kB: the license list 104 kB, the
splash and AboutLibraries core). Under the 500 kB a single library may add (CLAUDE.md); R8 in task 6.1 shrinks the code
part.

## Tests
- JVM: `SettingsViewModelTest` (+2: the version and only the buttons the phone can do; buttons that open other apps
  change nothing here), `LicensesViewModelTest` (3), `ReflowTest` (2). All JVM tests pass.
- Instrumented, on the Android 12 and Android 8 low-end emulators: `SettingsScreenTest` (+2: folders, version and
  buttons show and say what was tapped; buttons the phone can't do aren't shown), `LicensesScreenTest` (4),
  `SettingsAccessibilityTest` (+3: the new parts scrolled into view, the licenses list, a license dialog; light and
  dark, normal and 200% font), and in `:app` `OpenSourceLicensesTest` (4: every library has a license; PdfBox-Android
  has the Apache text; the open-source licenses have their texts; the camera scanner is listed). 13 + 4 on each.
- By hand: icon and splash on Android 8 and 12; Settings' new parts in English and Hindi; Open the folder on Android 12
  (the Files app opened at Documents › PDF Banao; on Android 8 the button is now hidden); the licenses list, a full
  license and ML Kit's "Read it at https://developers.google.com/ml-kit/terms".

## Not done here
- The privacy policy link (task 6.2) and the Play Store icon and graphics (task 6.4).
- "Send feedback" waits for the owner's address (question 12).
