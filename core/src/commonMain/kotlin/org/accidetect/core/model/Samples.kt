/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.model

/**
 * A sample the app passes to the core.
 *
 * All timestamps are milliseconds (Unix time). The core works exclusively with these timestamps
 * and never with the device clock. This means every recorded flight can be replayed exactly the
 * same way.
 */
sealed interface Sample {
    val tMs: Long
}

/** Acceleration in m/s² including gravity; turn rate in rad/s (optional). */
data class ImuSample(
    override val tMs: Long,
    val ax: Double,
    val ay: Double,
    val az: Double,
    val gx: Double? = null,
    val gy: Double? = null,
    val gz: Double? = null,
) : Sample

/** GNSS position. [verticalSpeedMs] is positive when climbing (Doppler, if available). */
data class GnssSample(
    override val tMs: Long,
    val lat: Double,
    val lon: Double,
    val altM: Double?,
    val groundSpeedMs: Double,
    val verticalSpeedMs: Double?,
    val horizontalAccuracyM: Double,
) : Sample

/** Air pressure from the phone's barometer or a connected vario. Optional. */
data class BaroSample(
    override val tMs: Long,
    val pressureHpa: Double,
) : Sample

/** Another aircraft (FLARM, FANET, OGN, ADS-L). Not evaluated: possible future extension (scenario F4), not pursued for now. */
data class TrafficSample(
    override val tMs: Long,
    val id: String,
    val lat: Double,
    val lon: Double,
    val altM: Double?,
    val source: TrafficSource,
) : Sample

enum class TrafficSource { FLARM, FANET, OGN, ADSL, ANDERE }

/** A pure clock tick without a measurement, so deadlines expire even without new data. */
data class Tick(
    override val tMs: Long,
) : Sample
