package com.stickerbook.app.tv

import com.stickerbook.app.spend.Money
import java.time.LocalDate
import java.util.Locale

/** The knob's places, one for each widget, and home. */
enum class Channel { WORK, MUSIC, STEPS, SPEND, TICKETS, FILM, BOARD, TASKS, PAGES, HOME; fun next() = entries[(ordinal + 1) % entries.size] }

enum class Pose { STAND, SIT, DANCE, CUP, LIE, WAVE, BILL, CHEER, POPCORN, SNAP, REACH, CROSS, SLEEP }

/** What is true on the phone right now; all of it was already in the app. Lengths in ms, moments as clock time (0: never). */
data class Life(
    val now: Long, val hour: Int, val minute: Int = 0, /** the app can move a clock on by itself */ val live: Boolean = false,
    /** length of the running sitting */ val working: Long? = null, /** since the last one stopped */ val rest: Long? = null,
    val music: Boolean = false, val steps: Int = 0, /** 0: steps aren't counted */ val goal: Int = 0,
    val spent: Int = 0, val costly: Boolean = false, val tasks: Int = 0, val done: Int = 0,
    /** number of the latest film and when it was marked */ val film: Int = 0, val filmAt: Long = 0L, val stickers: Int = 0, val stickerAt: Long = 0L,
    /** photos on this month's film, of so many days; whether today's is among them, and when it was added */ val photos: Int = 0, val days: Int = 31, val snapped: Boolean = false, val photoAt: Long = 0L,
    /** typed pages, and whether the typewriter is listening */ val pages: Int = 0, val listening: Boolean = false,
)

/** When he noticed something that has no time of its own, on [day]. */
data class News(val day: String = "", val tasksAt: Long = 0L, val goalAt: Long = 0L, val costAt: Long = 0L)

/** One picture: where he is, what he says, and the state of the room. */
data class Show(
    val channel: Channel, val pose: Pose, val x: Int, val say: String, val short: String, val osd: String, /** for the small screen */ val osd2: String = osd,
    val work: Boolean = false, val music: Boolean = false, val phones: Boolean = false, val night: Boolean = false, val eve: Boolean = false, val lamp: Boolean = false,
    /** ticks on the list of four */ val ticks: Int = 0, /** tickets on the string */ val films: Int = 0,
)

/** What the pixel man does. He speaks in the first person, is brief, and never scolds. */
object Mind {
    private const val MIN = 60_000L
    const val NEW = 5 * MIN
    const val CHOSEN = 2 * MIN
    private const val REST = 30 * MIN
    /** at night he goes to bed this long after a widget was used */
    private const val AWAKE = 10 * MIN

    private class Act(val c: Channel, val pose: Pose, val x: Int, val osd: String, val osd2: String, val lines: List<Pair<String, String>>)

    fun notice(n: News, l: Life, day: String): News {
        val o = if (n.day == day) n else News(day)
        fun at(old: Long, yes: Boolean) = if (!yes) 0L else if (old > 0) old else l.now
        return News(day, at(o.tasksAt, l.tasks > 0 && l.done == l.tasks), at(o.goalAt, l.goal > 0 && l.steps >= l.goal), at(o.costAt, l.costly))
    }

    /** Well above what they usually spend on a day; bills that come by themselves don't count. */
    fun costly(m: Money, today: LocalDate): Boolean {
        val from = today.minusDays(30).toString(); val d = today.toString()
        val days = m.spends.filter { it.bill == null && it.day >= from && it.day <= d }.groupBy { it.day }.mapValues { e -> e.value.sumOf { it.amount } }
        val before = (days - d).values.sorted()
        if (before.size < 5) return false
        val usual = before[before.size / 2]; val spent = days[d] ?: 0
        return spent >= usual * 2 && spent >= usual + 200
    }

