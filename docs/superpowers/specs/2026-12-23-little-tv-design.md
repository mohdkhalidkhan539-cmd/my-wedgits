# Little TV: the pixel man at home

Status: the owner chose the look (2, little TV; `little-tv/chosen.jpg`). **Built (first in build 83).** Waiting with it:
`2026-12-23-work-meter-design.md` and `2026-12-23-ticket-stubs-design.md`.

## Why
Something alive between the tools: the little man from Steps has a home, and what he does comes from the owner's real day. Full
colour, but inside a retro object, because it stands beside the record player and the rickshaw meter.

## Widget
- The Dial card holds a small wooden TV: curved screen with fine lines, speaker, red lamp, metal knob. Pixel room in full colour;
  the picture follows him, so part of the room is seen. His words are subtitles; the number behind them is green in the corner.
- The knob is the channel, one per widget. It turns by itself to what is happening; a tap goes to the next channel.
- Tap him: a reaction. Small size: the screen alone. Dark mode: the card is dark; the TV stays.
- The window shows day, evening or night; at night his lamp is on, or he sleeps.

## What he does (pictures `little-tv/reactions-*.jpg`, drawn before the TV: the poses count, not the frame)
| Widget | In the room | He |
|---|---|---|
| Work | red meter on the desk | works along; chai when it stops; "Still going? Me too" at night |
| Music, Vinyl | record player | dances; headphones on when Work runs too |
| Steps | sofa | lies flat at the goal; asks for a walk when there are hardly any by evening |
| Spend | money pig | stares at a long bill on a costly day |
| Tasks | list on the wall | celebrates when all are done |
| Tickets | tickets on a string | popcorn after a film marked as watched |
| Moodboard | picture frame | hangs the new sticker, on a stool |

Also: asleep at night, annoyed when tapped again and again.

## Rules
- Something new (ticket, sticker, all tasks done, goal reached) shows for a few minutes; then what is going on now: Work, then
  music, then resting or sleeping.
- He speaks in the first person, short, and never scolds.
- Everything he knows is already in the app. Nothing new is read from the phone.

## Decided against
Ink (A), green handheld (C), full colour without an object (B), colour handheld (1). If the wood looks too brown beside the others,
the TV may be drawn in the app's grey: offered, not asked for.

## Left to the builder
What counts as a costly day (compared with the owner's own usual day), the hours of evening and sleep, several lines per
reaction, a channel whose widget has nothing to show, whether two poses can take turns (a `ViewFlipper`; to be tried on their phone).
No screen of its own was designed.

`little-tv/room.js` holds the room and every pose, pixel by pixel; `retro.js` the TV (needs the font Silkscreen beside it).

## As built

- Eight channels: work, music, steps, spend, tickets, moodboard, tasks, home. A turned knob stays two minutes, an answer to a tap eight seconds, news five minutes.
- Asked for after build 83: the channel follows the widget used last, until another one is used. News and the knob come before it for their few minutes; he still sleeps at night.
- He moves between two frames by a `ViewFlipper`, run by the home screen; the second frame holds only what moves.
- A costly day: at least twice the middle of the last 30 days that had spending (5 or more of them), and ₹200 above it; bills don't count.
