/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.motion

import org.accidetect.core.model.ImuSample
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.params.Params
import org.accidetect.core.util.STANDARD_GRAVITY
import kotlin.math.sqrt

/**
 * Wertet den Beschleunigungssensor aus: Aufprallspitzen und Schritte (Gehen, Rennen).
 *
 * Die Auswertung nutzt nur den Betrag der Beschleunigung und ist damit unabhängig davon, wie das
 * Handy im Cockpit oder in der Tasche liegt.
 */
internal class MotionAnalyzer(private val p: ParameterSet) {

    data class Impact(val tMs: Long, val g: Double)

    data class Locomotion(val firstStepMs: Long, val steps: Int, val cadenceHz: Double, val running: Boolean)

    private var gravity = STANDARD_GRAVITY
    private var lastTMs: Long? = null
    private var aboveStepPeak = false
    private var lastStepMs: Long? = null
    private val steps = ArrayDeque<Long>()
    private val impacts = ArrayDeque<Impact>()

    fun onImu(s: ImuSample) {
        val magnitude = sqrt(s.ax * s.ax + s.ay * s.ay + s.az * s.az)

        // Schwerkraft-Anteil als gleitender Mittelwert (Zeitkonstante GRAVITY_TAU_S).
        val previous = lastTMs
        if (previous != null && s.tMs > previous) {
            val dt = (s.tMs - previous) / 1000.0
            gravity += dt / (GRAVITY_TAU_S + dt) * (magnitude - gravity)
        }
        lastTMs = s.tMs

        detectImpact(s.tMs, magnitude / STANDARD_GRAVITY)
        detectStep(s.tMs, magnitude - gravity)

        val window = p.ms(Params.STEP_WINDOW)
        while (steps.isNotEmpty() && s.tMs - steps.first() > window) steps.removeFirst()
        while (impacts.isNotEmpty() && s.tMs - impacts.first().tMs > IMPACT_MEMORY_MS) impacts.removeFirst()
    }

    private fun detectImpact(tMs: Long, g: Double) {
        if (g < p[Params.IMPACT_G]) return
        val last = impacts.lastOrNull()
        if (last != null && tMs - last.tMs < IMPACT_MERGE_MS) {
            // Gleicher Aufprall: nur die höchste Spitze behalten.
            if (g > last.g) {
                impacts.removeLast()
                impacts.addLast(Impact(tMs, g))
            }
        } else {
            impacts.addLast(Impact(tMs, g))
        }
    }

    private fun detectStep(tMs: Long, dynamic: Double) {
        val peak = p[Params.STEP_PEAK]
        if (dynamic > peak) {
            if (!aboveStepPeak) {
                aboveStepPeak = true
                val last = lastStepMs
                if (last == null || tMs - last >= p.ms(Params.STEP_MIN_INTERVAL)) {
                    steps.addLast(tMs)
                    lastStepMs = tMs
                }
            }
        } else if (dynamic < peak * 0.5) {
            aboveStepPeak = false
        }
    }

    /**
     * Liefert Gehen oder Rennen, wenn im Zeitfenster genügend regelmässige Schritte mit passender
     * Frequenz liegen. Schritte vor [notBeforeMs] zählen nicht (z. B. vor dem Flugende).
     */
    fun locomotion(nowMs: Long, notBeforeMs: Long): Locomotion? {
        val window = p.ms(Params.STEP_WINDOW)
        val recent = steps.filter { it >= notBeforeMs && nowMs - it <= window }
        if (recent.size < p[Params.STEP_MIN_COUNT].toInt() || recent.size < 2) return null

        val intervals = recent.zipWithNext { a, b -> (b - a).toDouble() }
        val mean = intervals.average()
        if (mean <= 0.0) return null
        val deviation = sqrt(intervals.sumOf { (it - mean) * (it - mean) } / intervals.size)
        val cadence = 1000.0 / mean

        if (cadence < p[Params.CADENCE_MIN] || cadence > p[Params.CADENCE_MAX]) return null
        if (deviation / mean > p[Params.STEP_IRREGULARITY]) return null
        return Locomotion(recent.first(), recent.size, cadence, cadence >= p[Params.CADENCE_RUN])
    }

    /** Höchste Aufprallspitze im Zeitraum [fromMs, toMs]. */
    fun maxImpact(fromMs: Long, toMs: Long): Impact? =
        impacts.filter { it.tMs in fromMs..toMs }.maxByOrNull { it.g }

    private companion object {
        const val GRAVITY_TAU_S = 2.0
        const val IMPACT_MERGE_MS = 1_000L
        const val IMPACT_MEMORY_MS = 120_000L
    }
}
