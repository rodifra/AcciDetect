/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.capabilities

import org.accidetect.core.model.BaroSample
import org.accidetect.core.model.GnssSample
import org.accidetect.core.model.ImuSample
import org.accidetect.core.model.Sample
import org.accidetect.core.model.SensorKind
import org.accidetect.core.model.Tick
import org.accidetect.core.model.TrafficSample

/**
 * Continuously detects which data sources actually deliver data (principle G8: missing data is
 * information too). A source counts as available as long as its last sample is more recent than
 * its timeout.
 */
internal class SensorMonitor {
    private val lastSeen = mutableMapOf<SensorKind, Long>()
    private var firstSampleMs: Long? = null
    var mapsAvailable: Boolean = false

    /**
     * The gyroscope is switched off on purpose (outside the flight, to save battery). A gyroscope
     * that has delivered data before then stays available; after switching it on again it has
     * [GYRO_RESUME_MS] to deliver again.
     */
    private var gyroPaused = false

    /** True once the gyroscope has delivered data. */
    val gyroSeen: Boolean get() = SensorKind.GYROSKOP in lastSeen

    fun setGyroPaused(paused: Boolean, nowMs: Long) {
        if (paused == gyroPaused) return
        gyroPaused = paused
        if (!paused && gyroSeen) lastSeen[SensorKind.GYROSKOP] = nowMs + GYRO_RESUME_MS - timeoutMs(SensorKind.GYROSKOP)
    }

    var available: Set<SensorKind> = emptySet()
        private set

    fun onSample(s: Sample) {
        if (firstSampleMs == null) firstSampleMs = s.tMs
        when (s) {
            is GnssSample -> lastSeen[SensorKind.GNSS] = s.tMs
            is ImuSample -> {
                lastSeen[SensorKind.BESCHLEUNIGUNG] = s.tMs
                if (s.gx != null && s.gy != null && s.gz != null) lastSeen[SensorKind.GYROSKOP] = s.tMs
            }
            is BaroSample -> lastSeen[SensorKind.BAROMETER] = s.tMs
            is TrafficSample -> lastSeen[SensorKind.VERKEHR] = s.tMs
            is Tick -> Unit
        }
    }

    /** Updates [available]; true if something has changed. */
    fun update(nowMs: Long): Boolean {
        // Warm-up time: the sources do not deliver their first values at the same time.
        val first = firstSampleMs ?: return false
        if (nowMs - first < WARMUP_MS) return false
        val current = buildSet {
            for ((kind, t) in lastSeen) if (nowMs - t <= timeoutMs(kind) || (kind == SensorKind.GYROSKOP && gyroPaused)) add(kind)
            if (mapsAvailable) add(SensorKind.KARTEN)
        }
        if (current == available) return false
        available = current
        return true
    }

    private companion object {
        const val WARMUP_MS = 5_000L
        const val GYRO_RESUME_MS = 10_000L
    }

    private fun timeoutMs(kind: SensorKind): Long = when (kind) {
        SensorKind.GNSS -> 15_000
        // Phones may deliver motion data in batches of a few seconds to save battery.
        SensorKind.BESCHLEUNIGUNG, SensorKind.GYROSKOP -> 6_000
        SensorKind.BAROMETER -> 10_000
        SensorKind.VERKEHR -> 120_000
        SensorKind.KARTEN -> Long.MAX_VALUE
    }
}
