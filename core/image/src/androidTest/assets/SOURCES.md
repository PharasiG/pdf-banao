# Sample photos for tests

Copies of four sample photos from `core/pdf/src/androidTest/assets/`. Where they come from, their
sizes and their license (public domain, CC0) are in `SOURCES.md` there. Git stores identical files
only once, so the copies don't make the repository bigger.

| File | Stored size | Shown size |
|---|---|---|
| `photo_portrait.jpg` | 1125 × 1500 | the same |
| `photo_landscape.jpg` | 1100 × 825 | the same |
| `photo_exif_rotate90.jpg` | 933 × 1400 | 1400 × 933 (EXIF Orientation 6: turn 90° clockwise) |
| `photo_document.jpg` | 1100 × 825 | the same (a book page, for the Black & white filter) |

The other test pictures (the coloured quarters, the 12 MP photo, the see-through PNG) are made by
the tests themselves, in `TestPhotos.kt`.
