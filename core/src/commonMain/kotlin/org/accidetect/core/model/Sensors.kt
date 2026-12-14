/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.model

/**
 * Datenquellen, die der Kern nutzen kann. Welche davon vorhanden sind, erkennt der Kern laufend
 * aus den eintreffenden Messwerten (Karten werden von der App gemeldet).
 */
enum class SensorKind(val label: String) {
    GNSS("GNSS (GPS)"),
    BESCHLEUNIGUNG("Beschleunigungssensor"),
    GYROSKOP("Gyroskop"),
    BAROMETER("Barometer"),
    VERKEHR("Verkehrsdaten (FLARM, FANET, OGN, ADS-L)"),
    KARTEN("Geländemodell und Landbarkeitskarte"),
}
