# 009 — The Arrange pages screen

Decided in task 2.1 (7 Nov 2026).

The list of picked photos (task 1.1) is now the **Arrange pages** screen (PRD F3): the pages as a grid of small
pictures with their numbers, a short help line ("Hold a page and drag it to move it. Tap a page for more."), and
**Add more** and **Make PDF** at the bottom. The title says how many pages there are ("12 pages").

## The grid
- 3 columns on most phones (each picture at least 104 dp wide), more on tablets. Each picture has the shape of an
  A4 page (3 wide to 4 tall) and shows the whole photo, with its page number underneath.
- Pictures are loaded by Coil at their small size, as before (decision 004).
- The code was renamed from "Selected photos" to "Arrange pages" (`feature/create/.../arrange/`), the PRD's name.

## Moving pages: hold and drag
Decision: hold a page, then drag it to its new place; the other pages make room. The phone buzzes softly when the
drag starts. This uses the **Reorderable** library (`sh.calvin.reorderable:reorderable` 3.1.0, Apache 2.0, updated
April 2026, about 280 KB before R8 shrinks it), only in `:feature:create`.
Why: Compose has no drag-to-reorder for grids. Writing one well (scrolling while dragging near the edge, the other
pages moving out of the way, animations) is a lot of fiddly code. Reorderable is small, maintained and made for
exactly this.
Other options we looked at: our own drag code (more code to get right and keep working); arrows on every picture
(clutter, and small targets).

Not everyone can drag (TalkBack users, shaky hands), so there are two other ways to move a page by one place:
- **Tap a page → "Move to page 2" / "Move to page 4"** in the page options.
- TalkBack reads each picture as "Page 3" and offers the same "Move to page N" as actions.

## Page options: tap a page
Tapping a page opens a sheet at the bottom with "Page 3" as its title: Move to page 2, Move to page 4, and **Delete
page**. Task 2.2 adds Rotate, Crop, Filter and Replace here (PRD F3: "Tap a page → Rotate, Crop, Delete, Replace").

## Deleting a page: Undo, not "Are you sure?"
Decision: Delete page removes it at once, and a note says "Page 3 deleted" with an **Undo** button for about 10
seconds (PRD §3: "undo where possible"). Undo puts the page back where it was.
Why: deleting a page here deletes nothing on the phone (the photo stays in the gallery), and Undo is quicker than a
question every time. If every page is deleted, the screen says "No pages left. Tap “Add more” to pick photos." and
Make PDF can't be tapped.

## Add more
"Add more" opens the same photo picker as Home, for as many photos as still fit (a PDF has at most 100 pages). New
photos go at the end. If the PDF is already full, or more photos come in than fit (old phones' file picker has no
limit), a note says "A PDF can have up to 100 pages. The other photos were not added." This note replaces the card
from task 1.1. Task 2.4 adds the camera to Add more (PRD F3: "gallery or camera").
The picker code is now shared by Home and Add more (`rememberPhotoPicker` in `arrange/PhotoPicker.kt`).

## When Android closes the app in the background
Decision 004 worried that the photo picker's access to the photos might end when Android closes the app in the
background, and decision 006 left the fix to this task.
**Tested (7 Nov 2026, emulator, Android 13):** picked 2 photos, pressed Home, killed the app's process
(`adb shell am kill`), and opened the app again. The screen came back with both pictures, and Make PDF made a
2-page PDF from them. The access belongs to the app's screen stack, which Android keeps, so **no extra step is
needed** (no `takePersistableUriPermission`, no copying photos). It ends when the user removes the app from Recent
apps, but then the screen is gone too. Not checked: Android 8–10 phones that use the older file picker.

What did need fixing: the user's changes (new order, deleted and added pages) were only in memory. They are now
saved with the screen (`SavedStateHandle`, with `PageSource` made `@Serializable` in `:core:model`), so they come back
too. Task 2.2's rotation, crop and filter will be saved the same way, as fields of `PageSource`.

## Who does what
- `Pages.kt`: `PageItem(key, source)`, `DeletedPage`, and the list changes (`moved`, `withoutPage`, `withPageBack`)
  as plain functions, tested on the computer. The `key` tells pages apart while they move, even two pages of the
  same photo.
- `ArrangePagesViewModel`: the pages, the page options, Undo and Add more.
  `MakePdfFlow` (new): the steps from Make PDF to the saved PDF (name, permission, making), moved out of the
  ViewModel unchanged, so neither file grows too long.
- Detekt: `CyclomaticComplexMethod.ignoreSimpleWhenEntries` is on (`config/detekt/detekt.yml`). A ViewModel's
  `onEvent` is one `when` with one short line per event; without this, a screen with many buttons looks "complex".

## Tests
- JVM: `PagesTest` (8: moving, deleting, Undo), `ArrangePagesViewModelTest` (31: the pages, the page options, Undo,
  Add more and the 100-page limit, the new order in the PDF, plus the Make PDF steps from before).
- Instrumented: `ArrangePagesScreenTest` (24: the grid, the help line, the page options, TalkBack's "Move to page N",
  Undo, Add more, no pages left, plus the name box and progress from before).
- Results (7 Nov 2026): all JVM tests pass; all 40 `:feature:create` instrumented tests pass on the
  `Pixel_6_Pro_API_33` emulator. `spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug` pass.
- Checked by hand in the real app on the emulator: 4 photos → the grid; holding page 4 and dragging it onto page 1
  moved it there and shifted the others; tapping page 2 opened its options; Delete page showed "Page 2 deleted" with
  Undo, and Undo put it back in its place (also after a drag); Add more added a photo as page 4; the new order came
  back after Android killed the app in the background. At 200% font everything fits: the help text wraps, and the
  two bottom buttons put their labels on two lines.
- The "Page 3 deleted" note stays 10 seconds, like the other notes (Android keeps it longer when TalkBack is on).
  Undo is gone after that.
