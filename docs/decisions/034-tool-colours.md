# 034 — A colour for each kind of tool (task 5b.3)

Decided on 27 Nov 2026. The owner asked for "more intuitive/colorful" tool icons, taking inspiration from iLovePDF,
and approved the researched pick. Before this, every tool on Home had the same orange circle.

## Decision
Each **kind of job** has its own colour, and tools that do the same kind of job share it, so the colour means
something:

| Kind | Tools | Light circle / icon | Dark circle / icon |
|---|---|---|---|
| ID card | ID card | `#BDEFF0` / `#04696C` | `#024F51` / `#3FDADF` |
| Make smaller | Make PDF smaller (and Make photo smaller, task 5b.6) | `#C5EDBF` / `#136D1F` | `#225022` / `#95D68F` |
| Join | Join PDFs | `#D6E3FF` / `#0360A7` | `#0E487D` / `#A9C7FF` |
| Arrange | Arrange PDF pages | `#F2DAFF` / `#7C479E` | `#59396D` / `#E4B5FF` |
| Take out | Take out pages | `#FEDCC5` / `#934B01` | `#693C16` / `#FFB781` |
| Remove | Remove pages (task 5b.4) | `#FEDAD7` / `#BB142D` | `#77302F` / `#FFB4AD` |
| To photos | PDF to photos | `#FED8EB` / `#A82879` | `#712F55` / `#FFAFD9` |
| Password | Lock with password, Remove password | `#F2E2AD` / `#6B5F01` | `#51470A` / `#DBC671` |

- **Join's icon** changes from `merge` (a road-merge arrow, which says little) to `library_add` (pages with a plus).
  Remove pages will get `delete` (a bin). Both are Material Symbols Rounded, filled, like every other icon
  (decision 003): our own choice of pictures, not iLovePDF's.
- **New order**, two per row: ID card, Make PDF smaller / Join PDFs, Arrange PDF pages / Take out pages, PDF to photos,
  Lock with password / Remove password. Page tools sit together; Remove pages and Make photo smaller fit in later
  (Take out / Remove pages, PDF to photos / Make photo smaller).
- The tools that write on pages (Sign, Write on copies, Page numbers: tasks 5b.7–5b.9) get their kind and colour when
  they are built (2 Dec 2026: **WriteOn**, a soft slate grey-blue, decision 038). The colours tried for them today (slate, teal, brown, indigo, sky) were all too close to one of the
  eight above.

Why:
- People who don't read the label quickly can still find "the green one" or "the gold lock". iLovePDF's website does
  the same (tools of the same kind share a colour).
- Colour is a help, never the only clue: every tile keeps its picture and its words, for people who don't see colours
  well.
- How the colours were made: like decision 003, a tone (CIELAB L*) of one hue per kind. Light: circle tone 90, icon
  tone 40. Dark: circle tone 30, icon tone 80, so they don't glare. The chroma is lowered until the colour fits in
  sRGB. Every icon is at least 5 : 1 against its circle in both (icons need 3 : 1); `ExtraColorsTest` checks it.
- Not now: iLovePDF's one-line description under each tool. Our names already say the job in plain words, and an
  extra line makes the tiles twice as tall at 200% font size.

## How
- `ExtraColors` (decision 033) now also holds `tools`: a `ToolColours(circle, icon)` for each `ToolKind`, in light and
  dark. Read with `MaterialTheme.extraColors.tool(kind)`.
- `ToolLook` in `:core:ui` lists every tool's name, icon and kind, in Home's order. `ToolTile(tool: ToolLook)` and
  `ToolIcon(tool)` draw it. One list, so Home's grid and the viewer's Tools menu (task 5b.5) look the same.
- Home maps each `ToolLook` to its `HomeButton`. `ic_merge.xml` is gone (only Home used it).

## Tests
- JVM: `ExtraColorsTest` (every kind has colours in light and dark, every icon ≥ 4.9 : 1 on its circle, the Done tick
  ≥ 4.5 : 1 on the background, Lock and Remove password share a kind).
- Instrumented: `HomeScreenTest.everyToolTileOpensItsOwnTool` (each tile in the new order sends its own button).
- Results (27 Nov 2026, `Low_end_2GB_API_31`): `HomeScreenTest` + `CreateAccessibilityTest` 22/22 (light, dark, 200%
  font). Home checked by hand in English/light and Hindi/dark.
