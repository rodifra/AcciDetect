/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android.ask

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The buttons in the notification. */
internal class AskReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            OK -> AskController.current?.imOk()
            HELP -> AskController.current?.needHelp()
        }
    }

    companion object {
        const val OK = "org.accidetect.android.ask.OK"
        const val HELP = "org.accidetect.android.ask.HELP"
    }
}
