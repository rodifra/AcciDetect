/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import android.telephony.SmsManager
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSmsManager
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmsSenderTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val main = shadowOf(Looper.getMainLooper())
    private val manager = app.getSystemService(SmsManager::class.java).createForSubscriptionId(1)
    private val results = mutableListOf<String?>()

    @Before fun phone() {
        ShadowSmsManager.reset()
        SmsSender.managerForTests = manager
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)
    }

    @After fun end() { SmsSender.managerForTests = null; MonitorService.running = false; MonitorService.clearDisplay() }

    private fun lastSms() = shadowOf(manager).lastSentMultipartTextMessageParams

    private fun answer(code: Int) {
        lastSms().sentIntents.forEach { it.send(code) }
        main.idle()
    }

    @Test fun reportsSentOnlyAfterThePhoneConfirms() {
        SmsSender(app).send("+41 (0)79 123 45 67", "x".repeat(400)) { results += it }
        main.idle()
        assertEquals("+41791234567", lastSms().destinationAddress)
        assertTrue(lastSms().parts.size > 1)
        assertTrue(results.isEmpty())
        answer(Activity.RESULT_OK)
        assertEquals(listOf<String?>(null), results)
    }

    @Test fun reportsErrorsOnce() {
        SmsSender(app).send("079 123 45 67", "x".repeat(400)) { results += it }
        answer(SmsManager.RESULT_ERROR_RADIO_OFF)
        main.idleFor(Duration.ofMinutes(2))
        assertEquals(1, results.size)
        assertTrue(results[0]!!.contains("flight mode"))
    }

    @Test fun missingPermissionIsReported() {
        shadowOf(app).denyPermissions(Manifest.permission.SEND_SMS)
        SmsSender(app).send("0791234567", "Test") { results += it }
        main.idle()
        assertEquals(listOf<String?>("SMS permission missing"), results)
        assertNull(lastSms())
    }

    /** The main screen says whether alarm SMS would go out, and otherwise why not. */
    @Test fun mainScreenShowsWhetherSmsIsReady() {
        assertTrue("Alarm SMS: off" in screen())
        Settings(app).apply { smsEnabled = true }
        assertTrue("Alarm SMS: no contact entered" in screen())
        Settings(app).apply { contacts = listOf("0791234567", "", "") }
        assertTrue("Alarm SMS: ready, 1 contact(s)" in screen())
        shadowOf(app).denyPermissions(Manifest.permission.SEND_SMS)
        assertTrue("Alarm SMS: SMS permission missing" in screen())
    }

    private fun screen(): String {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        fun texts(v: View): List<String> = if (v is ViewGroup) (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
            else listOfNotNull((v as? TextView)?.text?.toString())
        val all = texts(activity.get().window.decorView).joinToString("\n")
        activity.pause().stop().destroy()
        return all
    }

    @Test fun simulatedImpact_sendsAlarmSms() = simulate(MonitorService.ACTION_SIM_IMPACT)

    @Test fun libraryStage3_sendsAlarmSms() = simulate(MonitorService.ACTION_LIB_ALERT)

    private fun history() = synchronized(MonitorService.eventLog) { MonitorService.eventLog.joinToString("\n") }

    private fun simulate(mode: String) {
        Settings(app).apply {
            trackerUrl = "http://127.0.0.1:9"
            pilotName = "Kim"
            contacts = listOf("0791234567", "", "")
            smsEnabled = true
        }
        val service = Robolectric.buildService(MonitorService::class.java, Intent(mode)).create().startCommand(0, 1)
        val end = System.currentTimeMillis() + 60_000
        while (lastSms() == null && "NOT sent" !in history() && System.currentTimeMillis() < end) {
            main.idleFor(Duration.ofMillis(50))
            ShadowLooper.getAllLoopers().filter { it.thread.isAlive }.forEach { runCatching { shadowOf(it).idle() } }
        }
        assertNotNull(lastSms(), history())
        assertEquals("0791234567", lastSms().destinationAddress)
        assertTrue(lastSms().parts.joinToString("").contains("Kim"))
        assertTrue(lastSms().parts.joinToString("").contains("TEST"))
        answer(Activity.RESULT_OK)
        assertTrue("SMS to contact 1 sent" in history(), history())
        service.destroy()
    }
}
