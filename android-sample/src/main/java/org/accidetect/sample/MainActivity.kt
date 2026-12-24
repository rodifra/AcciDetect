/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.sample

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.accidetect.android.alert.AcciDetectAlert

/** Asks for the permissions, then starts and stops the flight service. */
class MainActivity : Activity() {

    private lateinit var info: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        info = TextView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
            addView(info)
            addView(button("Start flight") { start(simulate = false) })
            addView(button("Simulation: impact") { start(simulate = true) })
            addView(button("Stop") { FlightService.stop(this@MainActivity) })
        }
        setContentView(layout)
    }

    override fun onResume() {
        super.onResume()
        val missing = AcciDetectAlert.missingPermissions(this)
        info.text = if (missing.isEmpty()) "Ready." else "Missing: ${missing.joinToString { it.substringAfterLast('.') }}"
    }

    private fun start(simulate: Boolean) {
        // Location and notifications can be requested as usual. USE_FULL_SCREEN_INTENT (Android 14+)
        // is granted in the system settings; without it a banner appears instead of the full screen.
        val missing = AcciDetectAlert.missingPermissions(this)
        val askable = missing.filter { it != "android.permission.USE_FULL_SCREEN_INTENT" }
        when {
            askable.isNotEmpty() -> requestPermissions(askable.toTypedArray(), 1)
            missing.isNotEmpty() && android.os.Build.VERSION.SDK_INT >= 34 ->
                startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, android.net.Uri.parse("package:$packageName")))
            else -> FlightService.start(this, simulate)
        }
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }
}
