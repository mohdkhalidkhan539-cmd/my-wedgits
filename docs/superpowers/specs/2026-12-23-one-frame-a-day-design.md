# One frame a day (film roll)

Status: the owner picked the film roll out of three looks and asked for it more realistic, on the app's own grey dotted card, with its
app. Pictures of that: `one-frame/widget.jpg`, `app-1.jpg`, `app-2.jpg`, `app-dark.jpg`. **Not approved yet. Not built: wait for their word.**

- One photo a day becomes the next frame on a film; a month is one roll in a can. The can shows the date. Today's frame is empty with a
  red plus until it is taken; a tap takes or picks a photo, a tap anywhere else opens the app.
- Proposed rules: today's photo can be swapped until midnight; a missed day stays blank; the app keeps its own copy, on the phone only.
- App, a slider of three: **Roll** (the film hangs out of the can; pull it to go back in time), **Month** (all days on one sheet),
  **Shelf** (a can for every month). A frame opens large with one line of the owner's words and a key that saves it to the gallery.
  The play key runs the month as a tiny film.
- The look: the can and film are rendered in Blender (`r.py`, textures by `tex.js`, put together by `comp.js`; needs `pip install bpy`).
  To build: the empty can, its shadow and the film's light and shadow become pictures in the app; the date and the photos are drawn into them.
- Photos on the pictures are painted stand-ins; no real ones in this public repository.
