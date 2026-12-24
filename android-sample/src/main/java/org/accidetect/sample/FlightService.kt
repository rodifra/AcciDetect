/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.sample

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import org.accidetect.android.alert.AcciDetectAlert
import org.accidetect.android.alert.AlertContact
import org.accidetect.android.alert.AlertKind
import org.accidetect.android.alert.AlertMessage

/**
 * Runs while the pilot flies: a foreground service of type "location" keeps the detection going with
 * the screen off. It starts stage 3 and sends the messages the library hands over.
 */
class FlightService : Service() {

    private var safety: AcciDetectAlert? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (safety == null) {
            safety = AcciDetectAlert.start(
                this,
                pilotName = "Kim",
                contacts = listOf(AlertContact("Anna", "+41790000000", "de"), AlertContact("Luc", "+33600000000", "fr")),
                simulate = intent?.getBooleanExtra(EXTRA_SIMULATE, false) == true,
                onStatus = { status -> Log.i(TAG, "Status: ${status.level} ${status.reasons}") },
            ) { message -> send(message) }
        }
        return START_NOT_STICKY
    }

    /** Replace this with your own way of sending: your server, SMS, a messenger … */
    private fun send(message: AlertMessage) {
        Log.w(TAG, "${message.kind} to ${message.contact.name} (${message.contact.address}): ${message.text}")
        val sent = true // e.g. the answer of your server
        // Only confirm what has really gone out: otherwise the siren goes on and the next contact follows.
        if (sent && message.kind == AlertKind.ALARM) message.delivered()
    }

    override fun onDestroy() {
        safety?.stop() // ending by hand means "I'm OK": alerted contacts receive the all-clear
        safety = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Flight", NotificationManager.IMPORTANCE_LOW))
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Flight monitoring is running")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION, notification)
        }
    }

    companion object {
        private const val TAG = "AcciDetectSample"
        private const val CHANNEL = "flight"
        private const val NOTIFICATION = 1
        private const val ACTION_STOP = "stop"
        private const val EXTRA_SIMULATE = "simulate"

        fun start(context: Context, simulate: Boolean) {
            context.startForegroundService(Intent(context, FlightService::class.java).putExtra(EXTRA_SIMULATE, simulate))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, FlightService::class.java).setAction(ACTION_STOP))
        }
    }
}
