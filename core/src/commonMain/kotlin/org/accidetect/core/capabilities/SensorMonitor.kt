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
 * Erkennt laufend, welche Datenquellen tatsächlich Daten liefern (Grundsatz G8: fehlende Daten
 * sind auch eine Information). Eine Quelle gilt als verfügbar, solange ihr letzter Messwert
 * jünger ist als ihre Frist.
 */
internal class SensorMonitor {
    private val lastSeen = mutableMapOf<SensorKind, Long>()
    private var firstSampleMs: Long? = null
    var mapsAvailable: Boolean = false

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

    /** Aktualisiert [available]; true, wenn sich etwas geändert hat. */
    fun update(nowMs: Long): Boolean {
        // Anlaufzeit: die Quellen liefern ihre ersten Werte nicht gleichzeitig.
        val first = firstSampleMs ?: return false
        if (nowMs - first < WARMUP_MS) return false
        val current = buildSet {
            for ((kind, t) in lastSeen) if (nowMs - t <= timeoutMs(kind)) add(kind)
            if (mapsAvailable) add(SensorKind.KARTEN)
        }
        if (current == available) return false
        available = current
        return true
    }

    private companion object {
        const val WARMUP_MS = 5_000L
    }

    private fun timeoutMs(kind: SensorKind): Long = when (kind) {
        SensorKind.GNSS -> 15_000
        SensorKind.BESCHLEUNIGUNG, SensorKind.GYROSKOP -> 3_000
        SensorKind.BAROMETER -> 10_000
        SensorKind.VERKEHR -> 120_000
        SensorKind.KARTEN -> Long.MAX_VALUE
    }
}
