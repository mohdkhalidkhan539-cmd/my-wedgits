# Dial: the Stickerbook design philosophy

Dial is the look of the moodboard, Tasks, Steps, Spend and their widgets. This file says what it
believes, so every new widget starts from the same place. If a design decision isn't covered here, ask the
seven questions at the bottom.

## The idea

**A small, quiet object on your phone that tells you the one thing you need, and nothing else.**

It is closer to a desk gadget than to a window: warm grey, matte, printed labels, one red light. It never tries to
impress. Your own things (stickers, posters, tasks) are the colour; the app around them is calm.

## The principles

1. **Hardware, not glass.** Panels are flat and matte, with a hairline edge and a small, honest shadow. No blur,
   no frost, no gloss, no gradients on surfaces. If it can't exist as a painted plastic part, it doesn't belong.
2. **Decoration must carry information.** There is no ornament: the day ring was removed because it told
   you nothing. If an element doesn't tell you something, remove it.
3. **One accent, one meaning.** Red means *now or needs you*: a priority task, the active
   collection, a favourite that is on, a bill still to come, Delete. Never use it for decoration. Everything else is ink on grey.
4. **Printed labels, spoken words.** Labels, counts, dates and states are small mono capitals (`35 MOVIES`,
   `WATCHED 30.07.26`, `3/6 DONE`). Content a person wrote or will read is in the friendly sans (task titles,
   headings). Two voices only.
5. **Sliders and keys, not menus.** A choice between a few things is a slider you glide (`T U A`,
   `AUTO LIGHT DARK`). An action is a round or pill key. No dropdowns, no tab bars, no ticks in boxes.
6. **Content leads.** Chrome is neutral so the stickers and posters are the only saturated things on screen.
   Favourites are bigger, not shinier.
7. **Ordered and numbered.** Lists are hairline rows with a small index (`01  02  03`). Things have a place.
8. **Straight to the point.** One gesture per job, no explanatory text on screen, short empty states
   (`All clear`, `TAP TO ADD_`). A widget shows what it's for in the first half-second.
9. **Same object, light and dark.** Dark is the same hardware in a black finish, not a different design: the board is real black (`#000000`), what
   lies on it only just lighter and warm, and a thin edge keeps a black widget visible on a dark wallpaper. No tint of the hour in the dark.

## The tokens

Colours (code: `Pal` in `todo/TodoArt.kt`; the moodboard reads it through `dialPal` in `ui/Tone.kt`).

| Role | Light | Dark |
|---|---|---|
| Surface (`bg`) | `#E4E1D8` | `#000000` |
| Panel / paper | `#EFEDE6` | `#141311` |
| Ink | `#26251F` | `#EFEDE6` |
| Muted | `#5F5C52` | `#A8A59A` |
| Hairline | `#D3D0C6` | `#2B2A26` |
| Slider track | `#D3D0C6` | `#211F1C` |
| Slider knob | `#F4F2EC` | `#403E38` |
| Accent (red) | `#E8442A` | `#FF5A3C` |

The dial is a flat face with one progress arc. Code: `TodoArt.drawDial`.

Type: **Plus Jakarta Sans** (regular, medium, semibold) for content; **DM Mono** (medium) for labels, 9 to 11 sp,
letter-spaced about 0.08 to 0.14 em, uppercase. Titles 15 to 18 sp semibold; task text 13 to 16 sp medium.

Shape: widget card radius 24 to 28 dp; keys and sliders fully round; inner content radius 14 to 18 dp. Card padding
14 dp. Row heights 29 to 40 dp, one hairline above each row. Dot grid 14 dp (widgets) or 20 dp (screens), dots at
about 15% ink.

Depth: one soft shadow under the card; keys sit a hair above their panel; sliders have an inset track and a raised
knob. Nothing floats higher than that.

Motion: things settle with a small spring, no bounce for show. Presses scale to about 0.9 to 0.98. A haptic tick
for choosing, a click for ticking. Widgets can't animate, so they use haptics and instant, clear state changes.
The Vinyl widget is the one that moves, and the one that looks real (metal, vinyl, light from the top left): the owner
asked for that. Its movement always says something: turning = playing, arm on = playing, white line = how far.
The Film roll looks real too (a rendered can and film on the plain dotted card), also at the owner's wish.

## The widget recipe

Every widget is one card built the same way:

1. **Card:** `bg` surface, dot grid, hairline edge, soft shadow, radius 24 to 28 dp.
2. **Identity:** a title in the sans, a mono caption under it (date or count).
3. **No day ring or strip.** Dials are a flat face with one progress arc. Never a ring around something the user chose
   to make special (a favourite).
4. **Content:** hairline rows or a single large item, ink on grey. What the owner wrote is never cut: a task takes as
   many lines as it needs, and the tasks spread evenly down the card. The Tasks widget keeps its dial and its circles
   on the left (a version with circles on the right and no dial was built and rejected).
5. **Control:** at most one slider and one key (`+ ADD / EDIT`). If there is no room for the key, the whole widget is
   the key. (Spend is all keys, because adding an amount with one tap is what it is for: four amounts and one ink key.)
6. **Sizes:** design the *smallest* size first; bigger sizes add rows and the dial, they never add decoration.
   One cell high or wide is its own design, chosen for its looks: one object (price tag, ticket, little TV) or one
   big thing (the sticker, the number of tasks, the cover) and nothing else.
7. **Empty:** a short sentence in the sans and a mono hint ending in an underscore.

## Paper on the grey: tickets

A ticket is a clean poster and a sheet of paper with a perforated edge; the poster shows through the holes. Nothing is printed on the poster and nothing dark lies over it. The paper has one
large figure (what is left, how long, how many days), one mono line and one round key; the rest is written on the same paper, further down, and seen by pulling it up. The state is in the
paper (whole, torn, punched), so no label has to say it. Red only on what is under way. The paper is the app's own surface with its dot grid and the tint of the hour, never white. The widget is the same ticket. Every ticket comes from one
drawing (`tickets/Face.kt`). Where a name is written on the paper, it is the movie's own lettering if that can be read there. The play key is ink from the left as far as it has been watched.

Movement follows the thing: a ticket grows into its large self, the next one slides over it, a stub follows the finger and springs back or falls, a hole is punched and its piece drops.
Springs, never a fade in place of a movement; nothing jumps at the start or the end.

## Before you ship a new widget

Ask:

1. Could a person say what it's for after half a second?
2. Is everything on it either content or information (nothing purely decorative)?
3. Is red used only for *now* or *needs you*?
4. Are labels mono capitals and content sans, and nothing else?
5. Is every choice a slider and every action a key?
6. Does it work at the smallest size with nothing cut off, in light and in dark?
7. Does it tap the same way as the others (row ticks, slider switches, key opens, empty area opens the app)?

## Where it lives in the code

- Colours and the dial: `todo/TodoArt.kt` (`Pal`, `TodoArt.drawDial`, `TodoFonts`).
- Moodboard panels, sliders, labels: `ui/Tone.kt` (`glass`, `glassInset`, `glassPick` draw the flat Dial surfaces;
  `Tone.dial`, `dialPal`, `DialMono`).
- Fonts: `res/font` (Plus Jakarta Sans, DM Mono; licences `JAKARTA-OFL.txt`, `DMMONO-OFL.txt`).
- Reference widgets: `todo/TodoWidget.kt` (list, slider, key) and `widget/StickerWidget.kt` (single item on a tile).
