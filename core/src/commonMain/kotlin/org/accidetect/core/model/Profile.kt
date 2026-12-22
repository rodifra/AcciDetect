/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.model

/** Set before use; later determines the parameter profile. (German identifiers: paraglider, hang glider, paramotor.) */
enum class Discipline { GLEITSCHIRM, TANDEM, HIKE_AND_FLY, SPEEDFLYING, HAENGEGLEITER, MOTORSCHIRM }

enum class PhonePlacement { COCKPIT, HOSENTASCHE, AUTOMATISCH }

/**
 * The pilot's settings before the flight. The reserve type is deliberately not part of it: the
 * detection must work for every reserve (decision of the project owner, 22.12.2026).
 *
 * @param contactCount number of emergency contacts entered. Only the app knows the contacts
 * themselves (names, numbers); the core addresses them by their index 0, 1, 2 …
 */
data class PilotProfile(
    val discipline: Discipline,
    val placement: PhonePlacement = PhonePlacement.AUTOMATISCH,
    val contactCount: Int,
) {
    init {
        require(contactCount >= 0) { "contactCount must not be negative" }
    }
}
