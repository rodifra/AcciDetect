/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.sim

import org.accidetect.core.model.BaroSample
import org.accidetect.core.model.GnssSample
import org.accidetect.core.model.ImuSample
import org.accidetect.core.model.Sample
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * Generates artificial sample series for tests and demos. The signals are heavily simplified
 * (vertical axis only, sine patterns) and do NOT replace real flight recordings.
 *
 * ```
 * val samples = SyntheticFlight().still(5.0).fly(120.0).impact(8.0).still(300.0).samples()
 * ```
 *
 * The switches reproduce any sensor combination: [gyro] (gyroscope present), [baro] (barometer at
 * 10 Hz), [doppler] (GNSS provides the vertical speed; Android does not, iOS does).
 */
class SyntheticFlight(
    startMs: Long = 1_767_225_600_000L,
    private val imuHz: Int = 50,
    private val gyro: Boolean = true,
    private val baro: Boolean = false,
    private val doppler: Boolean = true,
) {
    private val out = mutableListOf<Sample>()
    private var tMs = startMs
    private var nextGnssMs = startMs
    private var nextBaroMs = startMs
    private var lat = 46.68
    private val lon = 7.86
    private var altM = 1500.0

    private fun segment(
        seconds: Double,
        speedMs: Double,
        verticalMs: Double,
        turnRadS: Double = 0.0,
        gyroX: ((Double) -> Double)? = null,
        move: Boolean = true,
        accel: (Double) -> Double,
    ) {
        val stepMs = 1000L / imuHz
        val segmentStart = tMs
        val end = tMs + (seconds * 1000).toLong()
        while (tMs < end) {
            val relS = (tMs - segmentStart) / 1000.0
            out += if (gyro) ImuSample(tMs, 0.0, 0.0, accel(relS), gyroX?.invoke(relS) ?: 0.0, 0.0, turnRadS) else ImuSample(tMs, 0.0, 0.0, accel(relS))
            if (tMs >= nextGnssMs) {
                out += GnssSample(tMs, lat, lon, altM, speedMs, if (doppler) verticalMs else null, 5.0)
                nextGnssMs += 1000
            }
            if (baro && tMs >= nextBaroMs) {
                out += BaroSample(tMs, 1013.25 * (1.0 - altM / 44_330.0).pow(1.0 / 0.190263))
                nextBaroMs += 100
            }
            if (move) lat += speedMs * stepMs / 1000.0 / 111_111.0
            altM += verticalMs * stepMs / 1000.0
            tMs += stepMs
        }
    }

    /** Device lies practically still (on the ground or on a motionless pilot). */
    fun still(seconds: Double) = apply {
        // Ground speed shows GNSS noise, the position stays (otherwise it would drift 12 m a minute).
        segment(seconds, 0.2, 0.0, move = false) { G + 0.05 * sin(it * 7.0) }
    }

    /** Gliding flight with light turbulence. */
    fun fly(seconds: Double, speedMs: Double = 10.0, verticalMs: Double = -1.0) = apply {
        segment(seconds, speedMs, verticalMs) { G + 0.8 * sin(2 * PI * 0.7 * it) }
    }

    /** Walking or running at the given step frequency. */
    fun walk(seconds: Double, cadenceHz: Double = 1.8, speedMs: Double = 1.2) = apply {
        segment(seconds, speedMs, 0.0) { G + 3.0 * sin(2 * PI * cadenceHz * it) }
    }

    /** Running, e.g. a take-off run (step frequency 3 Hz). */
    fun run(seconds: Double, cadenceHz: Double = 3.0, speedMs: Double = 3.5) = walk(seconds, cadenceHz, speedMs)

    /**
     * Spiral or rotation: constant turn rate [turnRateDegS] at load factor [loadG] (e.g. 1.0 for an
     * uncontrolled rotation without centripetal load).
     */
    fun spiral(seconds: Double, turnRateDegS: Double = 150.0, loadG: Double = 3.0, speedMs: Double = 15.0, verticalMs: Double = -15.0) = apply {
        segment(seconds, speedMs, verticalMs, turnRateDegS * PI / 180.0) { loadG * G + 0.3 * sin(2 * PI * 0.5 * it) }
    }

    /**
     * Cockpit that tipped forward and flaps back and forth (pilot already out of the harness): the turn
     * rate about one axis changes direction [frequencyHz] times per second.
     */
    fun flap(seconds: Double, rateDegS: Double = 300.0, frequencyHz: Double = 2.5, speedMs: Double = 10.0, verticalMs: Double = -1.0) = apply {
        segment(seconds, speedMs, verticalMs, gyroX = { rateDegS * PI / 180.0 * sin(2 * PI * frequencyHz * it) }) {
            G + 0.8 * sin(2 * PI * 0.7 * it)
        }
    }

    /**
     * Irregular steps with pauses, like gathering the wing and taking off the harness: short step
     * bursts with varying intervals.
     */
    fun gatherWing(seconds: Double) = apply {
        val pattern = doubleArrayOf(0.45, 0.7, 0.55, 1.6, 0.4, 0.8, 0.5, 2.5, 0.65, 0.45, 0.75, 1.2, 0.6, 3.0)
        val times = mutableListOf<Double>()
        var t = 0.3
        var i = 0
        while (t < seconds) {
            times += t
            t += pattern[i++ % pattern.size]
        }
        segment(seconds, 0.4, 0.0) { rel ->
            val pulse = times.any { rel >= it && rel < it + 0.1 }
            G + if (pulse) 4.0 else 0.05 * sin(rel * 7.0)
        }
    }

    /** Slow swinging, e.g. hanging in a tree. */
    fun swing(seconds: Double, frequencyHz: Double = 0.4) = apply {
        segment(seconds, 0.3, 0.0) { G + 3.0 * sin(2 * PI * frequencyHz * it) }
    }

    /** Short impact peak (three samples) of [peakG] g. */
    fun impact(peakG: Double) = apply {
        segment(3.0 / imuHz, 0.5, -1.0) { peakG * G }
    }

    fun samples(): List<Sample> = out.toList()

    private companion object {
        const val G = 9.81
    }
}
