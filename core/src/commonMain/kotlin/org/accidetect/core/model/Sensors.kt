/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.model

/**
 * Data sources the core can use. The core continuously detects which of them are present from the
 * incoming samples (maps are reported by the app).
 */
enum class SensorKind(val label: String) {
    GNSS("GNSS (GPS)"),
    BESCHLEUNIGUNG("accelerometer"),
    GYROSKOP("gyroscope"),
    BAROMETER("barometer"),
    VERKEHR("traffic data (FLARM, FANET, OGN, ADS-L)"),
    KARTEN("terrain model and landability map"),
}
