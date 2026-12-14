/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.content.Context
import android.os.Build
import org.accidetect.core.model.Discipline
import org.accidetect.core.params.ParameterSet

/** Settings of the test app (SharedPreferences; the keys are German and stay for compatibility). */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("accidetect", Context.MODE_PRIVATE)

    var pilotName: String
        get() = prefs.getString("pilot", "") ?: ""
        set(v) = prefs.edit().putString("pilot", v).apply()

    /** Up to three phone numbers; empty ones are ignored. */
    var contacts: List<String>
        get() = (0 until 3).map { prefs.getString("kontakt$it", "") ?: "" }
        set(v) = prefs.edit().apply { (0 until 3).forEach { putString("kontakt$it", v.getOrElse(it) { "" }.trim()) } }.apply()

    val activeContacts: List<String> get() = contacts.filter { it.isNotBlank() }

    var smsEnabled: Boolean
        get() = prefs.getBoolean("sms", false)
        set(v) = prefs.edit().putBoolean("sms", v).apply()

    var trackerUrl: String
        get() = prefs.getString("trackerUrl", "") ?: ""
        set(v) = prefs.edit().putString("trackerUrl", normalizeUrl(v)).apply()

    var trackerToken: String
        get() = prefs.getString("trackerToken", "") ?: ""
        set(v) = prefs.edit().putString("trackerToken", v.trim()).apply()

    var deviceName: String
        get() = prefs.getString("geraet", null) ?: defaultDeviceName()
        set(v) = prefs.edit().putString("geraet", v.trim().replace(Regex("[^A-Za-z0-9._-]"), "-").take(64)).apply()

    var discipline: Discipline
        get() = runCatching { Discipline.valueOf(prefs.getString("disziplin", "") ?: "") }.getOrDefault(Discipline.GLEITSCHIRM)
        set(v) = prefs.edit().putString("disziplin", v.name).apply()

    var recordRaw: Boolean
        get() = prefs.getBoolean("rohdaten", true)
        set(v) = prefs.edit().putBoolean("rohdaten", v).apply()

    /** Changed parameters in the file format "key = value". */
    var paramsText: String
        get() = prefs.getString("parameter", "") ?: ""
        set(v) = prefs.edit().putString("parameter", v).apply()

    fun parameterSet(): ParameterSet = runCatching { ParameterSet.parse(paramsText) }.getOrElse { ParameterSet() }

    /** Adds https:// if the scheme is missing and drops a pasted index.html or trailing slash. */
    private fun normalizeUrl(v: String): String {
        var u = v.trim().removeSuffix("/index.html").trimEnd('/')
        if (u.isNotEmpty() && !u.contains("://")) u = "https://$u"
        return u
    }

    private fun defaultDeviceName(): String =
        ("test-" + Build.MODEL).replace(Regex("[^A-Za-z0-9._-]"), "-").take(64)
}
