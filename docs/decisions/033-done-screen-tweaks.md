# 033 — Done screen tweaks: WhatsApp's own icon, "See PDF"

Decided on 27 Nov 2026. The owner asked for a WhatsApp icon on "Share on WhatsApp" and for a clearer "Open" button,
then approved the researched picks ("all your picks"). This changes one line of decision 008 (the chat-bubble icon).

## WhatsApp's own icon
Decision: the "Share on WhatsApp" and "Share on WhatsApp Business" buttons show **the WhatsApp app's own icon, read
from the phone** (`PackageManager.getApplicationIcon`), drawn as it is: not tinted, not redrawn, 28 dp (a little
bigger than the 24 dp icons, so the logo is easy to recognise). Same on the "PDF to photos" saved screen
(`SavedPhotosScreen`), which has the same buttons. WhatsApp Business gets its own icon (the one with the "B"), so the
two buttons are easier to tell apart.
Why:
- WhatsApp's brand rules (meta.com/brand/resources/whatsapp/whatsapp-brand) allow only the real logo, unchanged and in
  its own colours, not as the most prominent thing on the screen, and never in a way that suggests WhatsApp supports
  the app; a "confusingly similar" drawing is not allowed. Google Play's impersonation policy forbids suggesting a link
  with another company, for example with its logo in our app icon, name or store pictures. A small icon on a "Share on
  WhatsApp" button, next to the words, is how Android's own share menu shows apps, and suggests nothing more.
- Reading the icon from the phone means the app ships no copy of WhatsApp's logo, and it always looks like the
  WhatsApp the person has.
- Other options we looked at: a green chat bubble (looks like WhatsApp's logo without being it: the brand rules forbid
  exactly that); shipping the official logo file (the owner would have to accept Meta's brand terms, and it can go
  out of date).

When WhatsApp isn't there:
- **No WhatsApp on the phone**: no WhatsApp button at all, as before (decision 008); Share is the main button. So
  there is never a WhatsApp button without WhatsApp's icon to show.
- **The icon can't be read** (for example WhatsApp was removed between opening the screen and drawing the button):
  the button shows the old chat-bubble icon in the button's own colour, and a tap opens the share menu (decision 008).
- While the icon loads (a few milliseconds, off the main thread), the same 28 dp space stays empty, so the button
  doesn't jump.

How: `AppIcon(packageName, fallback)` in `:core:ui` (`component/AppIcon.kt`). The app may see the two WhatsApp apps
through the `<queries>` already in `:core:data`'s manifest (decision 008); no new permission. The icon is decoration
(`contentDescription = null`): the button's words say what it does.

## "See PDF" and the first page
Decision: the big tick at the top is replaced by **a small picture of the PDF's first page** (120 dp tall, a little
taller than the 96 dp tick, with a thin border like a sheet of paper; a sideways page is wider, up to 180 dp) and **a
small green tick on its corner**.
Tapping the page opens the PDF in the app's viewer. The **Open** button is renamed **See PDF** ("PDF देखें") with an
eye icon (`visibility`) instead of the "open in another app" arrow. Nothing else moves.
Why:
- "Open" didn't say what it opens, and its arrow icon means "go to another app", which is no longer true since the
  PDF opens inside PDF Banao (decision 019). It looked like Save as and Print, so nothing said "you can look at your
  PDF here".
- The page picture shows at once that the PDF came out right (right photos, right way up) before it is sent, and it
  is the same picture as in My PDFs (`PdfThumbnail`, drawn by Coil), so nothing new to learn or build.
- All buttons stay in the same place, so people who know the screen don't have to learn it again.
- Other options we looked at: only renaming the button (still easy to miss); the whole PDF as the Done screen with
  the buttons in a bottom bar (Save as, Print and Make another would hide under "More", and a bar has no room for
  words at 200% font size); opening the viewer by itself after making the PDF (one more step before WhatsApp for
  everyone, and a confusing Back).
- The green (`ExtraColors.success` in `:core:ui`, tone 40 light / 80 dark, like decision 003's colours) sits in a
  circle of the background colour, so it stands out from the page in light and dark mode. The theme gets a small
  `ExtraColors` holder for colours Material's scheme doesn't have; the tool colours (decision 034) go there too.
  ktlint's Compose rules allow this one `CompositionLocal` (`compose_allowed_composition_locals` in
  `build.gradle.kts`).
- A locked PDF (after "Lock with password") can't be drawn, so its page shows a lock, as in My PDFs.
- TalkBack reads the page as "First page of your PDF, button, double tap to See PDF". The tick is decoration: the
  heading under it says "Your PDF is saved".
- The event is now `DoneEvent.SeePdfClick` (was `OpenClick`). The word "Open" stays where it still fits: My PDFs'
  menu and the viewer's password dialog.

## Tests
- Instrumented: `AppIconTest` in `:core:ui` (an installed app's icon is drawn at the asked size; a missing app gives
  none, so the fallback shows). `DoneScreenTest`: "See PDF" and a tap on the first page both send `SeePdfClick`;
  there is no "Open" button any more.
- Results (27 Nov 2026, `Low_end_2GB_API_31`, 720 × 1280): `AppIconTest` 2/2, `DoneScreenTest` +
  `CreateAccessibilityTest` 28/28 (light, dark, 200% font), `SavedPhotosScreenTest` passes. `ToolsAccessibilityTest` has 2 failures on this
  small screen that are not about these changes ("Make PDF smaller" other size, "Join PDFs" list: text partly off
  the screen confuses the contrast check); they are listed as a follow-up.
- Checked by hand in the real app on the same emulator: an upright and a sideways page (the frame takes the page's
  shape), English at 100% and 200% font, Hindi in dark mode; tapping the page opens the viewer. At 200% the screen
  scrolls to the buttons, as it did with the big tick.
- The emulators have no WhatsApp, so their WhatsApp buttons in the screen tests show the fallback icon. The real icon
  needs a check by hand on a phone with WhatsApp.
