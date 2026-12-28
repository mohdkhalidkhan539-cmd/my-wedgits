package com.stickerbook.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.stickerbook.app.film.Album
import com.stickerbook.app.film.FilmArt
import com.stickerbook.app.film.FilmRules
import com.stickerbook.app.music.MusicArt
import com.stickerbook.app.music.MusicView
import com.stickerbook.app.music.VinylArt
import com.stickerbook.app.spend.SpendArt
import com.stickerbook.app.spend.SpendView
import com.stickerbook.app.spend.Tap
import com.stickerbook.app.steps.StepStatus
import com.stickerbook.app.steps.StepStore
import com.stickerbook.app.steps.StepsArt
import com.stickerbook.app.tickets.MadeUp
import com.stickerbook.app.tickets.TicketArt
import com.stickerbook.app.todo.Lists
import com.stickerbook.app.todo.Task
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.tv.Channel
import com.stickerbook.app.tv.Pose
import com.stickerbook.app.tv.Show
import com.stickerbook.app.tv.TvArt
import com.stickerbook.app.voice.TypeArt
import com.stickerbook.app.work.WorkArt
import com.stickerbook.app.work.WorkView
import com.stickerbook.app.widget.onDial
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws the pictures the phone's widget panel shows, with the widgets' own drawing code and made-up content.
 * They are kept in res/drawable-nodpi/picker_*.webp: after a design change, run the preview build and replace them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxxhdpi")
class PickerPreviewTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun pic(name: String): Bitmap = javaClass.getResourceAsStream("/picker/$name.webp")!!.use { BitmapFactory.decodeStream(it) }

    @Test
    fun pictures() {
        val hour = 9f
        val tasks = listOf(
            Task("1", "Call the plumber about the kitchen tap before noon", priority = true), Task("2", "Buy oranges and bread"),
            Task("3", "Water the plants", routine = true), Task("4", "Morning walk", done = true, routine = true), Task("5", "Reply to Maya", done = true),
        )
        val week = listOf(6200, 9100, 4300, 11800, 8050, 7400, 5321).mapIndexed { i, v -> StepStore.keyDaysAgo(6 - i) to v }
        val song = MusicView(MusicView.Kind.SONG, "Copper Moon", "The Low Tides", true, .42f, pic("cover"), null)
        val dir = File("build/previews").apply { mkdirs() }
        for (dark in listOf(false, true)) {
            // the sticker card reads the light / dark setting by itself
            ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", if (dark) "dark" else "light").commit()
            mapOf(
            "sticker" to onDial(ctx, pic("sticker"), 170f, 178f),
            "tasks" to TodoArt.render(ctx, 264f, 178f, Lists.TODAY, tasks, dark, hour),
            "steps" to StepsArt.render(ctx, 170f, 84f, 5321, 8000, week, StepStatus.OK, dark, hour),
            "spend" to SpendArt.render(ctx, 264f, 178f, SpendView(340, 6420, Tap("t", "s", 50, 0, true)), dark, hour),
            "work" to WorkArt.whole(ctx, 356f, 178f, WorkView(true, 80 * 60_000L + 45_000, 280 * 60_000L, listOf(410, 415, 280, 0, 0, 0, 0).map { it * 60_000L }, 2, 420, "4:10"), dark, hour),
            "tickets" to TicketArt.widget(ctx, 356f, 178f, MadeUp.tickets.take(3), dark, hour) { t, _ -> MadeUp.poster(t.no) },
            "film" to FilmArt.widget(ctx, 356f, 178f, FilmRules(Album.reel(false), Album.today), dark, hour) { s, _ -> Album.of(s) },
            "type" to TypeArt.whole(ctx, 356f, 178f, TypeArt.Look(false, false, "TODAY 9:14", "Getting ready for the wedding"), "TAP AND TALK", dark, hour),
            "tv" to TvArt.whole(ctx, 356f, 178f, Show(Channel.MUSIC, Pose.DANCE, 38, "I love this song", "I love this", "MUSIC", music = true, ticks = 2, films = 3), dark, hour),
            "music" to MusicArt.render(ctx, 170f, 178f, song, dark, hour),
            "vinyl" to VinylArt.whole(ctx, 170f, 178f, if (dark) VinylArt.Style.DARK else VinylArt.Style.LIGHT, hour, .42f, pic("cover"), VinylArt.Blank.NOTE, true),
        ).forEach { (n, b) -> File(dir, "picker-$n${if (dark) "-dark" else ""}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
    }
}
