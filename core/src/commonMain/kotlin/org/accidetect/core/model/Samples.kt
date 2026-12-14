/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.model

/**
 * Ein Messwert, den die App an den Kern übergibt.
 *
 * Alle Zeitstempel sind Millisekunden (Unix-Zeit). Der Kern arbeitet ausschliesslich mit diesen
 * Zeitstempeln und nie mit der Uhr des Geräts. Dadurch lässt sich jeder aufgezeichnete Flug
 * exakt gleich nachspielen.
 */
sealed interface Sample {
    val tMs: Long
}

/** Beschleunigung in m/s² inklusive Schwerkraft; Drehrate in rad/s (optional). */
data class ImuSample(
    override val tMs: Long,
    val ax: Double,
    val ay: Double,
    val az: Double,
    val gx: Double? = null,
    val gy: Double? = null,
    val gz: Double? = null,
) : Sample

/** GNSS-Position. [verticalSpeedMs] ist positiv beim Steigen (Doppler, falls verfügbar). */
data class GnssSample(
    override val tMs: Long,
    val lat: Double,
    val lon: Double,
    val altM: Double?,
    val groundSpeedMs: Double,
    val verticalSpeedMs: Double?,
    val horizontalAccuracyM: Double,
) : Sample

/** Luftdruck vom Barometer des Handys oder eines angeschlossenen Varios. Optional. */
data class BaroSample(
    override val tMs: Long,
    val pressureHpa: Double,
) : Sample

/** Ein anderes Fluggerät (FLARM, FANET, OGN, ADS-L). Noch nicht ausgewertet (Szenario F4 geplant). */
data class TrafficSample(
    override val tMs: Long,
    val id: String,
    val lat: Double,
    val lon: Double,
    val altM: Double?,
    val source: TrafficSource,
) : Sample

enum class TrafficSource { FLARM, FANET, OGN, ADSL, ANDERE }

/** Reiner Zeittakt ohne Messwert, damit Fristen auch ohne neue Daten ablaufen. */
data class Tick(
    override val tMs: Long,
) : Sample
