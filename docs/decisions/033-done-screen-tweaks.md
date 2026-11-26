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

## Tests
- Instrumented: `AppIconTest` in `:core:ui` (an installed app's icon is drawn at the asked size; a missing app gives
  none, so the fallback shows).
- The emulators have no WhatsApp, so their WhatsApp buttons in the screen tests show the fallback icon. The real icon
  needs a check by hand on a phone with WhatsApp.
