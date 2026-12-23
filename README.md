# Stickerbook for Android

Turn photos into die-cut stickers, keep them in collections, and show one at a time on your home screen.

- **Cutout:** Google ML Kit removes the background on your phone. Nothing is uploaded.
- **Automatic tags:** every photo is tagged on the phone ("Dog", "Flower", "Car", "Selfie"…). Photos you added before this version get tagged quietly in the background. Tags show on the back of each sticker: tap × to remove one, **+ Tag** to add your own.
- **Board:** an edge-to-edge canvas. Stickers pack themselves close together without overlapping. Drag to look around, pinch to zoom.
- **Adding:** the **+** button (bottom-left) opens **Photo** or **Note**. The camera is bottom-right, and you can share photos to Stickerbook from any app. New stickers are pasted down with a little curl, a thump and confetti.
- **Note stickers:** torn-edge sticky notes in a random paper colour, written in Markdown: headings, **bold**, *italic*, ~~strike~~, lists and tappable checklists, with a toolbar. ↗ opens focus mode for long notes. Closing a blank note throws it away.
- **Sticker card:** tap a sticker. Photos sit on a paper card: **Note** flips it over to a lined back where you can write, see the date and its tags. Save, Share, and Delete (it peels off, with Undo).
- **Links (Raindrop-style):** share a link to Stickerbook from Chrome, YouTube, Instagram or any app, or use **+ → Link** (a copied link is filled in for you). It becomes a bookmark card sticker: the page's cover picture, site icon and name, bold title and one line of description, with a white die-cut edge. Everything is filled in automatically. **From a shop (Amazon, Flipkart, Myntra…) it becomes a toy-shop pack instead:** the product cut out under a clear bubble, its name, the shop and a yellow price label. The price is the one from the day you saved it; tap the yellow label on the sticker's card to change it. When a site won't describe itself (many shops and social sites), the app opens the page invisibly, reads its title and photographs the top of it as the cover. Tap a link for **Open** (opens in YouTube, Maps, Spotify… or your browser), **Share** and **Delete**. The back holds the title (yours to change), your note, tags and the full link.
- **Search:** long-press an empty spot on the board. It searches tags, notes, the backs of stickers, link titles, descriptions and sites, and collection names. Chips filter by kind: Photos, Notes, Videos, Articles, Products, Places, Music, Links. Non-matches fade to grey, and chips jump to other collections that match. The search bar sits above the keyboard.
- **Looks:** the background light follows the time of day (night blue, dawn peach, warm morning, golden evening, violet dusk). Every sticker catches a slow glint now and then. When you open the app, the stickers drop onto the board one by one. After a few seconds without a touch, the buttons fade away and the board looks like a wallpaper. Touch anywhere to bring them back.
- **Hero sticker:** one sticker per collection is shown about 60% bigger in the middle, with a rainbow shine. They're your favourites: tap ☆ on a sticker's card, as many as you like. A favourite is a favourite in every collection it's in. With none, every sticker is the same size. The hero's card shimmers with a rainbow.
- **Timeline:** pinch out past the whole board and let go when "Release for timeline" appears. Your stickers rearrange into scrapbook pages by month, newest first. Pinch in, or tap the pill at the top, to go back.
- **Merging into a scrapbook page:** long-press a sticker, tap others (photos, notes, links), then tap **Merge**. They become one scrapbook page: cream journal paper with each piece taped down and the date handwritten in the corner. Tap the page to open it large, then tap any piece: it lifts off and opens its own card, and closing it brings you back to the page. **Unmerge** puts the pieces back as separate stickers.
- **Collections and widget settings:** behind the gear (top-right) or the count bubble (top-left).
- **Tasks widget:** a second home screen widget, *Tasks*: a to-do card in the Dial look (warm grey, a dial whose ring is the day with a red dot for now), in light or dark (it follows Stickerbook's own theme setting). It resizes: a bigger widget shows more tasks. Tap a task to tick it. The switch at the top right steps through **Today**, **Upcoming** and **Anytime** (each widget remembers its own). **Add/Edit Task** opens the Tasks app on that list; on a widget too small for the button, tap anywhere else on the card.
- **Tasks app:** opens only from the widget, separately from the moodboard, in the moodboard's look (the day's light, the dot grid, glass). Three lists with a sliding switch; add a task from the glass bar at the bottom, with **Priority** (shown first, coral), **Routine** (Today: comes back un-ticked each morning) or a date (Upcoming: Tomorrow, Weekend, Next week or any date; it moves to Today on its day). Tap a task to rename it, move it to another list or delete it (with Undo). Ticked tasks clear overnight.
- **Spend widget:** what today cost. Tap **+10**, **+20**, **+50** or **+100** to add it without opening anything, **OTHER AMOUNT** for a small typing screen, **UNDO** to take the last one back. Tap anywhere else for the app.
- **Spend app:** the month as a calendar with what each day cost. **Bills** holds your EMIs and autopays: type one in once and it counts itself on its date every month. **Owed** is money between you and others. A bill's date wears a sticker: your own photo, cut out, or the logo of a well-known app. Everything is typed in by you; it never reads your bank or messages.
- **Work, Tickets and TV widgets:** Work is a red-lit meter: tap to start, tap to stop. Tickets shows cinema tickets for the films you marked as watched. TV is a pixel man at home who reacts to all the other widgets.
- **Film roll widget:** one photo a day on a roll of film. Tap the red plus to take or pick today's photo; tap anywhere else to open the film: pull it to go back in time, see a month on one sheet, or every month as a can on a shelf. You can swap today's photo until midnight and write a line about each day.
- **Home screen widget:** one sticker or note, changing every minute, every 10 minutes, hourly or on unlock. Tap it to open the app.

