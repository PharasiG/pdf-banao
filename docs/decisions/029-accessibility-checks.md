# 029 — Accessibility pass (task 5.2)

Decided in task 5.2 (17 Nov 2026).

PRD §8: "Works at 200% font size; all buttons have TalkBack labels; touch targets ≥ 48 dp", and the roadmap adds
colour contrast. Instead of a one-off look, every screen now has an automatic check that runs with the other device
tests, so later changes can't quietly break it.

## The automatic check
`checkAccessibilityEveryWay { Screen(…) }` (new test-only module `:core:testing`, `AccessibilityChecks.kt`) shows a
screen in the app's theme four ways, **light and dark, at the normal and at 200% font size**, and fails the test
with a list of what it finds, and in which way:
- **Google's Accessibility Test Framework** (ATF 4.1.1, test-only, Apache 2.0) for its errors: every button and
  tappable thing has words TalkBack can read (`SpeakableTextPresentCheck`), every touch target is at least 48 dp
  (`TouchTargetSizeCheck`), and the framework's other error checks. Its warnings (like the same words twice) go to
  the test log, to read.
- **Text contrast**, measured on a screenshot (`TextContrast.kt`): in each text's box the most common colour is the
  background and the most common clearly different one the text; WCAG's 4.5 : 1 is needed. Greyed-out buttons and
  their text (WCAG leaves them out), text boxes and text under the keyboard are left out.
- Dialogs and sheets are checked too (each is its own window), and the screenshot is taken once the screen stands
  still (a dialog fades in).

Things found while making it work, so it isn't fooled again:
- **Compose's own `enableAccessibilityChecks()` checks nothing in Compose screens**: it hands ATF the app's views,
  and ATF then says "Composable content is not evaluated in this environment". The check reads the screen the way
  TalkBack does (Android's accessibility tree, through the test's UiAutomation) and turns on Compose's tree for it
  (`forceAccessibilityForTesting`: Compose builds it only while a real service like TalkBack is on).
- **ATF's own contrast guesses for Compose text are unreliable**: "Share all" (#161B2B on #DEE1F8, about 14 : 1)
  came out 2.94 : 1, because it took edge-smoothing shades for the text colour. Hence the app's own measurement.
- A test (`AccessibilityChecksTest`) makes sure the check really fails for an icon button without words, a 24 dp tap
  target and pale grey text on white, and passes a good button.
- Text that a list scrolls under a bar or the floating button can't be read until it is scrolled up, which the check
  can't know; the tests show lists short enough to fit, or scroll first (`afterShowing`). That My PDFs' last PDF can
  scroll up above "Open a PDF" is checked separately (`LibraryScreenTest`); it already could (`button-space`).

## What it covers
46 screen states, each four ways: Settings; the viewer (pages, opening, Go to page, password, wrong password); My
PDFs (list, empty, nothing found, choosing several, Change name, Delete, Details); Photos to PDF (Home, scanning not
available, Arrange pages with a page open, Options, Add more, Name, the leave question, Crop, making, ID card empty
and with both sides, Done); every tool (pick one, pick several, Join, Take out pages and its ways, Arrange PDF pages
with a page open and the leave question, Make PDF smaller with Other size and while working, Lock, Remove password
with a wrong password, PDF to photos and its quality sheet, "PDFs saved", "photos saved").

## What it found and what changed
- **The bar at the top of every bottom sheet was a 32 dp wide tap target** (Material's drag handle; TalkBack can use
  it to close the sheet). All five sheets now use `SheetDragHandle()` (`:core:ui`), the same bar 48 dp wide.
- **The same words twice for TalkBack**, where moving from button to button gives no clue which is which:
  - ID card: both sides had "Photo from gallery", "Scan with camera", "Turn right", "Crop", "Change". TalkBack now
    says "Front side, Photo from gallery" / "Back side, …"; the buttons look the same.
  - Lock with password: both boxes had a "Show" button. TalkBack now says "New password, Show" / "Type the
    password again, Show" (`PasswordField`, also the viewer's and Remove password's box).
  Others were left as they are: a tool's title and its big button ("Join PDFs"), and a page's sheet ("Turn right")
  next to the page, which are clear in their place.
- Nothing else: every screen's buttons have words, every tap target is at least 48 dp, and all text has at least
  4.5 : 1 in light and dark.

## 200% font size
The automatic check shows every screen at 200% (touch targets and labels then), and task 5.1 looked at every screen
in Hindi at 200% on a 360 dp wide screen (the longest words; decision 028); earlier tasks looked at each screen in
English at 200%.

## Not done
- **TalkBack itself** was not used by hand: the check reads the same tree TalkBack reads (the words above are what
  it gets, seen in the screen's accessibility tree on the emulator), but nobody listened to it. A short try with
  TalkBack on the phone is worth it before release.
- Colour contrast of icons and pictures (only text is measured; the icons use Material's colour pairs).

## How to run
The checks are ordinary instrumented tests (`*AccessibilityTest` in each feature module), run with the others. The
screen must be on and unlocked.
