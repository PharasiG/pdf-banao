# 021 — Tools: the shared steps, and long jobs that keep going

Decided in task 4.1 (15 Nov 2026).

## Long jobs keep going when the user switches apps (the owner's choice)
Making a PDF or running a tool can take minutes on a cheap phone. People often switch to WhatsApp meanwhile, and
Android then closes apps in the background to free memory, which lost the job. The owner was asked (15 Nov 2026) and
chose **short background mode** over "long background mode" (no time limit, but a notification-permission popup and a
Play Console form with a video) and "no background work" (jobs lost on cheap phones).

How it works:
- A job started with `JobRunner.start(keepGoingInBackground = true)` is a long job: making a PDF (Photos to PDF, ID
  card, `MakePdfFlow`) and every tool (`ToolJobFlow`). Quick jobs (opening, renaming, estimating the size) aren't.
- While a long job works, `JobRunner.isLongJobWorking` is true. `LongJobKeeper` (`:app`) then starts
  `LongJobService`, a **foreground service**: Android keeps the app running while it runs. The service stops itself
  when the long job ends.
- Android 14 and newer: the service is of the **"short service"** kind. Android keeps the app for about 3 minutes;
  most jobs finish well inside that. When the time is up, the service stops and the job goes on for as long as
  Android lets the app run. Android 8–13 have no time limit.
- Only the normal `FOREGROUND_SERVICE` permission: Android doesn't ask the user anything. The short-service kind needs
  no other permission and no Play Console form (to check again at release, task 6.x).
- No notification permission is asked for. The notification ("Working on your PDF — It keeps going while you use other
  apps") shows on Android 12 and older. On Android 13 and newer it shows only if the user allowed the app's
  notifications; otherwise Android lists the app under "Active apps". Android 12+ waits about 10 seconds before
  showing such a notification, so quick jobs don't make it flash. Tapping it brings the app back.
- If Android still closes the app (after the 3 minutes, or when memory is very low), the half-made files are deleted
  on the next start, as before (ARCHITECTURE §6), and the user makes it again.

## Every tool: the same steps (PRD §5)
`Pick the PDF(s) → the tool's screen (what was picked, and few options) → one big button → progress → Done`.
- **Pick** (`PickPdfsScreen`, the same for every tool): the tool's name at the top; "Pick a PDF" (Join: "Pick the
  PDFs — Tap at least 2 PDFs, then tap Next."); a big **"Pick from your phone"** button (Android's "open" screen; the
  PDF is also added to My PDFs, like "Open a PDF", decision 020); then **"Your PDFs"**, the My PDFs list. For one-PDF
  tools a tap picks. For Join, taps tick PDFs (in the order tapped) and **Next** at the bottom goes on once 2 are
  ticked. A locked PDF can only be picked by "Remove password"; the other tools say "“Bank.pdf” is locked. First
  remove its password with “Remove password”."
- **The tool's screen** (`ToolScreen`): the tool's name with a back arrow, the tool's own content, and one big button
  at the bottom that says what it does ("Join PDFs"). While it works, the whole screen is the progress screen
  ("Page 7 of 30", Cancel); Back cancels too.
- **No name step**: each tool names the new PDF itself (like PRD F11's `name_small.pdf`), which can be changed later in
  My PDFs. One step fewer for older users.
- **Always a new file** (PRD §3.6): `NewPdfSaver` (in `:core:data`, now also used by Photos to PDF and ID card) makes
  it in a work folder and saves it in `Documents/PDF Banao` and My PDFs. On Android 8 and 9 the storage permission is
  asked before the work starts (`ToolJobFlow`), like for making a PDF.
- **Done**: the same Done screen as making a PDF (decision 008), found by the new PDF's id.
- **The tools hub** is Home's Tools grid (PRD §5, decision 003); there is no separate Tools screen. Its tiles keep
  saying "Coming soon" until each tool is built (tasks 4.2–4.7); then they open the tool's pick step.

## How
- `:feature:tools`: `PdfTool` (each tool's name, how many PDFs it needs, and whether it uses locked PDFs),
  `pick/PickPdfsViewModel` + `PickPdfsScreen`, `navigation/PickPdfsNavigation` (`PickPdfsDestination(tool)`;
  `onPick(tool, ids)` goes on to the tool's own screen), `ToolJobFlow` (`ToolJobState`, `ToolJobEvent`),
  `ToolScreen` and `ToolJobEffects` (permission request, Done screen, notes).
- `:core:data`: `JobRunner.start(keepGoingInBackground)`, `isLongJobWorking`; `NewPdfSaver` / `MadePdf`.
- `:app`: `LongJobService` and `LongJobKeeper` (watched from `PdfBanaoApp`); the manifest's `FOREGROUND_SERVICE` and
  the service.

## Tests
- JVM: `JobRunnerTest` (+4: a long job says so while it works, a quick job isn't one, one waiting for its turn isn't
  working yet, cancelled or failed it stops), `ToolJobFlowTest` (7: progress then the saved PDF, it is a long job,
  Cancel, a problem in simple words, a second start is ignored, the Android 8–9 permission asked first, refused),
  `PickPdfsViewModelTest` (11: one tap picks, a locked PDF isn't picked and a note says why, Remove password picks it,
  a PDF from the phone is added and picked, one Android won't let the app keep says so, Join's taps in order and Next
  once there are 2, a second tap un-chooses, a PDF from the phone stays chosen, one deleted outside the app is no
  longer chosen, the files are checked when the screen shows), `WorkFolderPhotosToPdfTest` (unchanged, now through
  `NewPdfSaver`).
- Instrumented on the `Pixel_6_Pro_API_33` emulator (Gradle stopped, `am instrument`): `PickPdfsScreenTest` (7) and
  `ToolScreenTest` (4).
- By hand on the emulator: 6 photos → Make PDF → Home straight away: Android listed `LongJobService` as a foreground
  service (`isForeground=true`) while the PDF was made, and it stopped by itself when it was saved; back in the app,
  the Done screen showed the PDF. The tools' screens can't be opened in the app yet: the first tool comes in task 4.2.
- **Not checked yet:** the 3-minute end on Android 14+ (the phone is Android 14), the notification on Android 12 and
  older.
