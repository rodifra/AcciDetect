/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.model

/** Wird vor der Benutzung angegeben und bestimmt später das Parameterprofil. */
enum class Discipline { GLEITSCHIRM, TANDEM, HIKE_AND_FLY, SPEEDFLYING, HAENGEGLEITER, MOTORSCHIRM }

enum class PhonePlacement { COCKPIT, HOSENTASCHE, AUTOMATISCH }

enum class ReserveType { RUNDKAPPE, KREUZKAPPE, STEUERBAR, UNBEKANNT }

/**
 * Angaben des Piloten vor dem Flug.
 *
 * @param contactCount Anzahl hinterlegter Notfallkontakte. Die Kontakte selbst (Namen, Nummern)
 * kennt nur die App; der Kern spricht sie über ihren Index 0, 1, 2 … an.
 */
data class PilotProfile(
    val discipline: Discipline,
    val placement: PhonePlacement = PhonePlacement.AUTOMATISCH,
    val reserve: ReserveType = ReserveType.UNBEKANNT,
    val contactCount: Int,
) {
    init {
        require(contactCount >= 0) { "contactCount darf nicht negativ sein" }
    }
}
