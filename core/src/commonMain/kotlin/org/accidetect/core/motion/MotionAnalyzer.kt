/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.motion

import org.accidetect.core.model.ImuSample
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.params.Params
import org.accidetect.core.util.STANDARD_GRAVITY
import kotlin.math.PI
import kotlin.math.sqrt

/**
 * Evaluates the accelerometer: impact peaks and steps (walking, running).
 *
 * The evaluation only uses the magnitude of the acceleration and is therefore independent of how
 * the phone lies in the cockpit or in a pocket.
 */
internal class MotionAnalyzer(private val p: ParameterSet) {

    data class Impact(val tMs: Long, val g: Double)

    /**
     * A rotation episode: spiral, autorotation or twist. [endMs] is null while it is still running.
     * [coherence] is the share of the rotation that goes in one direction: the magnitude of the summed
     * rotation vector divided by the summed rotation angle. Close to 1 for a spiral or a SAT (the phone
     * turns about a fixed axis), close to 0 for a cockpit that swings or flaps back and forth.
     */
    data class Rotation(
        val startMs: Long,
        val endMs: Long?,
        val maxRateDegS: Double,
        val meanLoadG: Double,
        val coherence: Double = 1.0,
    )

    private class OpenRotation(val startMs: Long) {
        var lastMs = startMs
        var maxRate = 0.0
        var loadSum = 0.0
        var count = 0
        var sumX = 0.0
        var sumY = 0.0
        var sumZ = 0.0
        var angle = 0.0
        fun close(endMs: Long?) = Rotation(startMs, endMs, maxRate, if (count == 0) 1.0 else loadSum / count,
            if (angle <= 0.0) 1.0 else sqrt(sumX * sumX + sumY * sumY + sumZ * sumZ) / angle)
    }

    data class Locomotion(val firstStepMs: Long, val steps: Int, val cadenceHz: Double, val running: Boolean)

    /** Irregular steps: [pairs] consecutive steps with a step-like interval within [windowS]. */
    data class IrregularSteps(val firstStepMs: Long, val steps: Int, val pairs: Int, val windowS: Double)

    private var gravity = STANDARD_GRAVITY
    private var lastTMs: Long? = null
    private var aboveStepPeak = false
    private var lastStepMs: Long? = null
    private val steps = ArrayDeque<Long>()
    private val impacts = ArrayDeque<Impact>()
    private var turnRateDegS = 0.0
    private var loadG = 1.0
    private var openRotation: OpenRotation? = null
    private val rotations = ArrayDeque<Rotation>()

    fun onImu(s: ImuSample) {
        val magnitude = sqrt(s.ax * s.ax + s.ay * s.ay + s.az * s.az)

        // Gravity component as a moving average (time constant GRAVITY_TAU_S).
        val previous = lastTMs
        val dt = if (previous != null && s.tMs > previous) (s.tMs - previous) / 1000.0 else 0.0
        if (dt > 0.0) gravity += dt / (GRAVITY_TAU_S + dt) * (magnitude - gravity)
        lastTMs = s.tMs

        if (s.gx != null && s.gy != null && s.gz != null) {
            val rate = sqrt(s.gx * s.gx + s.gy * s.gy + s.gz * s.gz) * 180.0 / PI
            if (dt > 0.0) {
                turnRateDegS += dt / (ROTATION_TAU_S + dt) * (rate - turnRateDegS)
                loadG += dt / (ROTATION_TAU_S + dt) * (magnitude / STANDARD_GRAVITY - loadG)
            }
            trackRotation(s.tMs)
            openRotation?.takeIf { dt > 0.0 }?.let {
                it.sumX += s.gx * dt
                it.sumY += s.gy * dt
                it.sumZ += s.gz * dt
                it.angle += sqrt(s.gx * s.gx + s.gy * s.gy + s.gz * s.gz) * dt
            }
        }

        detectImpact(s.tMs, magnitude / STANDARD_GRAVITY)
        detectStep(s.tMs, magnitude - gravity)

        val keep = maxOf(p.ms(Params.STEP_WINDOW), p.ms(Params.IRREGULAR_WINDOW))
        while (steps.isNotEmpty() && s.tMs - steps.first() > keep) steps.removeFirst()
        while (impacts.isNotEmpty() && s.tMs - impacts.first().tMs > IMPACT_MEMORY_MS) impacts.removeFirst()
        while (rotations.isNotEmpty() && s.tMs - (rotations.first().endMs ?: s.tMs) > ROTATION_MEMORY_MS) rotations.removeFirst()
    }

