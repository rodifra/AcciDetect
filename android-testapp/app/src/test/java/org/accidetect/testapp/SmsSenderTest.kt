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
import org.accidetect.core.model.GnssSample
import org.accidetect.core.model.ImuSample
import org.accidetect.core.report.Igc
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSmsManager
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [SmsSenderTest.NoDivide::class])
class SmsSenderTest {
    /** Like the phone on which no alarm SMS went out. */
    @Implements(SmsManager::class)
    class NoDivide : ShadowSmsManager() {
        @Implementation fun divideMessage(text: String): ArrayList<String> = throw SecurityException("getGroupIdLevel1")
    }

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

    @Test fun longTextsAreDividedWithoutAndroid() {
        val alarm = "Möglicher Unfall – Position (±5 m). ".repeat(12)
        val parts = SmsSender.split(alarm)
        assertEquals(alarm.replace("–", "-").replace("±", "+/-"), parts.joinToString(""))
        assertEquals(listOf(153, 153, 150), parts.map { it.length })
        assertEquals(1, SmsSender.split("x".repeat(160)).size)
        assertEquals(listOf(76, 5), SmsSender.split("€".repeat(81)).map { it.length })
        val emoji = SmsSender.split("ł" + "🪂".repeat(40))
        assertTrue(emoji.size == 2 && emoji.all { it.length <= 67 && !it.last().isHighSurrogate() }, emoji.map { it.length }.toString())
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
        assertTrue("Alarm SMS: NOT possible, no contact entered" in screen())
        Settings(app).apply { contacts = listOf("0791234567", "", "") }
        assertTrue("Alarm SMS: ready, 1 contact(s)" in screen())
        shadowOf(app).denyPermissions(Manifest.permission.SEND_SMS)
        assertTrue("Alarm SMS: NOT possible, SMS permission missing" in screen())
    }

    private fun screen(): String {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        fun texts(v: View): List<String> = if (v is ViewGroup) (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
            else listOfNotNull((v as? TextView)?.text?.toString())
        val all = texts(activity.get().window.decorView).joinToString("\n")
        activity.pause().stop().destroy()
        return all
    }

    @Test fun simulatedLaunchAccident_sendsAlarmSms() = simulate(MonitorService.ACTION_SIM_LAUNCH)

    @Test fun simulatedImpact_sendsAlarmSms() = simulate(MonitorService.ACTION_SIM_IMPACT)

    /** Without tracking no data is prepared for sending, and the SMS contains no dead map link. */
    @Test fun trackingOff_smsWithoutMapLink() {
        assertFalse(Settings(app).trackingEnabled, "off after installation")
        assertEquals("", Settings(app).activeTrackerUrl)
        simulate(MonitorService.ACTION_SIM_LAUNCH, tracking = false)
        val sms = lastSms().parts.joinToString("")
        assertFalse("geraet=" in sms || "accidetect.zagboom" in sms || "127.0.0.1" in sms, sms)
        assertTrue("112" in sms, sms)
        val written = listOf(app.filesDir, app.getExternalFilesDir("logs")!!).flatMap { it.walkTopDown().toList() }.map { it.name }
        assertTrue(written.any { it.endsWith(".igc") } && written.none { it.endsWith(".ndjson") }, written.toString())
    }

    /** The first start explains data and SMS before Android asks for permissions. */
    @Test fun firstStartExplainsBeforeAskingForPermissions() {
        val first = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        val dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
        assertTrue("30" in shadowOf(dialog).message.toString())
        assertNull(shadowOf(first.get()).lastRequestedPermission)
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        main.idle()
        assertTrue(Settings(app).introSeen)
        assertNotNull(shadowOf(first.get()).lastRequestedPermission)
        first.pause().stop().destroy()
    }

    @Test fun libraryStage3_sendsAlarmSms() = simulate(MonitorService.ACTION_LIB_ALERT)

    private fun idleAll() = ShadowLooper.getAllLoopers().filter { it.thread.isAlive }.forEach { runCatching { shadowOf(it).idle() } }

    private fun history() = synchronized(MonitorService.eventLog) { MonitorService.eventLog.joinToString("\n") }

    private fun simulate(mode: String, tracking: Boolean = true) {
        Settings(app).apply {
            trackerUrl = "http://127.0.0.1:9"
            trackingEnabled = tracking
            pilotName = "Kim"
            contacts = listOf("0791234567", "", "")
        }
        val service = Robolectric.buildService(MonitorService::class.java, Intent(mode)).create().startCommand(0, 1)
        val end = System.currentTimeMillis() + 60_000
        while (lastSms() == null && "NOT sent" !in history() && System.currentTimeMillis() < end) {
            main.idleFor(Duration.ofMillis(50))
            idleAll()
        }
        assertNotNull(lastSms(), history())
        assertEquals("0791234567", lastSms().destinationAddress)
        assertTrue(lastSms().parts.joinToString("").contains("Kim"))
        assertTrue(lastSms().parts.joinToString("").contains("TEST"))
        answer(Activity.RESULT_OK)
        idleAll()
        assertTrue("SMS to contact 1 sent" in history(), history())
        val igc = java.io.File(MonitorService.logFile)
        service.destroy()
        if (mode == MonitorService.ACTION_LIB_ALERT) return
        idleAll()
        val text = igc.readText()
        assertTrue(text.startsWith("AXYY") && text.endsWith("\r\n"))
        val flight = Igc.read(text.lines())
        assertTrue(flight.samples.any { it is ImuSample } && flight.samples.any { it is GnssSample })
        assertTrue(flight.notes.any { "Alarm to contact 1" in it.text }, flight.notes.toString())
        assertTrue(flight.notes.any { it.text == "RESULT,ALARM_DELIVERED,0" }, flight.notes.toString())
    }
}
