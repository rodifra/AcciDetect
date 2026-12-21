/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android.ask

import android.graphics.Color
import java.util.Locale

/**
 * Texts of the check-back. `{s}` = seconds left, `{n}` = number of the contact (stage 3).
 * Ready in German, French and English; every text can be replaced with `copy(…)`.
 */
data class AskTexts(
    val question: String,
    val explanation: String,
    val countdown: String,
    val ok: String,
    val help: String,
    /** Nobody has answered or the pilot asked for help; the message is not confirmed yet. */
    val alarmTitle: String,
    val alarmText: String,
    val contactAlarmText: String,
    /** The message has been passed on. */
    val deliveredTitle: String,
    val deliveredText: String,
    val confirmedTitle: String,
    val confirmedText: String,
    /** Name of the notification category in the system settings. */
    val channelName: String,
) {
    companion object {
        private val GERMAN = AskTexts(
            question = "Alles OK?",
            explanation = "Bitte bestätigen, sonst wird Alarm ausgelöst.",
            countdown = "Alarm in {s} s",
            ok = "Alles OK",
            help = "Hilfe!",
            alarmTitle = "ALARM wird ausgelöst",
            alarmText = "Hilfe wird informiert.",
            contactAlarmText = "Kontakt {n} wird alarmiert.",
            deliveredTitle = "Alarm ist ausgelöst",
            deliveredText = "Die Nachricht ist gesendet. Bleib ruhig und beweg dich möglichst wenig.",
            confirmedTitle = "Kontakt {n} hat bestätigt",
            confirmedText = "Der Kontakt versucht, dich zu erreichen, und holt sonst Hilfe.",
            channelName = "Rückfrage und Alarm",
        )
        private val FRENCH = AskTexts(
            question = "Tout va bien ?",
            explanation = "Veuillez confirmer, sinon l'alerte sera donnée.",
            countdown = "Alerte dans {s} s",
            ok = "Tout va bien",
            help = "À l'aide !",
            alarmTitle = "ALERTE en cours",
            alarmText = "L'alerte est transmise.",
            contactAlarmText = "Le contact {n} est alerté.",
            deliveredTitle = "L'alerte est donnée",
            deliveredText = "Le message est envoyé. Restez calme et bougez le moins possible.",
            confirmedTitle = "Le contact {n} a confirmé",
            confirmedText = "Le contact essaie de vous joindre et appelle les secours sinon.",
            channelName = "Question et alerte",
        )
        private val ENGLISH = AskTexts(
            question = "Are you OK?",
            explanation = "Please confirm, otherwise the alarm is raised.",
            countdown = "Alarm in {s} s",
            ok = "I'm OK",
            help = "Help!",
            alarmTitle = "ALARM being raised",
            alarmText = "Help is being informed.",
            contactAlarmText = "Contact {n} is being alerted.",
            deliveredTitle = "Alarm raised",
            deliveredText = "The message has been sent. Stay calm and move as little as possible.",
            confirmedTitle = "Contact {n} has confirmed",
            confirmedText = "The contact is trying to reach you and calls for help otherwise.",
            channelName = "Check-back and alarm",
        )

        /** Texts for `de`, `fr` or `en`; English for every other language. */
        @JvmStatic
        @JvmOverloads
        fun forLanguage(language: String = Locale.getDefault().language): AskTexts = when (language) {
            "de" -> GERMAN
            "fr" -> FRENCH
            else -> ENGLISH
        }
    }
}

/** Texts and colours of the check-back. The defaults work without any adaptation. */
data class AskStyle @JvmOverloads constructor(
    val texts: AskTexts = AskTexts.forLanguage(),
    val background: Int = Color.WHITE,
    val text: Int = Color.rgb(29, 35, 42),
    val alarm: Int = Color.rgb(184, 50, 42),
    val ok: Int = Color.rgb(47, 125, 79),
    val help: Int = Color.rgb(184, 50, 42),
    val buttonText: Int = Color.WHITE,
    /** Small icon of the notification (a drawable of the app, white on transparent). */
    val notificationIcon: Int = android.R.drawable.ic_dialog_alert,
)
