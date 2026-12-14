/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.model

/** The pilot's input in the app. */
sealed interface UserAction {
    /** "I'm OK" during check-back, siren or after an alarm (then a revocation). */
    data object ImOk : UserAction

    /** The pilot asks for help themselves: immediate alarm. */
    data object NeedHelp : UserAction

    /** The pilot ends the flight in the app (stops the track): ends monitoring. */
    data object EndFlight : UserAction
}

/** The app's feedback on executed actions. */
sealed interface ActionResult {
    /** The alarm with coordinates has demonstrably been delivered. */
    data class AlarmDelivered(val contactIndex: Int?) : ActionResult

    /** The contact has confirmed the alarm (only for channels that support confirmations). */
    data class ContactAcknowledged(val contactIndex: Int) : ActionResult
}
