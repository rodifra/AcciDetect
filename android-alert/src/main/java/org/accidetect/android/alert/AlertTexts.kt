/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android.alert

import org.accidetect.core.model.Position
import java.util.Locale

/** Ready-made messages to the contacts in German, French and English. */
internal object AlertTexts {

    fun alarm(language: String, pilot: String, position: Position?, pilotAsked: Boolean, link: String?): String {
        val t = TEXTS[language] ?: TEXTS.getValue("en")
        return listOfNotNull(
            (if (pilotAsked) t.asked else t.suspected).replace("{name}", pilot.ifBlank { t.pilot }),
            position?.let { position(t, it) } ?: t.noPosition,
            t.action,
            link?.let { t.confirm.replace("{link}", it) },
        ).joinToString(" ")
    }

    fun allClear(language: String, pilot: String): String {
        val t = TEXTS[language] ?: TEXTS.getValue("en")
        return t.allClear.replace("{name}", pilot.ifBlank { t.pilot })
    }

    private fun position(t: T, p: Position): String {
        val at = String.format(Locale.ROOT, "%.5f,%.5f", p.lat, p.lon)
        return t.position.replace("{pos}", at.replace(",", ", ")).replace("{acc}", p.accuracyM.toInt().toString())
            .replace("{w3w}", "https://what3words.com/$at")
    }

    private class T(
        val pilot: String, val suspected: String, val asked: String, val position: String, val noPosition: String,
        val action: String, val confirm: String, val allClear: String,
    )

    private val TEXTS = mapOf(
        "de" to T(
            pilot = "Die Pilotin oder der Pilot",
            suspected = "ALARM: {name} hatte möglicherweise einen Flugunfall und antwortet nicht.",
            asked = "ALARM: {name} bittet nach einem Flug um Hilfe.",
            position = "Position: {pos} (±{acc} m), {w3w} .",
            noPosition = "Position unbekannt.",
            action = "Bitte jetzt anrufen. Falls das nicht gelingt, Rettung rufen (Schweiz 1414, Europa 112).",
            confirm = "Hier bestätigen: {link}",
            allClear = "Entwarnung: {name} ist OK.",
        ),
        "fr" to T(
            pilot = "Le pilote ou la pilote",
            suspected = "ALERTE : {name} a peut-être eu un accident de vol et ne répond pas.",
            asked = "ALERTE : {name} demande de l'aide après un vol.",
            position = "Position : {pos} (±{acc} m), {w3w} .",
            noPosition = "Position inconnue.",
            action = "Veuillez appeler maintenant. En cas d'échec, appelez les secours (Suisse 1414, Europe 112).",
            confirm = "Confirmer ici : {link}",
            allClear = "Fin d'alerte : {name} va bien.",
        ),
        "en" to T(
            pilot = "The pilot",
            suspected = "ALARM: {name} may have had a flying accident and does not answer.",
            asked = "ALARM: {name} is asking for help after a flight.",
            position = "Position: {pos} (±{acc} m), {w3w} .",
            noPosition = "Position unknown.",
            action = "Please call now. If that fails, call the rescue service (Switzerland 1414, Europe 112).",
            confirm = "Confirm here: {link}",
            allClear = "All-clear: {name} is OK.",
        ),
    )
}
