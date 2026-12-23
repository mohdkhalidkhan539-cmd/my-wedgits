# Widget collection: everything at once

Status: picked by the owner on 2026-12-23, built in build 86 (`gallery/GalleryScreen.kt`).

**Why.** "It is really hard to find a specific widget." Today the collection shows one widget at a time, and only about
five of the ten names fit in the slider.

**Picture:** `find-a-widget/1-everything-at-once.jpg` (light and dark; drawn by `find-a-widget/draw.js`).

**What it looks like**
- Title "Widgets", caption "10 WIDGETS · 6 ON YOUR HOME SCREEN".
- All ten at once, two columns by five rows, no scrolling on a 360 x 800 dp screen. Rows: Tasks, Spend / Steps, Work /
  Sticker, Tickets / Film roll, TV / Music, Vinyl. Each in its own real shape: at most 148 dp wide, row heights
  98, 75, 98, 75, 98 dp.
- Under each: its name (13.5 sp). To the right of the name either "ON HOME" in small capitals, or a round "+" key (26 dp, with a
  larger touch area) that adds it straight away.
- Tapping a widget opens a sheet from the bottom, like the ones in Spend: name, one line about it, a large picture, and
  "+ ADD TO HOME SCREEN" or "+ ADD ANOTHER".

**Approaches considered:** (1) everything at once, picked; (2) a pad of names with one large picture; (3) a card box to flick through.

**Touches** `gallery/GalleryScreen.kt` and `gallery/GalleryActivity.kt`. `COLLECTION` and `placed` stay as they are.
