# Stickerbook: how to work on this app

One Android app (Kotlin, Compose, Glance) with eleven home screen widgets. Eight open their own screen of the app: the moodboard
(stickers), Tasks, Steps, Spend, Work, Tickets, the Film roll (one photo a day) and the Typewriter (types what is said). TV is a pixel man who reacts to all the others and has no screen. Music shows what any app is playing and opens that app; Vinyl shows the same music as a record player. The icon in the app drawer opens the widget
collection (`gallery/`): all eleven on one screen, + adds one, tapping one shows it large; the apps still open from their widgets. It is a personal app for one person's phone.

## How the owner wants to work

- They are not a programmer and follow along on a phone. Use plain, short language: what changed and what they will
  notice, not code or file names.
- **It only has to work well on their phone.** No store listing, other-device support or settings "for other users".
- **Pictures first for anything visual.** Show 2 or 3 clearly different designs as pictures, let them pick, then
  build. A small fix to something already chosen doesn't need this.
- When they ask a question, answer it. Don't build until they say so.
- Do what was asked. List other findings at the end instead of building them.
- They dislike generic ideas. Suggest things that make the app easier to use, not decoration.
- If something can't be checked without their phone, say so before spending builds on it, and in the final report.
- If a fix fails twice, stop and offer to go back to the version that worked.
- No pull request unless asked, and don't keep offering one.
- Never commit signing keys or passwords.

## Design

Follow `DESIGN.md` ("Dial"). Already rejected, so don't bring back: the time-of-day ring and its 00-24 labels, glass
and blur, a ring around favourites, the orange design, decorative extras, the floating pop-up window, the Tasks widget
with circles on the right and no dial ("words first").

## Building and checking

- There is no Android SDK in the cloud session; compiling happens only in GitHub Actions (`build-apk.yml`), and only
  when started by hand. It takes about 3 minutes.
- `preview=true` runs `*LogicTest*` and `*PreviewTest*` and prints pictures of the Tasks, Steps and Spend screens in the log.
  `preview=false` publishes an installable release. The moodboard has no preview.
- Check what changed once, and do one full run at the end. Don't re-run checks that passed.
- Every Robolectric test class has the `Settled` rule (also those that only draw widgets); tests that open a Compose screen use `screenRule()` inside it, or `closeScreen()` when opened by hand (`Settle.kt`): without
  them later tests in the same process hang for a minute each, and a found sticker is now and then missing from the pictures.
- Every release must install over the last one and keep the owner's stickers, tasks, steps and spending.

## Code rules worth knowing

- Saved files go through `data/SafeFile.kt` (keeps the previous version, never overwrites a damaged file).
- The app and the widgets change the same data: change it with `TodoStore.update` / `Library.update` / `SpendStore.update`,
  never by saving a list held in memory.
- Widgets are one picture with invisible tap areas. Bump the widget's `REV` to force a redraw.
- Step and nudge dates are worked out in `steps/StepTime.kt`, with tests in `LogicTest`.
- Spend (`spend/`): whole rupees only, and every rule about money is in `Money.kt` (`Rules`), with tests in `SpendLogicTest`.
  An EMI or autopay is typed in once and joins its day's spending by itself when the date comes; money lent or borrowed
  never counts as spending. The app must never read the bank, messages or payment apps. DM Mono has no ₹: use
  `SpendFonts.mono`. A bill's sticker is a file kept by `BillPicture.kt`; for a well-known name it is the icon of the app on
  the phone, or else Apple's public app search (only the name is sent), and `Logos.kt` must rather find nothing than the
  wrong one (its tests hold real answers). Apple refuses more than about 20 searches a minute.
- Widgets can't use the app's own fonts: text in one is drawn into the picture. Work's seconds (`work/WorkWidget.kt`) are small pictures sent
  every second while the screen is on; that needs the app alive, which Music's notification access does. Without it a plain Chronometer shows.
- While the meter runs, `work/WorkLive.kt` shows it as Android 16's live notification (OnePlus: Live Alerts, which the owner switches on for the app). Android forbids a layout of
  our own in one, so only the red clock (`WorkArt.badge`) is ours; it is sent again every minute. Swiped away it stays away until the next start.
- Shopping links on the moodboard (`links/Shop.kt`, `PackArt.kt`, `CutOut.kt`) are drawn as a pack with a price label. What a shop's page says is read by
  `LinkMeta.kt` and, for shops that refuse that, by `res/raw/read_page.js` in the hidden browser; check that script with `node app/src/test/js/read_page_check.js`.
  Rather no price than a wrong one, and never overwrite a name or price the owner typed. No real product photos in this public repository
  (`src/test/resources/shop` holds rendered ones).
