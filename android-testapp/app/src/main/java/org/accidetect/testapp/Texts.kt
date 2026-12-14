/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import java.util.Locale

/**
 * Texts in the languages of the pilot and of each contact (German, French, English for now).
 * Covers what matters in an emergency: the pilot's prompts and buttons, and the SMS to the
 * contacts. The settings screens of the test app stay in English.
 */
object Texts {
    val LANGS = listOf("de", "fr", "en")
    val LANG_NAMES = listOf("Deutsch", "Français", "English")

    fun defaultLang(): String = Locale.getDefault().language.takeIf { it in LANGS } ?: "en"

    /** Text [key] in [lang]; {name}-style placeholders are filled from [args]. */
    fun get(lang: String, key: String, vararg args: Pair<String, Any>): String {
        var s = TEXTS[key]?.let { it[lang] ?: it["en"] } ?: key
        for ((k, v) in args) s = s.replace("{$k}", v.toString())
        return s
    }

    private val TEXTS: Map<String, Map<String, String>> = mapOf(
        // --- Pilot -------------------------------------------------------------------------------
        "btn_ok" to mapOf("de" to "Alles OK", "fr" to "Tout va bien", "en" to "I'm OK"),
        "btn_help" to mapOf("de" to "Hilfe!", "fr" to "À l'aide !", "en" to "Help!"),
        "ask_title" to mapOf("de" to "Alles OK?", "fr" to "Tout va bien ?", "en" to "Are you OK?"),
        "ask_text" to mapOf(
            "de" to "Bitte bestätigen, sonst wird Alarm ausgelöst.",
            "fr" to "Veuillez confirmer, sinon l'alerte sera donnée.",
            "en" to "Please confirm, otherwise the alarm is raised."),
        "alarm_title" to mapOf("de" to "ALARM wird ausgelöst", "fr" to "ALERTE en cours", "en" to "ALARM being raised"),
        "alarm_text" to mapOf(
            "de" to "Kontakt {n} wird alarmiert.",
            "fr" to "Le contact {n} est alerté.",
            "en" to "Contact {n} is being alerted."),
        "alarm_text_none" to mapOf(
            "de" to "Keine Kontakte hinterlegt – Alarm nur im Tracking.",
            "fr" to "Aucun contact enregistré – alerte uniquement dans le suivi.",
            "en" to "No contacts entered – alarm in the tracking only."),
        "delivered_title" to mapOf("de" to "Alarm ist ausgelöst", "fr" to "L'alerte est donnée", "en" to "Alarm raised"),
        "delivered_text" to mapOf(
            "de" to "Hilfe ist informiert. Bleib ruhig und beweg dich möglichst wenig.",
            "fr" to "Les secours sont informés. Restez calme et bougez le moins possible.",
            "en" to "Help has been informed. Stay calm and move as little as possible."),
        "acked_title" to mapOf("de" to "Kontakt {n} hat bestätigt", "fr" to "Le contact {n} a confirmé", "en" to "Contact {n} has confirmed"),
        "acked_text" to mapOf(
            "de" to "Hilfe ist unterwegs. Der Kontakt versucht, dich zu erreichen.",
            "fr" to "Les secours sont en route. Le contact essaie de vous joindre.",
            "en" to "Help is on the way. The contact is trying to reach you."),
        "countdown_alarm" to mapOf("de" to "Alarm in {s} s", "fr" to "Alerte dans {s} s", "en" to "Alarm in {s} s"),
        "countdown_ask" to mapOf("de" to "Rückfrage in {s} s", "fr" to "Question dans {s} s", "en" to "Check-back in {s} s"),

        // --- SMS to the contacts ------------------------------------------------------------------
        "pilot_default" to mapOf("de" to "Pilot/in", "fr" to "pilote", "en" to "the pilot"),
        "sms_alarm" to mapOf(
            "de" to "AcciDetect TEST: Möglicher Unfall von {name}. {pos} Live-Karte – bitte dort bestätigen, dass Sie versuchen, {name} zu erreichen, und sonst Hilfe holen: {link}",
            "fr" to "AcciDetect TEST : accident possible de {name}. {pos} Carte en direct – veuillez y confirmer que vous essayez de joindre {name} et, sinon, d'appeler les secours : {link}",
            "en" to "AcciDetect TEST: possible accident of {name}. {pos} Live map – please confirm there that you will try to reach {name} and call for help otherwise: {link}"),
        "sms_pos" to mapOf(
            "de" to "Position: {lat}, {lon} (±{acc} m). what3words: {w3w}. Karte: {osm}.",
            "fr" to "Position : {lat}, {lon} (±{acc} m). what3words : {w3w}. Carte : {osm}.",
            "en" to "Position: {lat}, {lon} (±{acc} m). what3words: {w3w}. Map: {osm}."),
        "sms_pos_unknown" to mapOf("de" to "Position unbekannt.", "fr" to "Position inconnue.", "en" to "Position unknown."),
        "sms_thanks" to mapOf(
            "de" to "AcciDetect TEST: Danke, Ihre Bestätigung ist angekommen. Es werden keine weiteren Kontakte alarmiert. Bitte versuchen Sie jetzt, {name} zu erreichen. Gelingt das nicht, rufen Sie die Rettung (Schweiz: Rega 1414, Europa: 112) und nennen Sie die Position aus der Karte.",
            "fr" to "AcciDetect TEST : merci, votre confirmation est bien arrivée. Aucun autre contact ne sera alerté. Essayez maintenant de joindre {name}. Si vous n'y parvenez pas, appelez les secours (Suisse : Rega 1414, Europe : 112) et indiquez la position figurant sur la carte.",
            "en" to "AcciDetect TEST: Thank you, your confirmation has been received. No further contacts will be alerted. Please try to reach {name} now. If you cannot reach them, call the rescue service (Switzerland: Rega 1414, Europe: 112) and give the position from the map."),
        "sms_allclear" to mapOf(
            "de" to "AcciDetect TEST: Entwarnung – {name} ist OK.",
            "fr" to "AcciDetect TEST : fin d'alerte – {name} va bien.",
            "en" to "AcciDetect TEST: all-clear – {name} is OK."),
    )
}
