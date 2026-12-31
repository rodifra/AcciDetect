/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.util.Log

/**
 * Receives the events XCTrack announces to other apps ("Announce events by intents",
 * Preferences → Android integration, on by default since XCTrack 0.9.12.4).
 *
 * XCTrack sends broadcasts named `org.xcontest.XCTrack.Event.<Name>`. Observed on a phone with
 * XCTrack 1.0.10: Takeoff, Landing, StartThermaling, StopThermaling, SystemGpsOK. They carry no
 * extras: no time, no position. They arrive about half a second after XCTrack sends them. The
 * thermaling events also come on the ground, right after take-off and landing.
 * This receiver writes every event, and any extras a later version may add, to the event list,
 * the recording and Logcat (tag `AcciDetectXCT`).
 */
class XcTrackEvents(private val context: Context, private val onEvent: (name: String, extras: String) -> Unit) {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val name = intent.action?.removePrefix(PREFIX) ?: return
            val extras = intent.extras?.let { b ->
                b.keySet().sorted().joinToString(", ") { key ->
                    @Suppress("DEPRECATION") val v = b.get(key)
                    "$key=${if (v is DoubleArray) v.joinToString(";") else v}"
                }
            }.orEmpty()
            Log.i(TAG, "$name {$extras}")
            onEvent(name, extras)
        }
    }

    fun start(handler: Handler) {
        val filter = IntentFilter().apply { EVENTS.forEach { addAction(PREFIX + it) } }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, null, handler, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter, null, handler)
        }
    }

    fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
    }

    companion object {
        const val PREFIX = "org.xcontest.XCTrack.Event."
        private const val TAG = "AcciDetectXCT"

        /** Observed names first; the rest are guesses for events XCTrack may also announce. */
        val EVENTS = listOf(
            "Takeoff", "Landing", "StartThermaling", "StopThermaling", "SystemGpsOK",
            "TakeOff", "Launch", "FlightStart", "FlightEnd", "LandingConfirmed",
        )
    }
}
