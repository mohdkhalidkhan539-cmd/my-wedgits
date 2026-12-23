# Work: a timer that looks like an auto rickshaw's meter

Status: the owner chose the look (widget C, pictures in `work-meter/`). **Built (first in build 83).** One more
widget is to be designed first.

## Why
One tap when they start working, one tap to stop, and it adds up. A plain start/pause timer felt too simple, so it looks
like the electronic meter in a rickshaw: glowing red numbers behind dark glass, set in the app's own Dial card.

## Widget
- Long glass across the card. Left: this sitting (H:MM:SS, live). Right: today's total and a column of lights per day of the
  week, today the brightest. Below: lamp, WORKING / ON BREAK with SINCE, and one key, START (ink) or STOP (paper).
- On a break the numbers go dim, the left shows today's total, the right the week's.
- Small size: the time, the week's lights, the key. Light and dark; the glass is the same in both.
- The key starts and stops without opening the app. Anywhere else opens it.

## App ("Work", TODAY / WEEK / MONTH, START/STOP always at the bottom)
- Today: the glass with this sitting, today and what is left of the day's goal (ten lights); sittings with the breaks between;
  "Add time I forgot"; the goal, changed with - and +.
- Week: total, compared with last week by now; lights per day with a line at the goal; days; usual day, longest sitting,
  usual start.
- Month: calendar with hours, a small mark on days that reached the goal; a tapped day shows its sittings.
- Fix a sitting: start and stop by 5 minutes, delete.

## Rules
- It counts from the saved start time, so locking, closing or restarting the phone loses nothing.
- Breaks are not work. All sittings of a day add up.
- After 3 hours without a stop: one quiet notification asking if they are still working.

## Decided against
Fare in rupees ("fun, but not needed there"), steel case, number wheels, the flag, HIRED / FOR HIRE, separate names for kinds of work.
Time left (A) and break (B) in place of the week's lights on the widget.

## Ways to build it
- **As built:** a widget cannot use an app's own font, so the seconds are small pictures sent by the app every second while the screen is on (this needs Music's notification access, which keeps the app alive); without it Android's own `Chronometer` stands there in a plain font. First idea: plain RemoteViews with the glass as a picture and a `Chronometer` on top, in a seven-segment font
  of our own with a glow. The home screen counts the seconds itself, so nothing runs in the background.
- Redrawing the picture every second: Android does not allow it in practice.
- A running service: costs battery and shows a permanent notification.

## Left to the builder
A sitting that passes midnight, the first day with nothing in it, whether a break that never ended still says ON BREAK the
next morning, sizes between small and wide.

The pictures were drawn by the `.js` files in `work-meter/` (`swap.js` widget, `app.js` light, `dark.js` dark).