Needs Android 10 or newer with Google Play services (normal on most phones).

---

## Build in the cloud (no computer needed)

GitHub builds the app for you and puts the APK on the **Releases** page.

**One-time setup:** in the repo's **Settings › Secrets and variables › Actions**, add the four
signing secrets: `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and
`SIGNING_KEY_PASSWORD`. Every build is signed with this same key, so each new APK installs as an
update over the last one. Keep a copy of the key somewhere safe.

**Each time you want a new app:**
1. Open the repo's **Actions** tab › **Build app** › **Run workflow**. Pick the branch, and optionally say what changed.
2. Wait about 3–5 minutes until the run turns green.
3. On your phone, open the repo's **Releases** page, tap the newest `Stickerbook-N.apk` and install it.
   The first time, Android asks you to allow installs from your browser.

The very first cloud build is signed with a different key than a build made in Android Studio, so
uninstall the old app once before installing it (this deletes the stickers saved in it).

---

## Build and install on a computer with Android Studio (first time ≈ 20–30 minutes)

### 1. Install Android Studio
Download it free from <https://developer.android.com/studio> and install it with the default options.
On first launch, let it download the Android SDK when it asks.

### 2. Open the project
1. Unzip `Stickerbook-Android.zip` somewhere easy, like your Desktop.
2. In Android Studio: **File › Open**, then pick the unzipped **Stickerbook** folder (the one that contains `settings.gradle.kts`).
3. Wait for **Gradle sync** to finish (progress bar at the bottom). The first sync downloads a lot, about 5–10 minutes.
   - If it says *"SDK location not found"*, choose **File › Project Structure › SDK Location** and let it pick the default SDK.
   - If it offers to update the Android Gradle Plugin, choose **Don't remind me** for now.

### 3. Get your phone ready
1. On the phone: **Settings › About phone**, then tap **Build number** 7 times. It says *"You are now a developer"*.
2. **Settings › System › Developer options**: turn on **USB debugging**.
3. Plug the phone into the computer with a USB cable. On the phone, tap **Allow** on the *"Allow USB debugging?"* prompt.

(Wireless works too: Developer options › **Wireless debugging**, then in Android Studio use **Pair Devices Using Wi-Fi**.)

### 4. Run
At the top of Android Studio, your phone should appear in the device list. Press the green **▶ Run** button.
The app installs and opens on your phone, and the Stickerbook icon stays in your app drawer.

### 5. Add the widget
Long-press an empty spot on your home screen › **Widgets** › **Stickerbook** › drag **Sticker** onto the screen.
Resize it however you like. Choose how often it changes in the app: gear › *Home screen widget*.

---

## Good to know
- **First sticker:** Google Play services may still be downloading the cutout model (a few MB). The app waits and retries by itself, and later stickers take about a second.
- **"On unlock":** Android only tells apps about unlocks while they're running, so this option keeps a tiny service alive with a quiet notification. Android requires that notification. Pick a timed option if you'd rather not have it.
- **"Every minute" timing:** when the phone is idle, Android may stretch it to every ~9 minutes to save battery. As soon as you use the phone, it catches up.
- **Your stickers:** they live only on your phone, inside the app. Uninstalling the app deletes them, so use **Save** on any sticker you want to keep in your gallery.
- **Updating from the first version:** your stickers and collections carry over. Open the new project and press ▶ Run, the same way as before.
- **Fonts:** notes use the Caveat handwriting font, tickets use Oswald and the little TV uses Silkscreen (all SIL Open Font License, see `CAVEAT-OFL.txt`, `OSWALD-OFL.txt` and `SILKSCREEN-OFL.txt`).
- **Build errors:** copy the red error text from Android Studio's **Build** window and send it to Claude. It's usually a one-line fix.

## Steps widget

A step counter widget (from 2×1 up) with its own app, opened only from the widget. It reads the phone's step sensor, shows today against a goal on a dial with the last 7 days as bars, and the app adds week/month history and an optional 17:00 nudge. Same Dial look as the others (see `DESIGN.md`).
