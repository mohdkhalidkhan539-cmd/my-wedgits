package com.stickerbook.app

import android.os.Looper
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController

/**
 * Lets the main thread finish what it still has to do. Work left waiting there is lost when a test ends, and every later Compose
 * test in the same process then waits for it until it gives up, a minute each.
 */
private fun settle() = shadowOf(Looper.getMainLooper()).idle()

/** Closes a screen a test has opened by hand. */
fun ActivityController<*>.closeScreen() { pause().stop().destroy(); settle() }

/** Goes around [screenRule] (order = 0), so that nothing is left waiting after its own clean-up. */
class Settled : ExternalResource() { override fun after() = settle() }

/** For using a screen like a finger would. It is only written to on the main thread, as on a phone: the plain rule now and then loses a found sticker. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
fun screenRule(): ComposeTestRule = createEmptyComposeRule(StandardTestDispatcher())
