# Tickets: every film they have watched, as a torn cinema ticket

Status: the owner chose the look (2, multiplex) and kept the four-squares icon. **Not built: wait for their word.** They want
to choose one more widget first; then everything chosen is built together (see also `2026-12-23-work-meter-design.md`).
**Still open:** the ticket box, A (stacked) or B (three in a row). B was recommended; ask if they have not said.

## Why
Playful and personal, a collection that grows by itself. Its own widget, because the moodboard's shows one sticker out of
everything and tickets would get lost; the moodboard's data, so that nothing is entered twice.

## Where it comes from
Films on the moodboard marked as watched: poster, title, `watched` date, `info` (year, length, director), `rating`. Films
already marked become tickets on the first day. The number is the order in which they were watched.

## Widget
- A slightly messy pile of three, the latest on top. Landscape ticket: the poster in colour with title, stars, year and length;
  a white stub with date, barcode (only looks) and number, notches where it tears.
- Tap the ticket: the next film comes to the top. Tap the round key with four squares: the ticket box. Beside it the number of films.
- Small size: the same pile upright. In dark mode the card is dark, the tickets stay the same.

## App ("Tickets", LATEST / BEST)
- By month, each with the number of films and hours. A: large tickets tucked under each other. B: three upright ones in a row.
- A ticket opens large. TURN OVER: the back, with a handwritten thought, stars, the date and CHANGE. SEE FILM: the film on the
  moodboard.

## Rules
- The date is when they tapped "watched", so it can be corrected on the ticket.
- Taking back "watched" takes the ticket away; what was written on it must not be lost by a slip.
- Long titles wrap, never cut.

## Decided against
Old cinema (1) and clean (3) tickets, the word ALL on the key, tickets only inside the moodboard, a list of its own.
Films seen in the Tonight player do not appear by themselves; perhaps later.

## Left to the builder
No films yet, films without a poster or length, numbers after a date is changed, whether the thought is the sticker's own note.

`ticket-stubs/draw.js` (widget) and `box.js` (app) draw the pictures. They need the posters (`images.metahub.space`) and the fonts
Oswald and Alfa Slab One beside them. No pictures are kept here, because real posters do not belong in a public repository.
