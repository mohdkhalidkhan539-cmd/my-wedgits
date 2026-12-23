# Shopping links: a toy-shop pack

Status: picked by the owner on 2026-12-23 (option C of three), built in build 86.

**Why.** "If I share something or add a url from an app like Amazon, Flipkart and other shopping apps, add them as a sticker
with a price tag on it."

**Picture:** `shop-packs/pack.jpg` (made-up products).

**What it looks like.** A coloured card with a hang hole; under a clear bubble the product itself, cut out; its name; the shop
in small capitals; a yellow label with the price. No price found: no label. No photo found: the shop's icon.

**How it fills itself in**
1. The shared text gives the name and the shop at once, so there is a pack on the board straight away.
2. The page is read the plain way: what it tells search engines (`links/LinkMeta.kt`).
3. Shops that refuse that (Amazon, Flipkart, Myntra…) are opened in the hidden browser, which runs `res/raw/read_page.js`.
4. Still no price or photo: tried again when the board opens, for three days. The price can always be typed on the sticker's card.

**Rules**
- Rather no price than a wrong one: struck through, instalment and "off" amounts are never taken.
- The price is the one from the day it was saved. It is not followed.
- A name or price the owner typed is never overwritten.
- Shop links saved before this became packs once, keeping their names.

**Approaches considered:** (A) a swing tag on a string; (B) a price-gun label on the plain cut-out; (C) the pack, picked.
