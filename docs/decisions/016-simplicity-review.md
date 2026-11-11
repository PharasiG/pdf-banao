# 016 — Simplicity review after Milestone 2

Decided 11 Nov 2026, after the owner's Milestone 2 check. The owner's yardstick: a 55–60-year-old who isn't
tech-savvy must be able to use every screen easily, without help (CLAUDE.md, PRD §2 and §3.1).

Every screen built so far was gone through with that in mind (Home, Arrange pages and its page and PDF option sheets,
the name dialog, Done, ID card, Settings). Four changes were proposed; the owner picked two.

## Made
- **Ask before leaving** (owner's choice). Back (the arrow or the phone's button) on Arrange pages or ID card used to
  throw away the added photos without a word, which is easy to do by accident. Now, when there is something to lose,
  it asks "Leave without making the PDF? The photos you added will not be kept." **Stay** is the main button, and Back
  or a tap outside also stays; **Leave** closes the screen. With nothing added, Back closes at once (PRD §3.6: never
  lose the user's work). `LeaveQuestionDialog`, and `showLeaveQuestion` / `leave` in both screens' states.
- **Language: two choices** (owner's choice). Settings shows only **English** and **हिन्दी**, with the language the
  app is in ticked; "Phone's language" is gone (decision 015 updated). Until the user picks one, the app still
  follows the phone.
- **A clearer hint on Arrange pages** (decided without asking: wording only). "Hold a page and drag it to move it. Tap
  a page for more." became "Tap a page to turn, crop, move or delete it. You can also hold a page and drag it.": it
  says what tapping does, and puts the easy way (tap) before the hard one (drag).

## Proposed, not made (owner's choice)
- A calmer name step, where the keyboard doesn't pop up by itself: kept as it is (PRD F5).
- Fewer page sizes (only A4 and Same as photo): kept all four (PRD F4).

## Looked at and left as they are
- The Done screen's buttons (up to 7): each is one big labelled button per line, which is easier than hiding some
  behind "More" (PRD F6 lists them all).
- The page sheet (turn, crop, colours, replace, move, delete) and the PDF options sheet: already one tap away, with
  good defaults, so they don't get in the way of the main flow.
- Settings' "New PDFs" defaults: only in Settings, which most people never need to open.
- Home's tools that say "Coming soon": they only exist while the app is being built.

## Tests
- JVM: `ArrangePagesViewModelTest` (+3: Back with pages asks; Stay keeps them, Leave closes; Back with no pages
  closes at once), `IdCardViewModelTest` (+2), `SettingsViewModelTest` (language in use).
- Instrumented, on the owner's phone (OnePlus CPH2585, Android 14): `ArrangePagesScreenTest` (37, +2: the phone's
  Back button, the question's buttons), `IdCardScreenTest` (11, +2), `SettingsScreenTest` (3), and `:app` (9;
  `ShareIntoAppTest` shares two real photos, presses Back, answers Leave and lands on Home). Run with the phone left
  alone: tests fail with "No compose hierarchies found" if the phone is being used or its screen turns off (its
  timeout is 5 minutes, so long runs are split).
- By hand on the phone: Settings shows English and हिन्दी only, with English ticked.
