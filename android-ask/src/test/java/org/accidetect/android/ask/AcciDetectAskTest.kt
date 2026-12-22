/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android.ask

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34])
class AcciDetectAskTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val results = mutableListOf<AskResult>()
    private val outcomes get() = results.map { it.outcome }
    private val notifications get() =
        shadowOf(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)

    private var safety: AcciDetectAsk? = null

    private fun start() {
        safety = AcciDetectAsk.start(context, AskStyle(AskTexts.forLanguage("de")), simulate = true) { results += it }
    }

    @After fun end() { safety?.stop() }

    /** After stop() the detection thread may end at any moment; an ending thread has nothing left to do. */
    private fun idle(looper: Looper) {
        try {
            shadowOf(looper).idle()
        } catch (e: IllegalStateException) {
            looper.thread.join(5000)
            if (looper.thread.isAlive) throw e
        }
    }

    /** Lets time pass on all threads, 50 ms at a time. */
    private fun pass(seconds: Int, until: () -> Boolean = { false }) {
        repeat(seconds * 20) {
            if (until()) return
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            ShadowLooper.getAllLoopers().filter { it.thread.isAlive }.forEach(::idle)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun texts(a: Activity): List<String> {
        val out = mutableListOf<String>()
        fun walk(v: View) {
            if (v is TextView && v.visibility == View.VISIBLE) out += v.text.toString()
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(a.window.decorView)
        return out
    }

    private fun press(a: Activity, label: String) {
        fun walk(v: View): Boolean {
            if (v is Button && v.text == label) return v.performClick()
            return v is ViewGroup && (0 until v.childCount).any { walk(v.getChildAt(it)) }
        }
        assertTrue(walk(a.window.decorView), "Button $label")
    }

    @Test fun noAnswer_sirenThenHelpNeeded_untilInformed() {
        start()
        pass(120) { results.isNotEmpty() }
        assertEquals(listOf(AskOutcome.ASKING), outcomes)
        val controller = assertNotNull(AskController.current)
        assertFalse(controller.sirenActive)
        assertEquals(1, notifications.size())

        val activity = Robolectric.buildActivity(AskActivity::class.java).setup().get()
        assertTrue("Alles OK?" in texts(activity), texts(activity).toString())
        assertTrue(texts(activity).any { it.startsWith("Alarm in 5") || it.startsWith("Alarm in 6") }, texts(activity).toString())

        pass(45)
        assertTrue(controller.sirenActive)
        pass(30) { results.size > 1 }
        assertEquals(listOf(AskOutcome.ASKING, AskOutcome.HELP_NEEDED), outcomes)
        assertFalse(results.last().pilotAsked)
        assertNotNull(results.last().position)
        assertTrue(controller.sirenActive, "Siren until the message has gone out")
        assertTrue("ALARM wird ausgelöst" in texts(activity))

        results.last().helpInformed()
        pass(1)
        assertFalse(controller.sirenActive)
        assertTrue("Alarm ist ausgelöst" in texts(activity))

        press(activity, "Alles OK")
        pass(1)
        assertEquals(AskOutcome.ALL_CLEAR, outcomes.last())
        assertTrue(results.last().revoke)
        assertTrue(activity.isFinishing)
        assertEquals(0, notifications.size())
    }

    @Test fun okInTheNotification_endsEverythingWithoutAlarm() {
        start()
        pass(120) { results.isNotEmpty() }
        notifications.allNotifications.single().actions.first { it.title == "Alles OK" }.actionIntent.send()
        pass(200)
        assertEquals(listOf(AskOutcome.ASKING, AskOutcome.ALL_CLEAR), outcomes)
        assertFalse(results.last().revoke)
        assertEquals(0, notifications.size())
    }

    @Test fun helpButton_raisesTheAlarmAtOnce() {
        start()
        pass(120) { results.isNotEmpty() }
        val activity = Robolectric.buildActivity(AskActivity::class.java).setup().get()
        press(activity, "Hilfe!")
        pass(1)
        assertEquals(AskOutcome.HELP_NEEDED, outcomes.last())
        assertTrue(results.last().pilotAsked)
    }

    @Test fun stop_duringTheCheckBack_leavesNothingBehind() {
        start()
        pass(120) { results.isNotEmpty() }
        pass(45)
        val controller = assertNotNull(AskController.current)
        safety!!.stop()
        assertFalse(controller.sirenActive)
        assertNull(AskController.current)
        assertEquals(0, notifications.size())
        // Ending by hand means "I'm OK": one last all-clear, then nothing.
        assertEquals(listOf(AskOutcome.ASKING, AskOutcome.ALL_CLEAR), outcomes)
        assertFalse(results.last().revoke)
        pass(60)
        assertEquals(2, results.size)
    }
}
