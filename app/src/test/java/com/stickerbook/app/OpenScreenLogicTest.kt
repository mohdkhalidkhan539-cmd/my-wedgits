package com.stickerbook.app

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.stickerbook.app.film.FilmActivity
import com.stickerbook.app.gallery.GalleryActivity
import com.stickerbook.app.spend.SpendActivity
import com.stickerbook.app.spend.SpendWidget
import com.stickerbook.app.steps.StepsActivity
import com.stickerbook.app.tickets.TicketsActivity
import com.stickerbook.app.todo.TodoActivity
import com.stickerbook.app.voice.PagesActivity
import com.stickerbook.app.work.WorkActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Everything opens in the one Stickerbook task. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenScreenLogicTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun opened(i: Intent): Intent {
        val a = Robolectric.buildActivity(OpenScreen::class.java, i).create().get()
        assertTrue(a.isFinishing)
        return shadowOf(a).nextStartedActivity ?: shadowOf(app).nextStartedActivity
    }

    @Test
    fun eachWidgetOpensItsScreen() {
        val want = mapOf(OpenScreen.BOARD to MainActivity::class.java, OpenScreen.TASKS to TodoActivity::class.java, OpenScreen.STEPS to StepsActivity::class.java, OpenScreen.SPEND to SpendActivity::class.java, OpenScreen.WORK to WorkActivity::class.java, OpenScreen.PAGES to PagesActivity::class.java, OpenScreen.TICKETS to TicketsActivity::class.java, OpenScreen.ROLL to FilmActivity::class.java, "" to GalleryActivity::class.java)
        for ((name, screen) in want) {
            val i = opened(OpenScreen.intent(app, name).putExtra("list", "upcoming"))
            assertEquals(screen.name, i.component?.className)
            assertEquals("upcoming", i.getStringExtra("list"))
            assertTrue("an open screen is moved up, not made again", i.flags and Intent.FLAG_ACTIVITY_REORDER_TO_FRONT != 0)
            assertEquals("never a task of its own, never closing others", 0, i.flags and (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
        assertEquals(GalleryActivity::class.java.name, opened(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)).component?.className)
    }

    @Test
    fun sharesReachTheMoodboardOnce() {
        val photo = Uri.parse("content://photos/1")
        val share = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, photo).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val i = opened(share)
        assertEquals(MainActivity::class.java.name, i.component?.className)
        assertEquals(Intent.ACTION_SEND, i.action); assertEquals("image/jpeg", i.type)
        @Suppress("DEPRECATION") assertEquals(photo, i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertTrue(i.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val again = opened(Intent(share).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertEquals(MainActivity::class.java.name, again.component?.className)
        assertEquals(null, again.action); assertFalse(again.hasExtra(Intent.EXTRA_STREAM))
    }

    @Test
    fun recentAppsNeverOpenTheTypingScreenAgain() {
        val other = OpenScreen.intent(app, OpenScreen.SPEND).putExtra(SpendWidget.PAD.name, true)
        assertTrue("from the widget", opened(other).getBooleanExtra(SpendWidget.PAD.name, false))
        val again = opened(Intent(other).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertEquals(SpendActivity::class.java.name, again.component?.className)
        assertFalse(again.hasExtra(SpendWidget.PAD.name))
    }

    @Test
    fun norAskForAPhotoAgain() {
        val plus = OpenScreen.intent(app, OpenScreen.ROLL).putExtra(OpenScreen.SHOOT, true)
        assertTrue("from the widget", opened(plus).getBooleanExtra(OpenScreen.SHOOT, false))
        val again = opened(Intent(plus).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertEquals(FilmActivity::class.java.name, again.component?.className); assertFalse(again.hasExtra(OpenScreen.SHOOT))
    }

    @Test
    fun norListenAgain() {
        val tap = OpenScreen.intent(app, OpenScreen.PAGES).putExtra(OpenScreen.SPEAK, true)
        assertTrue(opened(tap).getBooleanExtra(OpenScreen.SPEAK, false)); assertFalse(opened(Intent(tap).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)).hasExtra(OpenScreen.SPEAK))
    }

    @Test
    fun oneTask() {
        val all = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES).activities!!
        for (c in listOf(OpenScreen::class.java, MainActivity::class.java, GalleryActivity::class.java, TodoActivity::class.java, StepsActivity::class.java, SpendActivity::class.java, WorkActivity::class.java, TicketsActivity::class.java, FilmActivity::class.java, PagesActivity::class.java)) {
            assertEquals(c.name, app.packageName, all.first { it.name == c.name }.taskAffinity)
        }
    }

    @Test
    fun backGoesHomeAndKeepsTheScreen() {
        val ctrl = Robolectric.buildActivity(GalleryActivity::class.java).setup()
        ctrl.get().onBackPressedDispatcher.onBackPressed()
        assertFalse("still there for next time", ctrl.get().isFinishing)
        ctrl.closeScreen()
    }
}
