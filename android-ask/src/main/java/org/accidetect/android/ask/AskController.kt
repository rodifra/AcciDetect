/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android.ask

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.SystemClock
import org.accidetect.android.DetectionRunner
import org.accidetect.core.model.ActionResult
import org.accidetect.core.model.ClearReason
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Discipline
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.simple.SafetyResult

/** What is currently shown. [deadlineElapsedMs] is on the clock of SystemClock.elapsedRealtime(). */
internal data class AskScreen(val title: String, val text: String, val deadlineElapsedMs: Long?, val alarm: Boolean)

/**
 * Common basis of stages 2 and 3: shows the check-back, sounds the siren and passes on the events of
 * the core on the main thread. Apps normally use [AcciDetectAsk] or stage 3, not this class.
 *
 * Call all methods on the main thread. Only one controller is active at a time; [start] ends an
 * earlier one.
 */
class AskController(
    context: Context,
    internal val style: AskStyle,
    discipline: Discipline,
    params: ParameterSet,
    contactCount: Int,
    simulate: Boolean,
    private val onEvent: (DetectionEvent) -> Unit,
    onResult: (SafetyResult) -> Unit,
    gpsOnly: Boolean = false,
) {
    private val app = context.applicationContext
    private val notifications = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val siren = Siren(app)
    private val runner = DetectionRunner(app, discipline, params, contactCount, simulate, ::handle, onResult, gpsOnly)

    val result: SafetyResult? get() = runner.result
    val sirenActive: Boolean get() = siren.active

    internal var screen: AskScreen? = null
        private set
    internal var onScreenChange: (() -> Unit)? = null

    /** An alarm has gone out and has not been revoked yet. */
    private var alarmRaised = false

    fun start() {
        current?.stop()
        current = this
        createChannel()
        runner.start()
    }

    /**
     * Ends monitoring. Ending it by hand always means "I'm OK": if a check-back or an alarm is
     * running, an all-clear is passed on first, with revokeAlarm when contacts have been alerted.
     */
    fun stop() {
        if (screen != null || alarmRaised) {
            onEvent(DetectionEvent.AllClear(System.currentTimeMillis(), ClearReason.PILOT_OK,
                "Monitoring ended by the pilot", revokeAlarm = alarmRaised))
            alarmRaised = false
        }
        runner.stop()
        siren.stop()
        show(null)
        if (current === this) current = null
    }

    fun imOk() {
        siren.stop()
        runner.imOk()
    }

    fun needHelp() {
        siren.stop()
        runner.needHelp()
    }

    fun endFlight() = runner.endFlight()

    fun addLocation(location: Location) = runner.addLocation(location)

    /** The message has been passed on; [contact] is null at stage 2. */
    fun delivered(contact: Int?) = runner.report(ActionResult.AlarmDelivered(contact))

    /** Contact [contact] (0 = first) looks after it. No further contacts are alerted. */
    fun confirmed(contact: Int) = runner.report(ActionResult.ContactAcknowledged(contact))

    private fun handle(e: DetectionEvent) {
        val t = style.texts
        if (e is DetectionEvent.Alarm) alarmRaised = true
        if (e is DetectionEvent.AllClear) alarmRaised = false
        when (e) {
            is DetectionEvent.AskPilot -> show(AskScreen(t.question, t.explanation,
                SystemClock.elapsedRealtime() + (e.deadlineMs - e.tMs), alarm = false), sound = true)
            is DetectionEvent.Siren -> siren.start()
            is DetectionEvent.Alarm -> show(AskScreen(t.alarmTitle,
                e.contactIndex?.let { t.contactAlarmText.number(it) } ?: t.alarmText, null, alarm = true))
            is DetectionEvent.AlarmDelivered -> {
                siren.stop()
                show(AskScreen(t.deliveredTitle, t.deliveredText, null, alarm = false))
            }
            is DetectionEvent.ContactAcknowledged -> {
                siren.stop()
                show(AskScreen(t.confirmedTitle.number(e.contactIndex), t.confirmedText.number(e.contactIndex), null, alarm = false))
            }
            is DetectionEvent.AllClear -> {
                siren.stop()
                show(null)
            }
            else -> Unit
        }
        onEvent(e)
    }

    private fun String.number(index: Int) = replace("{n}", (index + 1).toString())

    // --- Display -------------------------------------------------------------------------------

    private fun show(s: AskScreen?, sound: Boolean = false) {
        val before = screen
        screen = s
        onScreenChange?.invoke()
        if (s == null) {
            notifications.cancel(NOTIFICATION)
            return
        }
        // The full-screen intent turns the screen on; without that right Android shows a banner.
        notifications.notify(NOTIFICATION, notification(s, sound))
        // Additionally, for the case that the app is visible right now. Otherwise Android ignores it.
        if (before == null) runCatching { app.startActivity(activityIntent()) }
    }

    private fun activityIntent() = Intent(app, AskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun notification(s: AskScreen, sound: Boolean): Notification {
        val open = PendingIntent.getActivity(app, 0, activityIntent(),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(app, CHANNEL)
            .setSmallIcon(style.notificationIcon)
            .setContentTitle(s.title)
            .setContentText(s.text)
            .setStyle(Notification.BigTextStyle().bigText(s.text))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .setOngoing(true)
            .setOnlyAlertOnce(!sound)
            .addAction(Notification.Action.Builder(null, style.texts.ok, button(AskReceiver.OK, 1)).build())
            .addAction(Notification.Action.Builder(null, style.texts.help, button(AskReceiver.HELP, 2)).build())
            .build()
    }

    private fun button(action: String, code: Int) = PendingIntent.getBroadcast(app, code,
        Intent(app, AskReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)

    private fun createChannel() {
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, style.texts.channelName, NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            })
    }

    companion object {
        private const val CHANNEL = "accidetect_ask"
        private const val NOTIFICATION = 0xACC1

        /** The active controller; the activity and the notification buttons use it. */
        internal var current: AskController? = null
            private set

        /**
         * What is missing for the check-back to work reliably, as names from `Manifest.permission`.
         * Location and notifications can be requested as usual. `USE_FULL_SCREEN_INTENT` (Android 14
         * and newer) is granted by the user in the system settings:
         * `Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`.
         */
        fun missingPermissions(context: Context): List<String> = buildList {
            fun check(p: String) {
                if (context.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) add(p)
            }
            check(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) check(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= 34) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (!nm.canUseFullScreenIntent()) add(Manifest.permission.USE_FULL_SCREEN_INTENT)
            }
        }
    }
}
