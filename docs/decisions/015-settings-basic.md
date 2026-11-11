# 015 — Settings (basic)

Decided in task 2.7 (11 Nov 2026).

The gear button on Home opens **Settings** (PRD F18). This task builds the basic part: **Language**, **Theme**, and
**New PDFs** (the quality, page size and margin every new PDF starts with). The rest of F18 (where files are saved,
About, open-source licenses, Send feedback, privacy policy) comes in tasks 5.5 and 6.2.

Every choice is a list of round buttons, all on one scrolling page, so nothing hides in a menu or dialog. A choice is
kept the moment it is tapped; there is no Save button.

## Language (PRD F17)
- Choices: **English** and **हिन्दी**, with the one the app is in now ticked. Until the user picks one, the app
  follows the phone: Hindi on a phone set to Hindi, otherwise English (also for other Indian languages, which the app
  doesn't have yet). The language names are always written in their own language, so someone who can't read the
  other one can still find theirs.
- At first there was also a "Phone's language" choice. The owner chose to drop it (11 Nov 2026, simplicity review):
  two choices, same result, one less idea to understand (decision 016).
- Android's per-app language (ARCHITECTURE §2: "per-app language API (AppCompat)"): `AppCompatDelegate.
  setApplicationLocales`. On Android 13 and newer, Android itself keeps the choice, and it also shows in the phone's
  Settings → Apps → PDF Banao → Language (`res/xml/locales_config.xml`). On Android 8–12, AppCompat keeps it
  (`AppLocalesMetadataHolderService` with `autoStoreLocales`) and applies it to AppCompat activities, so
  `MainActivity` is now an `AppCompatActivity`, with an AppCompat window theme.
- AppCompat was already in the app (the camera scanner brings it, decision 012), so it adds nothing to the app's size.
  It is now listed in the version catalog, at the latest stable version (1.8.0).
- The screen redraws in the new language at once (Android recreates the Activity; navigation keeps the user on
  Settings).

## Theme
- **Follow phone** (the default), **Light**, **Dark** (PRD F18). Kept in the settings file.
- `MainActivity` reads it before drawing anything (a few milliseconds), so the app doesn't first flash the wrong theme.
  The status bar and navigation bar icons follow the app's theme, not the phone's.

## New PDFs
- Quality, page size and margin. The same words as in the PDF options sheet (moved to `:core:ui`, `OptionLabels.kt`).
- Photos to PDF: a new Arrange pages screen starts with these defaults (they arrive a moment after the screen opens;
  if the user already changed an option, that change is kept). A screen Android brings back keeps its own options.
- ID card: the PDF uses the default quality.
- The size limit is never a default: it is chosen for one PDF (decision 011).

## Where the settings are kept
- `SettingsRepository` in `:core:data`, with DataStore Preferences (ARCHITECTURE §2), in
  `files/datastore/settings.preferences_pb`. Choices are stored by name, so reordering them later doesn't change what
  users picked; an unknown name (a choice removed later) falls back to the default. A damaged file starts again with
  the defaults instead of stopping the app. Backups are off for the whole app, so it stays on the phone.
- Default options change in one step (`updateDefaultPdfOptions`), so quick taps one after another all count.
- DataStore is new: `androidx.datastore:datastore-preferences` 1.3.0, the latest stable.

## Tests
- JVM: `DataStoreSettingsRepositoryTest` (5), `SettingsViewModelTest` (5), `ArrangePagesViewModelTest` (+2: new pages
  start with the defaults; a change made before they arrive is kept), `IdCardViewModelTest` (+1), `HomeViewModelTest`
  (+1: the gear opens Settings).
- Instrumented: `SettingsScreenTest` (3).
- By hand on the owner's phone (OnePlus CPH2585, Android 14), at the owner's suggestion (the emulator ran out of
  memory): Settings opened from the gear; हिन्दी redrew the screen in Hindi at once; Dark turned the app dark with
  light status bar icons; both stayed after the app was fully closed and opened again (Home showed "PDF बनाओ").
  Then set back to Phone's language and Follow phone. Instrumented tests ran on the `Pixel_6_Pro_API_33` emulator:
  `:app` 9, `:feature:settings` 3, `:feature:create` 61, all pass.
- **Not checked yet:** the language switch on Android 8–12 (there is no such emulator yet; Milestone 2 check on an
  older phone).
