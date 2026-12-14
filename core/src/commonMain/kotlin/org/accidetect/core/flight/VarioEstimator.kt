/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.flight

import org.accidetect.core.model.BaroSample
import org.accidetect.core.model.GnssSample
import kotlin.math.pow

/** Source of the vertical speed, from precise to rough (German identifiers: GNSS altitude, none). */
enum class VarioSource { GNSS_DOPPLER, BAROMETER, GNSS_HOEHE, KEINE }

internal data class VerticalSpeed(val value: Double, val source: VarioSource) {
    /** Rough sources need larger tolerances. */
    val coarse: Boolean get() = source == VarioSource.GNSS_HOEHE || source == VarioSource.KEINE
}

/**
 * Vertical speed with a fallback chain: GNSS Doppler → barometer → derivative of GNSS altitude.
 * Android provides no GNSS Doppler for the vertical; without a barometer only the rough derivative
 * of GNSS altitude remains there.
 *
 * TODO: fusion with acceleration (Kalman filter) and estimation of barometer quality.
 */
internal class VarioEstimator {
    private var lastBaroAlt: Double? = null
    private var lastBaroT: Long? = null
    private var baroVs: Double? = null
    private var lastBaroVsT: Long? = null
    private val baroHistory = ArrayDeque<Pair<Long, Double>>()
    private val altitudeHistory = ArrayDeque<Pair<Long, Double>>()

    private var gnssRefAlt: Double? = null
    private var gnssRefT: Long? = null
    private var gnssVs: Double? = null
    private var lastGnssVsT: Long? = null

    fun onBaro(s: BaroSample) {
        val altitude = 44_330.0 * (1.0 - (s.pressureHpa / 1013.25).pow(0.190263))
        val previousAlt = lastBaroAlt
        val previousT = lastBaroT
        if (previousAlt != null && previousT != null && s.tMs > previousT) {
            val dt = (s.tMs - previousT) / 1000.0
            val raw = (altitude - previousAlt) / dt
            val current = baroVs
            val smoothed = if (current == null) raw else current + dt / (BARO_SMOOTHING_S + dt) * (raw - current)
            baroVs = smoothed
            lastBaroVsT = s.tMs
            baroHistory.addLast(s.tMs to smoothed)
            while (baroHistory.isNotEmpty() && s.tMs - baroHistory.first().first > HISTORY_MS) baroHistory.removeFirst()
        }
        if (altitudeHistory.isEmpty() || s.tMs - altitudeHistory.last().first >= ALTITUDE_STEP_MS) {
            altitudeHistory.addLast(s.tMs to altitude)
            while (s.tMs - altitudeHistory.first().first > ALTITUDE_HISTORY_MS) altitudeHistory.removeFirst()
        }
        lastBaroAlt = altitude
        lastBaroT = s.tMs
    }

    fun onGnss(s: GnssSample) {
        val alt = s.altM ?: return
        val refAlt = gnssRefAlt
        val refT = gnssRefT
        if (refAlt == null || refT == null) {
            gnssRefAlt = alt
            gnssRefT = s.tMs
            return
        }
        val dt = (s.tMs - refT) / 1000.0
        if (dt < GNSS_MIN_SPAN_S) return
        val raw = (alt - refAlt) / dt
        val current = gnssVs
        gnssVs = if (current == null) raw else current + dt / (GNSS_SMOOTHING_S + dt) * (raw - current)
        lastGnssVsT = s.tMs
        gnssRefAlt = alt
        gnssRefT = s.tMs
    }

    fun verticalSpeed(gnss: GnssSample): VerticalSpeed {
        gnss.verticalSpeedMs?.let { return VerticalSpeed(it, VarioSource.GNSS_DOPPLER) }
        val baro = baroVs
        val baroT = lastBaroVsT
        if (baro != null && baroT != null && gnss.tMs - baroT <= STALE_MS) return VerticalSpeed(baro, VarioSource.BAROMETER)
        val fromAlt = gnssVs
        val altT = lastGnssVsT
        if (fromAlt != null && altT != null && gnss.tMs - altT <= STALE_MS) return VerticalSpeed(fromAlt, VarioSource.GNSS_HOEHE)
        return VerticalSpeed(0.0, VarioSource.KEINE)
    }

    /** Mean barometric vertical speed in the period, or null without data. */
    fun meanBaroVerticalSpeed(fromMs: Long, toMs: Long): Double? {
        val values = baroHistory.filter { it.first in fromMs..toMs }.map { it.second }
        return if (values.isEmpty()) null else values.average()
    }

    /** Mean barometric altitude in the 2 s up to [tMs], or null without data. */
    fun baroAltitudeAt(tMs: Long): Double? {
        val values = altitudeHistory.filter { it.first in (tMs - 2_000)..tMs }.map { it.second }
        return if (values.isEmpty()) null else values.average()
    }

    /** Lowest barometric altitude in the period, or null without data. */
    fun minBaroAltitude(fromMs: Long, toMs: Long): Double? =
        altitudeHistory.filter { it.first in fromMs..toMs }.minOfOrNull { it.second }

    private companion object {
        const val BARO_SMOOTHING_S = 1.0
        const val GNSS_SMOOTHING_S = 4.0
        const val GNSS_MIN_SPAN_S = 2.0
        const val STALE_MS = 5_000L
        const val HISTORY_MS = 60_000L
        const val ALTITUDE_STEP_MS = 200L
        const val ALTITUDE_HISTORY_MS = 600_000L
    }
}