    /** The knob, news and the widget [used] last: whichever came latest. Before any of them on a day (from 6:00), what goes on now. */
    fun show(l: Life, n: News, chosen: Channel?, chosenAt: Long, pokes: Int, used: Channel? = null, usedAt: Long = 0L): Show {
        val asleep = (l.hour >= 23 || l.hour < 6) && l.working == null && !l.music
        val fresh = listOf(l.filmAt to Channel.TICKETS, l.stickerAt to Channel.BOARD, l.photoAt to Channel.FILM, n.tasksAt to Channel.TASKS, n.goalAt to Channel.STEPS, n.costAt to Channel.SPEND)
            .filter { it.first in l.now - NEW + 1..l.now }.maxByOrNull { it.first }
        val morning = l.now - ((l.hour + 18) % 24 * 60 + l.minute) * MIN
        val last = used?.takeIf { usedAt in morning..l.now && !(asleep && l.now - usedAt >= AWAKE) }
        val news = fresh?.takeIf { last == null || it.first >= usedAt }
        val turned = chosen?.takeIf { l.now - chosenAt in 0 until CHOSEN && (news == null || news.first <= chosenAt) && (last == null || usedAt <= chosenAt) }
        val c = turned ?: news?.second ?: last ?: when {
            l.listening -> Channel.PAGES
            l.working != null -> Channel.WORK
            l.music -> Channel.MUSIC
            asleep -> Channel.HOME
            l.rest != null && l.rest < REST -> Channel.WORK
            l.hour in 17..20 && l.goal > 0 && l.steps < l.goal / 4 -> Channel.STEPS
            else -> Channel.HOME
        }
        var a = act(c, l, asleep, turned == null && news != null)
        if (pokes > 0) a = poked(a, l, pokes)
        val (say, short) = a.lines[((l.now / (30 * MIN)) % a.lines.size).toInt()]
        val night = l.hour >= 19 || l.hour < 6
        return Show(a.c, a.pose, a.x, say, short, a.osd, a.osd2, l.working != null, l.music, l.music && a.pose == Pose.SIT && l.working != null && a.c == Channel.WORK,
            night, !night && l.hour >= 17, night && a.pose != Pose.SLEEP, if (l.tasks == 0) 0 else l.done * 4 / l.tasks, minOf(3, l.film))
    }

