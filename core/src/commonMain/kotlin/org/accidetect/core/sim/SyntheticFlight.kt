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
 * Erzeugt künstliche Messreihen für Tests und Demos. Die Signale sind stark vereinfacht
 * (nur die Hochachse, Sinus-Muster) und ersetzen KEINE echten Flugaufzeichnungen.
 *
 * ```
 * val samples = SyntheticFlight().stillstand(5.0).flug(120.0).aufprall(8.0).stillstand(300.0).samples()
 * ```
 *
 * Mit den Schaltern lässt sich jede Sensorkombination nachbilden: [gyro] (Gyroskop vorhanden),
 * [baro] (Barometer mit 10 Hz), [doppler] (GNSS liefert die Vertikalgeschwindigkeit; Android
 * tut das nicht, iOS schon).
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

    private fun segment(seconds: Double, speedMs: Double, verticalMs: Double, accel: (Double) -> Double) {
        val stepMs = 1000L / imuHz
        val segmentStart = tMs
        val end = tMs + (seconds * 1000).toLong()
        while (tMs < end) {
            val relS = (tMs - segmentStart) / 1000.0
            out += if (gyro) ImuSample(tMs, 0.0, 0.0, accel(relS), 0.0, 0.0, 0.0) else ImuSample(tMs, 0.0, 0.0, accel(relS))
            if (tMs >= nextGnssMs) {
                out += GnssSample(tMs, lat, lon, altM, speedMs, if (doppler) verticalMs else null, 5.0)
                nextGnssMs += 1000
            }
            if (baro && tMs >= nextBaroMs) {
                out += BaroSample(tMs, 1013.25 * (1.0 - altM / 44_330.0).pow(1.0 / 0.190263))
                nextBaroMs += 100
            }
            lat += speedMs * stepMs / 1000.0 / 111_111.0
            altM += verticalMs * stepMs / 1000.0
            tMs += stepMs
        }
    }

    /** Gerät liegt praktisch still (am Boden oder auf einem regungslosen Piloten). */
    fun stillstand(seconds: Double) = apply {
        segment(seconds, 0.2, 0.0) { G + 0.05 * sin(it * 7.0) }
    }

    /** Gleitflug mit leichter Turbulenz. */
    fun flug(seconds: Double, speedMs: Double = 10.0, verticalMs: Double = -1.0) = apply {
        segment(seconds, speedMs, verticalMs) { G + 0.8 * sin(2 * PI * 0.7 * it) }
    }

    /** Gehen bzw. Rennen mit der angegebenen Schrittfrequenz. */
    fun gehen(seconds: Double, cadenceHz: Double = 1.8, speedMs: Double = 1.2) = apply {
        segment(seconds, speedMs, 0.0) { G + 3.0 * sin(2 * PI * cadenceHz * it) }
    }

    /** Langsames Pendeln, z. B. hängend im Baum. */
    fun pendeln(seconds: Double, frequencyHz: Double = 0.4) = apply {
        segment(seconds, 0.3, 0.0) { G + 3.0 * sin(2 * PI * frequencyHz * it) }
    }

    /** Kurze Aufprallspitze (drei Messwerte) mit [peakG] g. */
    fun aufprall(peakG: Double) = apply {
        segment(3.0 / imuHz, 0.5, -1.0) { peakG * G }
    }

    fun samples(): List<Sample> = out.toList()

    private companion object {
        const val G = 9.81
    }
}
