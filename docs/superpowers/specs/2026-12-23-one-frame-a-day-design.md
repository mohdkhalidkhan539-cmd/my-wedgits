# One frame a day (film roll)

Status: **approved ("Create it") and built** (build 85). The owner picked the film roll out of three looks and asked for it more realistic, on
the app's own grey dotted card, with its app. Pictures of what was approved: `one-frame/widget.jpg`, `app-1.jpg`, `app-2.jpg`, `app-dark.jpg`.

- One photo a day becomes the next frame on a film; a month is one roll in a can. The can shows the date. Today's frame is empty with a
  red plus until it is taken; a tap takes or picks a photo, a tap anywhere else opens the app.
- Rules: today's photo can be swapped until midnight; a missed day stays blank; the app keeps its own copy, on the phone only.
- App, a slider of three: **Roll** (the film hangs out of the can; pull it to go back in time), **Month** (all days on one sheet),
  **Shelf** (a can for every month). A frame opens large with one line of the owner's words and a key that saves it to the gallery.
  The play key runs the month as a tiny film.
- The look: the can and film are rendered in Blender (`r.py`, textures by `tex.js`, put together by `comp.js`; needs `pip install bpy`).
  In the app, the empty can, its shadow and the film's shine are see-through pictures (`lay.py` renders them, `layers.py` makes them
  see-through, `pack.py` writes them into the app); `FilmArt` draws the label, date, film and photos under them, all in millimetres.
- Decided while building: a can has its own colour every month (December yellow, January lavender); a photo that arrives within ten minutes
  after midnight still counts for the day it was asked for; the film's photos stay out of Google's backup (its 25 MB are for everything
  together) but move along to a new phone by cable; TV got a channel for it, and he takes the picture along with you.
- Photos on the pictures are painted stand-ins; no real ones in this public repository.