    private fun act(c: Channel, l: Life, asleep: Boolean, byItself: Boolean): Act = when (c) {
        Channel.WORK -> {
            val late = l.hour >= 22 || l.hour < 5
            if (l.working != null) Act(c, Pose.SIT, 61, "WORK ${clock(l.working)}", clock(l.working),
                if (l.music) listOf("Do not disturb us" to "Do not disturb", "Us two and this song" to "Our song") else if (late) listOf("Still going? Me too" to "Me too", "Late shift, the two of us" to "Late shift")
                else listOf("Working with you" to "Working", "We are getting there" to "Getting there", "Head down, like you" to "Head down"))
            else if (l.rest != null && l.rest < REST) (l.rest / MIN).let { m -> Act(c, Pose.CUP, 61, "BREAK $m MIN", "$m MIN", listOf("Chai break for me too" to "Chai break", "I needed this chai" to "Chai time")) }
            else Act(c, Pose.STAND, 58, "WORK OFF", "OFF", listOf("Ready when you are" to "Ready", "My desk is tidy" to "Desk is tidy"))
        }
        Channel.MUSIC -> if (l.music) Act(c, Pose.DANCE, 38, "MUSIC", "MUSIC", listOf("I love this song" to "I love this", "Turn it up" to "Turn it up", "These are my moves" to "My moves"))
            else Act(c, Pose.STAND, 37, "MUSIC OFF", "OFF", listOf("Shall we put a song on?" to "A song?", "So quiet in here" to "So quiet"))
        Channel.STEPS -> when {
            l.goal == 0 -> Act(c, Pose.STAND, 46, "STEPS OFF", "OFF", listOf("I can't count steps yet" to "Not counting"))
            l.steps >= l.goal -> Act(c, Pose.LIE, 41, "${l.steps} STEPS", "${l.steps}", listOf("My legs are finished" to "Legs finished", "We did it. Now I lie here" to "We did it"))
            l.hour in 17..20 && l.steps < l.goal / 4 -> Act(c, Pose.WAVE, 45, "${l.steps} STEPS", "${l.steps}", listOf("Shall we go for a walk?" to "A walk?", "I could use some air" to "Some air?"))
            else -> Act(c, Pose.STAND, 46, "${l.steps} STEPS", "${l.steps}", listOf("${l.goal - l.steps} more for our goal" to "${l.goal - l.steps} more"))
        }
        Channel.SPEND -> Act(c, if (l.costly) Pose.BILL else Pose.STAND, 39, "TODAY RS ${l.spent}", "RS ${l.spent}",
            if (l.costly) listOf("We bought WHAT?" to "We bought WHAT?", "That is a long bill" to "Long bill") else if (l.spent == 0) listOf("Our pig is happy today" to "Happy pig") else listOf("The pig and I are fine" to "All fine"))
        Channel.TICKETS -> if (l.film == 0) Act(c, Pose.STAND, 38, "NO TICKETS", "NO FILM", listOf("Which film do we see first?" to "Which film?"))
            else Act(c, Pose.POPCORN, 44, "TICKET ${"%03d".format(Locale.US, l.film)}", "%03d".format(Locale.US, l.film), if (byItself) listOf("What a film!" to "What a film!", "I kept the ticket" to "Kept the ticket") else listOf("Another film tonight?" to "Another film?", "I still have popcorn" to "Popcorn?"))
        Channel.FILM -> "${l.photos}/${l.days}".let { n ->
            if (!l.snapped) Act(c, Pose.STAND, 46, "FILM $n", n, listOf("What do we keep from today?" to "A photo?", "My camera is ready" to "Camera ready"))
            else Act(c, Pose.SNAP, 46, "FILM $n", n, if (byItself) listOf("Got it. A good one!" to "Got it!", "That goes on the film" to "On the film") else listOf("I like today's photo" to "Nice photo", "One more, just for me" to "One more"))
        }
        Channel.BOARD -> if (byItself) Act(c, Pose.REACH, 36, "NEW STICKER", "NEW", listOf("Where should this go?" to "Where to?", "This one needs a good spot" to "A good spot"))
            else Act(c, Pose.STAND, 48, "${l.stickers} ${if (l.stickers == 1) "STICKER" else "STICKERS"}", "${l.stickers}", if (l.stickers == 0) listOf("My wall is empty" to "Empty wall") else listOf("I like looking at these" to "I like these"))
        Channel.TASKS -> (l.tasks - l.done).let { left ->
            if (l.tasks == 0) Act(c, Pose.STAND, 61, "TASKS 0", "TASKS 0", listOf("Nothing on our list" to "Nothing to do"))
            else if (left == 0) Act(c, Pose.CHEER, 61, "TASKS ${l.done}/${l.tasks}", "${l.done}/${l.tasks}", listOf("All of them. Done!" to "All done!", "Our list is empty!" to "List is empty!"))
            else Act(c, Pose.WAVE, 61, "TASKS ${l.done}/${l.tasks}", "${l.done}/${l.tasks}", listOf((if (left == 1) "Only one left" else "$left left on our list") to "$left left"))
        }
        Channel.PAGES -> if (l.listening) Act(c, Pose.SIT, 61, "LISTENING", "LISTENING", listOf("Slower, I am typing" to "I am typing", "I write down every word" to "Every word"))
            else Act(c, Pose.STAND, 58, "${l.pages} ${if (l.pages == 1) "PAGE" else "PAGES"}", "${l.pages}", if (l.pages == 0) listOf("Tell me something" to "Tell me") else listOf("I keep all you say" to "I keep it all", "My fingers are tired" to "Tired fingers"))
        Channel.HOME -> {
            val time = if (l.live) time(l) else null
            when {
                asleep -> Act(c, Pose.SLEEP, 10, time ?: "NIGHT", time ?: "NIGHT", listOf("Zzz" to "Asleep"))
                l.hour in 6..10 -> Act(c, Pose.CUP, 46, time ?: "MORNING", time ?: "MORNING", listOf("Good morning" to "Good morning", "First chai, then the world" to "First chai"))
                l.hour >= 17 -> Act(c, Pose.SIT, 44, time ?: "EVENING", time ?: "EVENING", listOf("Nice evening in here" to "Nice evening", "I am just sitting" to "Just sitting"))
                else -> Act(c, Pose.STAND, 46, time ?: "AT HOME", time ?: "AT HOME", listOf("I am here if you need me" to "I am here", "Quiet day at home" to "Quiet day"))
            }
        }
    }

    private fun poked(a: Act, l: Life, n: Int): Act = when {
        a.pose == Pose.SLEEP -> Act(a.c, a.pose, a.x, a.osd, a.osd2, listOf(if (n < 3) "Zzz. Not now" to "Not now" else "Five more minutes" to "Five minutes"))
        n >= 3 -> Act(a.c, Pose.CROSS, 46, "$n POKES", "$n POKES", listOf("Please stop poking me" to "Stop poking"))
        l.working != null && a.pose == Pose.SIT -> Act(a.c, a.pose, a.x, a.osd, a.osd2, listOf(if (n == 1) "Yes? I am busy" to "Yes? Busy" else "Let us finish this first" to "Finish first"))
        a.pose == Pose.LIE -> Act(a.c, a.pose, a.x, a.osd, a.osd2, listOf("I can't get up" to "Can't get up"))
        else -> Act(a.c, Pose.WAVE, if (a.x == 61) 58 else a.x, a.osd, a.osd2, listOf(if (n == 1) "Oh, hello!" to "Hello!" else "Hello again" to "Hello again"))
    }

    private fun clock(ms: Long) = "%d:%02d".format(Locale.US, ms / 3_600_000, ms / MIN % 60)
    private fun time(l: Life) = "%d:%02d %s".format(Locale.US, (l.hour + 11) % 12 + 1, l.minute, if (l.hour < 12) "AM" else "PM")
}
