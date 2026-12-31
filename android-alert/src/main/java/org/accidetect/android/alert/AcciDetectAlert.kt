/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android.alert

import android.content.Context
import android.location.Location
import org.accidetect.android.ask.AskController
import org.accidetect.android.ask.AskStyle
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.Position
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.simple.SafetyResult

/**
 * An emergency contact. [address] is whatever the app needs to reach the person (phone number, user
 * name, …); the library does not evaluate it. [language] selects the text: de, fr, otherwise en.
 */
data class AlertContact(val name: String, val address: String, val language: String = "en")

enum class AlertKind {
    /** Tell the contact now that the pilot may need help. */
    ALARM,

    /** The pilot is fine after all. Goes to every contact who has received an [ALARM]. */
    ALL_CLEAR,
}

/**
 * A message the app has to send now.
 *
 * @param contactIndex 0 = first contact
 * @param text ready-made text in the contact's language; the app may write its own instead
 * @param reasons in English, with measured values
 */
class AlertMessage internal constructor(
    val kind: AlertKind,
    val contact: AlertContact,
    val contactIndex: Int,
    val text: String,
    val position: Position?,
    val reasons: List<String>,
    private val onDelivered: () -> Unit,
) {
    /**
     * With [AlertKind.ALARM]: call this when the message has really gone out. The siren stops and the
     * screen reassures the person. If it could not be sent, simply do not call it: the siren goes on
     * and the next contact follows after the waiting time.
     */
    fun delivered() {
        if (kind == AlertKind.ALARM) onDelivered()
    }

    override fun toString() = "AlertMessage($kind, contact ${contactIndex + 1}, $text)"
}

/**
 * Integration stage 3 for Android: like stage 2 (detection and "Are you OK?"), and additionally alerts
 * the contacts one after another until one of them confirms.
 *
 * ```kotlin
 * val safety = AcciDetectAlert.start(context, pilotName, contacts) { message ->
 *     mySender.send(message.contact.address, message.text, onSuccess = { message.delivered() })
 * }
 * safety.contactConfirmed(0)   // the first contact looks after it: no further contacts are alerted
 * ```
 *
 * **The app sends the messages**, because only it knows a suitable way (own server, SMS, messenger).
 * The callback runs on the main thread. The same requirements as for stage 2 apply.
 */
class AcciDetectAlert private constructor(
    private val pilotName: String,
    private val contacts: List<AlertContact>,
    private val confirmLink: (Int) -> String?,
    private val onMessage: (AlertMessage) -> Unit,
) {
    private lateinit var controller: AskController
    private val alerted = sortedSetOf<Int>()

    /** Result of stage 1, e.g. to show that sensors are missing. */
    val status: SafetyResult? get() = controller.result

    /** Contact [contactIndex] looks after it. No further contacts are alerted. */
    fun contactConfirmed(contactIndex: Int) = controller.confirmed(contactIndex)

    /** Same as the button on the screen. Contacts who have been alerted receive the all-clear. */
    fun imOk() = controller.imOk()

    /** The pilot asks for help, e.g. with a button in the app: alarm without waiting. */
    fun needHelp() = controller.needHelp()

    /** The pilot has ended the flight in the app: no check-back for this flight. */
    fun endFlight() = controller.endFlight()

    /**
     * Passes on a location the app already has, e.g. from its own tracking. As long as such locations
     * arrive at least every 10 s, the library's own GNSS pauses and uses no battery; it starts again by
     * itself when they stop.
     */
    fun addLocation(location: Location) = controller.addLocation(location)

    /**
     * Ends monitoring, check-back, siren and alarm. Ending by hand always means "I'm OK": contacts
     * who have been alerted receive the all-clear.
     */
    fun stop() {
        controller.stop()
        alerted.clear()
    }

    private fun handle(e: DetectionEvent) {
        when (e) {
            is DetectionEvent.Alarm -> {
                val index = e.contactIndex ?: return
                val contact = contacts[index]
                alerted += index
                val text = AlertTexts.alarm(contact.language, pilotName, e.position,
                    pilotAsked = e.reasons.any { it.scenarioId == "PILOT" }, confirmLink(index))
                onMessage(AlertMessage(AlertKind.ALARM, contact, index, text, e.position, e.reasons.map { it.text }) {
                    controller.delivered(index)
                })
            }
            is DetectionEvent.AllClear -> {
                if (e.revokeAlarm) sendAllClear(controller.result?.position, listOf(e.detail))
                alerted.clear()
            }
            else -> Unit
        }
    }

    private fun sendAllClear(position: Position?, reasons: List<String>) {
        for (index in alerted.toList()) {
            val contact = contacts[index]
            onMessage(AlertMessage(AlertKind.ALL_CLEAR, contact, index,
                AlertTexts.allClear(contact.language, pilotName), position, reasons) {})
        }
    }

    companion object {
        /**
         * @param pilotName appears in the messages
         * @param contacts in the order in which they are alerted; at least one
         * @param confirmLink optional: a personal link per contact (0 = first) with which the contact
         * confirms on the app's own server; it is added to the message
         * @param style texts and colours of the check-back; by default in the language of the phone
         * @param simulate plays a synthetic flight with an impact. The messages are passed on for real!
         * @param onStatus optional: the results of stage 1, e.g. missing sensors
         * @param gpsOnly base version: GNSS only, the motion sensors stay off (see `AcciDetectMonitor.start`)
         * @throws IllegalArgumentException if [contacts] is empty, because nobody could be alerted.
         * Use stage 2 for pilots without contacts.
         */
        @JvmStatic
        @JvmOverloads
        fun start(
            context: Context,
            pilotName: String,
            contacts: List<AlertContact>,
            confirmLink: (Int) -> String? = { null },
            style: AskStyle = AskStyle(),
            discipline: Discipline = Discipline.GLEITSCHIRM,
            params: ParameterSet = ParameterSet(),
            simulate: Boolean = false,
            onStatus: (SafetyResult) -> Unit = {},
            gpsOnly: Boolean = false,
            onMessage: (AlertMessage) -> Unit,
        ): AcciDetectAlert {
            require(contacts.isNotEmpty()) { "At least one contact is needed; use stage 2 for pilots without contacts" }
            val alert = AcciDetectAlert(pilotName, contacts.toList(), confirmLink, onMessage)
            alert.controller = AskController(context, style, discipline, params, contacts.size, simulate, alert::handle, onStatus, gpsOnly)
            alert.controller.start()
            return alert
        }

        /** See [AskController.missingPermissions]. */
        @JvmStatic
        fun missingPermissions(context: Context): List<String> = AskController.missingPermissions(context)
    }
}