- Dark is real black (`Pal.DARK`; the owner's wish of 26 December 2026), the same colours as in Tonight: change them in both apps together.
- Tickets (`tickets/`, design: `docs/superpowers/specs/2026-12-24-tickets-app-design.md`): a film's ticket is its sticker on the moodboard; what a sticker doesn't know (evenings,
  the stub, advance tickets, shows and their holes, which film was better) is in `tickets.json`, changed only with `TicketStore.update`. `Life.kt` works out the
  state of every ticket (tests in `LifeLogicTest`): an evening ends at 6:00, 25 episodes on a pass, one scene seen again doesn't count as watched again.
  Once every episode of a show is seen, its passes are one ticket (`Life.passes`, `Whole`) that waits for the owner to tear it, however long; torn (`Show.torn`) it is one
  ticket in Seen. Episodes that come out later are a pass in Seasons again, and are torn onto the same ticket.
  A show has everything a movie has: days that can be changed (`Life.on`; `Show.days` lies over what Tonight says), its evenings and the episode under way from Tonight
  (`Show.runs`, `Show.now`), a note (`Show.note` without a sticker), seen again, given up, ALL SEEN (`Life.finish`: those episodes have day 1, "nobody knows"), and a place in the widget
  (`Pile.all`). Only movies have a number and are compared.
  No stars and no stamps: the owner had them taken out (old stars are kept in the data). No real film posters in this public repository; tests paint
  their own (`MadeUp.kt`).
- A large ticket fills the screen: the poster as it is (no name printed on it, nothing dark over it), and paper with a perforated edge below, which is pulled up to write on (`Back.kt`). The paper is
  the grey of every other screen with its dot grid, never white (the owner's wish).
  One drawing makes every ticket, large, small and in between (`Face.kt`, in units of a screen 412 wide). Tonight had tickets too for a day; the owner had its earlier look brought back, so it
  has none. `Sharp.kt` fetches a sharp copy of a poster for the full screen, only if it's the same picture (the
  sizes at metahub are sometimes different posters). The widget is one ticket too (`TicketArt.kt`). Everything that moves in the app is in
  `Deck.kt`; movement has to stay smooth ("non negotiable" for the owner), so nothing is measured or loaded while something moves.
- Under a large ticket lies a row of small posters with everything else on its pile (`Others.kt`; the owner picked it from three drawings). It lies still on the screen while tickets pass above it, moves
  by itself when slid along (`Deck.roll`) and only then brings the large one, so no large poster is loaded for tickets that merely pass. One ticket alone has no row and more room (`Face.cut`, `Face.lift`, `Deck.rows`).
- A movie's own lettering (`tickets/Lettering.kt`; title logos of metahub by IMDb number) stands in place of its name on a ticket's paper, never on the poster. In its own
  colours if they can be read there, else in ink, else the plain name. It is fetched only while nothing moves. Tonight has a copy of the same rule: change both.
- Movies and TV shows can be hidden from the moodboard (its settings, `LibraryData.hideFilms`): they stay in the library and in Tickets. Ask `LibraryData.shows`.
- Tonight, the owner's video player (a separate app), puts the movies on the phone on the moodboard, and one seen in either app is seen in both. It also
  sends shows, evenings, places and torn stubs; Tickets plays a title there (`TicketsActivity.play`)
  (`tickets/Tonight.kt`, tests in `TonightLogicTest`). Tonight asks through `TonightDoor`, which opens for no other app; we never ask it anything. A film thrown
  away stays away (`tonight.json` remembers it). Not seen in Tonight never takes a ticket away: its date would be lost.
- One Collection (its own private repository, `one-collection`) is the owner's new app that joins all of this; it began as a copy of this code. `move/` hands it a copy of everything saved here:
  `MoveDoor` opens only for `com.stickerbook.one` signed with the same key and only reads. `Crate.kt` is the same file in both apps: change both, and add every new saved file or folder to its lists.
- Film roll (`film/`): the rules about days are in `Roll.kt` (tests in `FilmLogicTest`). One photo a day; today's can be swapped until midnight
  (ten minutes' grace), a missed day stays blank and is never pointed out. The app keeps its own copy in `files/film/`, which Google's backup
  leaves out (`xml/backup_rules.xml`): with its 25 MB limit, the photos would stop stickers, tasks and spending from being saved. Everything is drawn in
  millimetres by `FilmArt.kt`, under see-through pictures of a rendered can (`docs/superpowers/specs/one-frame/`). No real photos in this public
  repository; tests use painted ones (`Album.kt`). A screen holds on to the photos it shows: the shared memory drops them when large ones are opened.
- TV (`tv/`): what he does and says is decided in `Mind.kt` (tests in `MindLogicTest`), his room is `Room.kt`. He only knows what the other
  widgets already keep; anything that changes one of them calls `Tv.look`. His channel follows the widget used last
  (every widget tap, and music starting, calls `Tv.used`) until another is used, he sleeps, or a new day starts at 6:00. He speaks briefly, in the first person, and never scolds.
- Music needs notification access (`music/MusicListener.kt`). It must never read notifications, only players.
- A widget tap must open one of our own activities, never a settings page or another app directly (see
  `music/OpenMusic.kt`): the direct tap was silently lost on the owner's phone.
- One card in recent apps: the icon, widgets, notifications and shares all go through `OpenScreen.kt`, which moves the
  asked screen to the top of the one task without closing the others. Back always leaves for the home screen.
- Vinyl (`music/VinylWidget.kt`) uses plain RemoteViews, not Glance: the home screen runs its animations (`res/anim`,
  through `layoutAnimation`). Any update, even a partial one, makes the home screen apply the whole widget again, so
  whatever an update adds starts over: the turning light is therefore a fixed ProgressBar in the layout, and a finished
  arm is replaced by a still one. The arm's
  turning point is written in both `VinylArt` and `res/anim/vinyl_arm_*`: change them together.
- Every widget has a small design for one cell high (2x1) and one cell wide (1x2): looks first, hardly any information. When it is used is decided
  in `widget/Small.kt`; the drawings are in `SmallArt.kt` (TV: `TvArt.kt`, Vinyl: `VinylArt.kt` and `layout/vinyl_small.xml`), the pictures and taps
  in `SmallPreviewTest`. A tap opens the widget's screen, except Work (starts and stops), the keys of Music and Vinyl, and TV.
- Widget pictures are drawn at the size `widget/Crisp.kt` gives: finer than the screen, but under Android's limit.
- Glance widgets only redraw soon after another update if their `REV` changes: use their `refreshAll`.
- Dates (`dates/`, design: `docs/superpowers/specs/2026-12-27-dates-and-tasks-design.md`): one shared photo is read on the phone (`Reader.kt`, offline), shared words by `Finder.kt` alone (tests in `FinderLogicTest`;
  rather no date than a wrong one). With a date the sheet asks (`FoundSheet.kt`); KEEP makes a sticker with a label (`DateTag.kt`) and its task at once. The task leads: `Dated.follow` changes the label when the
  task changes, and takes it off when the task is thrown away before its day. The moodboard widget shows by itself what is on today or tomorrow (`Dated.first`).
- A task holds a time, a reminder, steps, a note, a photo (`files/tasks/`, left out of Google's backup) and a sticker. When it reminds is worked out in `Remind` (tests in `RemindLogicTest`), by an exact alarm.
  A task with a picture opens as a page (the picture large, the date's label on it), one without as a short sheet with a line for each thing (`TaskPage.kt`; the owner's pick, "A with B's
  lines"). There is no list to choose and no SAVE: the day decides the list (`Draft.kt`), and leaving in any way keeps what was changed.
  On the Tasks widget steps and notes are written out only when no other task has to make room for them.
- Typewriter (`voice/`): `Desk.kt` runs a talk from the first word to its page (tests with a made-up microphone in `DeskLogicTest`). It listens only from a tap until the next one (at most 30 minutes), and voice and words
  never leave the phone. Google's newer listener on the phone (`NewEar`, asked for en-IN) understood the owner's mixed Hindi and English best; when Android refuses it, `PhoneEar` shows words meanwhile and the recording is listened to
  again afterwards. The quiet end is cut off first (`Wav.end`), as listeners make up words for it. Two sessions of a listener need a pause between them.
- The phone's language model writes title, summary and tasks (`Sum.kt`); Android allows it only for an app on the screen, so what couldn't be finished waits (`Page.stage`) until the app opens. A day is never the
  model's idea: `When` reads it from the words, rather none than a wrong one. Hindi is shown in English letters (`Latin.kt`), the original is kept. All of it is tested in `WordsLogicTest`.
- A tap on the widget's keys starts `TypeService` directly and stops by a broadcast: no screen may open, not even an invisible one (the owner saw it as the app opening and closing). Android allows a
  widget tap the microphone; `TapTalk`, the invisible screen, is only the way out if a phone refuses. So title, summary and tasks are written when the page is opened. The voices are in `files/voice/`, left out of Google's backup.
  The machine is five rendered pictures of one frame (`TypeArt.kt`; model in `docs/superpowers/specs/typewriter/`): a pressed key is cut from a picture where every other row is down.
- Notification numbers: 7 is the moodboard's unlock service, 8 is the Steps nudge, 9 is Work (the live card and its question), 10 Tickets, 11 a task's reminder (tagged with its id), 12 the Typewriter while it listens. Alarm numbers: 11 Spend, 12 and 13 Work, 14 and 15 TV, 16 Film roll, 17 Tickets, 18 task reminders, 19 Typewriter (midnight).
- The pictures in the phone's widget panel (`picker_*.webp`) are drawn by `PickerPreviewTest`; redo them when a widget's look changes.