    /** Opens a rotation episode above the threshold, closes it below 70 % of it (hysteresis). */
    private fun trackRotation(tMs: Long) {
        val threshold = p[Params.F1_TURN_RATE]
        val open = openRotation
        if (turnRateDegS >= threshold) {
            val r = open ?: OpenRotation(tMs).also { openRotation = it }
            r.lastMs = tMs
            r.maxRate = maxOf(r.maxRate, turnRateDegS)
            r.loadSum += loadG
            r.count++
        } else if (open != null && turnRateDegS < threshold * 0.7) {
            openRotation = null
            if (tMs - open.startMs >= p.ms(Params.F1_MIN_DURATION)) rotations.addLast(open.close(tMs))
        }
    }

    /** Rotation episodes of at least the minimum duration, including one still running. */
    fun rotations(nowMs: Long): List<Rotation> {
        val open = openRotation
        val running = if (open != null && nowMs - open.startMs >= p.ms(Params.F1_MIN_DURATION)) listOf(open.close(null)) else emptyList()
        return rotations.toList() + running
    }

    private fun detectImpact(tMs: Long, g: Double) {
        if (g < minOf(p[Params.IMPACT_G], p[Params.E5_IMPACT_G])) return
        val last = impacts.lastOrNull()
        if (last != null && tMs - last.tMs < IMPACT_MERGE_MS) {
            // Same impact: keep only the highest peak.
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
     * Returns walking or running if the time window contains enough regular steps with a matching
     * frequency. Steps before [notBeforeMs] do not count (e.g. before the end of flight).
     */
    fun locomotion(nowMs: Long, notBeforeMs: Long, minSteps: Int = p[Params.STEP_MIN_COUNT].toInt()): Locomotion? {
        val window = p.ms(Params.STEP_WINDOW)
        val recent = steps.filter { it >= notBeforeMs && nowMs - it <= window }
        if (recent.size < minSteps || recent.size < 2) return null

        val intervals = recent.zipWithNext { a, b -> (b - a).toDouble() }
        val mean = intervals.average()
        if (mean <= 0.0) return null
        val deviation = sqrt(intervals.sumOf { (it - mean) * (it - mean) } / intervals.size)
        val cadence = 1000.0 / mean

        if (cadence < p[Params.CADENCE_MIN] || cadence > p[Params.CADENCE_MAX]) return null
        if (deviation / mean > p[Params.STEP_IRREGULARITY]) return null
        return Locomotion(recent.first(), recent.size, cadence, cadence >= p[Params.CADENCE_RUN])
    }

    /**
     * Irregular steps, e.g. gathering the wing and taking off the harness after landing: enough pairs of
     * consecutive steps whose interval matches a step frequency between CADENCE_MIN and CADENCE_MAX,
     * without requiring a regular rhythm. Swinging in a tree (below about 1 Hz) produces longer
     * intervals and does not count.
     */
    fun irregularSteps(nowMs: Long, notBeforeMs: Long): IrregularSteps? {
        val window = p.ms(Params.IRREGULAR_WINDOW)
        val recent = steps.filter { it >= notBeforeMs && nowMs - it <= window }
        if (recent.size < 2) return null
        val shortest = 1000.0 / p[Params.CADENCE_MAX]
        val longest = 1000.0 / p[Params.CADENCE_MIN]
        val pairs = recent.zipWithNext { a, b -> (b - a).toDouble() }.count { it in shortest..longest }
        if (pairs < p[Params.IRREGULAR_PAIRS].toInt()) return null
        return IrregularSteps(recent.first(), recent.size, pairs, window / 1000.0)
    }

    /**
     * Times of steps since [fromMs] that have a neighbouring step at a step-like interval (cadence
     * between CADENCE_MIN and CADENCE_MAX), also when the rhythm is irregular. Single peaks and slow
     * swinging, e.g. hanging in a tree, do not count.
     */
    fun stepTimes(fromMs: Long): List<Long> {
        val shortest = 1000.0 / p[Params.CADENCE_MAX]
        val longest = 1000.0 / p[Params.CADENCE_MIN]
        val all = steps.toList()
        return all.indices.filter { i ->
            all[i] >= fromMs && (
                (i > 0 && (all[i] - all[i - 1]).toDouble() in shortest..longest) ||
                    (i < all.lastIndex && (all[i + 1] - all[i]).toDouble() in shortest..longest))
        }.map { all[it] }
    }

    /** All impact peaks in the period [fromMs, toMs]. */
    fun impacts(fromMs: Long, toMs: Long): List<Impact> = impacts.filter { it.tMs in fromMs..toMs }

    /** Highest impact peak in the period [fromMs, toMs]. */
    fun maxImpact(fromMs: Long, toMs: Long): Impact? =
        impacts.filter { it.tMs in fromMs..toMs }.maxByOrNull { it.g }

    private companion object {
        const val GRAVITY_TAU_S = 2.0
        const val IMPACT_MERGE_MS = 1_000L
        const val IMPACT_MEMORY_MS = 120_000L
        const val ROTATION_TAU_S = 0.5
        const val ROTATION_MEMORY_MS = 600_000L
    }
}
