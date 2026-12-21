/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import java.util.concurrent.atomic.AtomicInteger

/** Sends SMS and reports whether the phone has really sent them. Can be used from any thread. */
class SmsSender(context: Context) {
    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    /** Why this phone cannot send SMS at the moment, or null if nothing is in the way. */
    fun obstacle(): String? = when {
        !context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) -> "this device cannot send SMS"
        context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED -> "SMS permission missing"
        else -> null
    }

    /**
     * [onResult] is called exactly once on the main thread: null = all parts have been sent,
     * otherwise what went wrong.
     */
    fun send(number: String, text: String, onResult: (String?) -> Unit) {
        val to = cleanNumber(number)
        val problem = obstacle() ?: if (to.length < 3) "\"$number\" is not a phone number" else null
        if (problem != null) { main.post { onResult(problem) }; return }

        val action = "${context.packageName}.SMS_SENT.${counter.incrementAndGet()}"
        var receiver: BroadcastReceiver? = null
        // Only touched on the main thread.
        var open = true
        fun finish(result: String?) {
            if (!open) return
            open = false
            receiver?.let { context.unregisterReceiver(it) }
            onResult(result)
        }
        try {
            val sms = managerForTests ?: manager()
            val parts = sms.divideMessage(text)
            var missing = parts.size
            receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    if (resultCode != Activity.RESULT_OK) finish(errorText(resultCode))
                    else if (--missing == 0) finish(null)
                }
            }
            val filter = IntentFilter(action)
            if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else @Suppress("UnspecifiedRegisterReceiverFlag") context.registerReceiver(receiver, filter)
            val sent = ArrayList(parts.indices.map {
                PendingIntent.getBroadcast(context, it, Intent(action).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
            })
            sms.sendMultipartTextMessage(to, null, parts, sent, null)
            main.postDelayed({ finish("no answer from the phone after ${TIMEOUT_MS / 1000} s") }, TIMEOUT_MS)
        } catch (e: Exception) {
            Log.w("AcciDetect", "SMS", e)
            main.post { finish(e.message ?: e.javaClass.simpleName) }
        }
    }

    /**
     * With two SIM cards and "ask every time" there is no default SIM for SMS, and Android would not
     * send anything from the background. Then the SIM for calls, otherwise the general default SIM, is used.
     */
    private fun manager(): SmsManager {
        val none = SubscriptionManager.INVALID_SUBSCRIPTION_ID
        val sim = if (SubscriptionManager.getDefaultSmsSubscriptionId() != none) null
        else listOf(SubscriptionManager.getDefaultVoiceSubscriptionId(), SubscriptionManager.getDefaultSubscriptionId()).firstOrNull { it != none }
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= 31) {
            val m = context.getSystemService(SmsManager::class.java)
            if (sim == null) m else m.createForSubscriptionId(sim)
        } else if (sim == null) SmsManager.getDefault() else SmsManager.getSmsManagerForSubscriptionId(sim)
    }

    companion object {
        private const val TIMEOUT_MS = 60_000L
        internal var managerForTests: SmsManager? = null
        private val counter = AtomicInteger()

        /** "+41 (0)79 123 45 67" → "+41791234567" */
        fun cleanNumber(number: String): String {
            val n = number.trim()
            val international = n.startsWith("+") || n.startsWith("00")
            return (if (international) n.replace("(0)", "") else n).filterIndexed { i, c -> c in '0'..'9' || (c == '+' && i == 0) }
        }

        private fun errorText(code: Int) = when (code) {
            SmsManager.RESULT_ERROR_RADIO_OFF -> "flight mode is on or the mobile radio is off"
            SmsManager.RESULT_ERROR_NO_SERVICE -> "no mobile network"
            SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "Android's limit for SMS per app is reached, try again later"
            else -> "rejected by the phone or the network (code $code)"
        }
    }
}
