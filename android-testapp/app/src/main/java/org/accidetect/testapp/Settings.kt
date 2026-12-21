/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.content.Context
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

    /** Language (de, fr, en) of each of the three contacts, for SMS and the map link. */
    var contactLangs: List<String>
        get() = (0 until 3).map { prefs.getString("kontaktSprache$it", null)?.takeIf { l -> l in Texts.LANGS } ?: pilotLang }
        set(v) = prefs.edit().apply { (0 until 3).forEach { putString("kontaktSprache$it", v.getOrElse(it) { pilotLang }) } }.apply()

    /** Languages in the same order as [activeContacts]. */
    val activeContactLangs: List<String> get() = contacts.indices.filter { contacts[it].isNotBlank() }.map { contactLangs[it] }

    /** The pilot's own language: prompts on the phone and the own map link. */
    var pilotLang: String
        get() = prefs.getString("sprache", null)?.takeIf { it in Texts.LANGS } ?: Texts.defaultLang()
        set(v) = prefs.edit().putString("sprache", v).apply()

    /** Off by default: position and events only leave the phone if the pilot switches this on. */
    var trackingEnabled: Boolean
        get() = prefs.getBoolean("tracking", false)
        set(v) = prefs.edit().putBoolean("tracking", v).apply()

    /** Tracker address for the uploader; empty means that nothing is sent. */
    val activeTrackerUrl: String get() = if (trackingEnabled) trackerUrl else ""

    /** The explanation of data and SMS has been read. */
    var introSeen: Boolean
        get() = prefs.getBoolean("introGelesen", false)
        set(v) = prefs.edit().putBoolean("introGelesen", v).apply()

    /** Tracker address; empty means the project's hosted test tracking. */
    var trackerUrl: String
        get() = prefs.getString("trackerUrl", "")?.takeIf { it.isNotBlank() } ?: DEFAULT_TRACKER
        set(v) = prefs.edit().putString("trackerUrl", normalizeUrl(v)).apply()

    /**
     * Random device ID, created once per installation. It identifies the phone on the tracker and
     * is at the same time the key to its data: whoever knows it can view the map of this device.
     */
    val deviceName: String
        get() = prefs.getString("geraetId", null) ?: newDeviceId().also { prefs.edit().putString("geraetId", it).apply() }

    fun mapUrl(lang: String = pilotLang): String = "$trackerUrl/?geraet=$deviceName&lang=$lang"

    var discipline: Discipline
        get() = runCatching { Discipline.valueOf(prefs.getString("disziplin", "") ?: "") }.getOrDefault(Discipline.GLEITSCHIRM)
        set(v) = prefs.edit().putString("disziplin", v.name).apply()

    var recordIgc: Boolean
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

    private fun newDeviceId(): String =
        ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    companion object {
        const val PRIVACY_URL = "https://accidetect.zagboom.ch/%s#datenschutz"
        const val DEFAULT_TRACKER = "https://accidetect.zagboom.ch/tracking"
    }
}
