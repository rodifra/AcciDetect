/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android.alert

import android.content.Context
import android.os.Looper
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AcciDetectAlertTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val contacts = listOf(AlertContact("Anna", "1", "de"), AlertContact("Luc", "2", "fr"))
    private val messages = mutableListOf<AlertMessage>()
    private val sent get() = messages.map { it.kind to it.contactIndex }
    private var safety: AcciDetectAlert? = null

    private fun start() {
        safety = AcciDetectAlert.start(context, "Kim", contacts, confirmLink = { "https://example.org/$it" }, simulate = true) {
            messages += it
        }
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

    private fun pass(seconds: Int, until: () -> Boolean = { false }) {
        repeat(seconds * 20) {
            if (until()) return
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            ShadowLooper.getAllLoopers().filter { it.thread.isAlive }.forEach(::idle)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test fun contactsOneAfterAnother_andAllClearToBoth() {
        start()
        pass(200) { messages.isNotEmpty() }
        assertEquals(listOf(AlertKind.ALARM to 0), sent)
        val text = messages[0].text
        assertTrue(text.startsWith("ALARM: Kim hatte möglicherweise") && "https://example.org/0" in text, text)
        messages[0].delivered()
        pass(200) { messages.size > 1 }
        assertEquals(AlertKind.ALARM to 1, sent.last())
        assertTrue(messages[1].text.startsWith("ALERTE : Kim"), messages[1].text)
        safety!!.imOk()
        pass(1)
        assertEquals(listOf(AlertKind.ALL_CLEAR to 0, AlertKind.ALL_CLEAR to 1), sent.drop(2))
    }

    @Test fun confirmation_endsTheSequence() {
        start()
        pass(200) { messages.isNotEmpty() }
        safety!!.contactConfirmed(0)
        pass(400)
        assertEquals(1, messages.size)
    }

    @Test fun stopWithAllClear_informsTheAlertedContact() {
        start()
        pass(200) { messages.isNotEmpty() }
        safety!!.stop(allClear = true)
        assertEquals(listOf(AlertKind.ALARM to 0, AlertKind.ALL_CLEAR to 0), sent)
        pass(300)
        assertEquals(2, messages.size)
    }

    @Test fun withoutContacts_isRefused() {
        assertFailsWith<IllegalArgumentException> { AcciDetectAlert.start(context, "Kim", emptyList()) {} }
    }
}
