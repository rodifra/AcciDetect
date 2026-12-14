/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.model

/** Eingaben des Piloten in der App. */
sealed interface UserAction {
    /** „Alles OK“ während Rückfrage, Sirene oder nach einem Alarm (dann Widerruf). */
    data object ImOk : UserAction

    /** Pilot fordert selbst Hilfe an: sofortiger Alarm. */
    data object NeedHelp : UserAction

    /** Pilot beendet den Flug in der App (Track stoppen): beendet die Überwachung. */
    data object EndFlight : UserAction
}

/** Rückmeldungen der App zu ausgeführten Aktionen. */
sealed interface ActionResult {
    /** Der Alarm mit Koordinaten ist nachweislich zugestellt. */
    data class AlarmDelivered(val contactIndex: Int?) : ActionResult

    /** Der Kontakt hat den Alarm bestätigt (nur bei Kanälen, die Bestätigungen kennen). */
    data class ContactAcknowledged(val contactIndex: Int) : ActionResult
}
