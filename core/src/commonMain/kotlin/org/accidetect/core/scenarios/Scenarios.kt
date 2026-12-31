/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.scenarios

import org.accidetect.core.capabilities.ModuleCatalog
import org.accidetect.core.capabilities.ModuleInfo
import org.accidetect.core.flight.VarioEstimator
import org.accidetect.core.model.Effect
import org.accidetect.core.model.Reason
import org.accidetect.core.model.SensorKind
import org.accidetect.core.model.Suspicion
import org.accidetect.core.motion.MotionAnalyzer
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.params.Params
import org.accidetect.core.util.fmt

/** Everything a module may evaluate at the end of flight. */
internal class FlightEndContext(
    val nowMs: Long,
    val flightEndMs: Long,
    /** Start of the flight that just ended, if a launch was detected. */
    val takeoffMs: Long?,
    val motion: MotionAnalyzer,
    val vario: VarioEstimator,
    val params: ParameterSet,
    val sensors: Set<SensorKind>,
    /** Highest GNSS ground speed in the period [from, to] in m/s, null without GNSS data there. */
    val maxGroundSpeed: (fromMs: Long, toMs: Long) -> Double? = { _, _ -> null },
    /** Mean vertical speed (best available source) in the period [from, to] in m/s, null with too few values. */
    val meanVerticalSpeed: (fromMs: Long, toMs: Long) -> Double? = { _, _ -> null },
)

/** Result of a module: reason with effect; for scenarios also the base level. */
internal data class Evidence(val reason: Reason, val level: Suspicion? = null)

/**
 * A module evaluated at the end of flight. It only runs if all data sources from [info].requires
 * are available; otherwise a note appears in the reasons.
 */
internal interface FlightEndModule {
    val info: ModuleInfo
    fun evaluate(ctx: FlightEndContext): Evidence?
}

private fun info(id: String) = requireNotNull(ModuleCatalog.byId(id)) { "Module $id is missing from the catalogue" }

/** E1 – hard impact (scenario). */
internal object ModuleE1 : FlightEndModule {
    override val info = info("E1")
    override fun evaluate(ctx: FlightEndContext): Evidence? {
        val threshold = ctx.params[Params.IMPACT_G]
        val from = ctx.flightEndMs - ctx.params.ms(Params.IMPACT_WINDOW_BEFORE)
        val impact = ctx.motion.maxImpact(from, ctx.nowMs) ?: return null
        if (impact.g < threshold) return null
        val deltaS = (ctx.flightEndMs - impact.tMs) / 1000.0
        val timing = if (deltaS >= 0) "${fmt(deltaS)} s before the end of flight" else "${fmt(-deltaS)} s after the end of flight"
        return Evidence(
            Reason("E1", "Impact peak ${fmt(impact.g)} g (threshold ${fmt(threshold)} g), $timing", Effect.BEGRUENDET),
            Suspicion.HOCH,
        )
    }
}

/**
 * F1 – spiral, autorotation or twist that is not recovered (scenario, needs gyroscope).
 *
 * Without terrain model: a rotation counts if the flight ends less than [Params.F1_RECOVERY] after it.
 * With barometer: also a rotation that reached below [Params.F1_MIN_HEIGHT] above the landing point.
 * Deliberate ground spirals close to the terrain can trigger false alarms.
 *
 * Only rotations that start before or at the touchdown count (the end of flight is the start of the
 * standstill), and only rotations that go mostly in one direction ([Params.F1_COHERENCE]): spirals and
 * SAT-like configurations. Pilots often get out of the harness before the landing; the cockpit then
 * tips forward and swings or flaps back and forth, already in flight and while running out. That
 * must not count.
 */
internal object ModuleF1 : FlightEndModule {
    override val info = info("F1")
    private const val GROUND_SPIRAL_NOTE = " – deliberate ground spirals can trigger this"

    override fun evaluate(ctx: FlightEndContext): Evidence? {
        val episodes = ctx.motion.rotations(ctx.nowMs).filter {
            it.startMs >= (ctx.takeoffMs ?: Long.MIN_VALUE) && it.startMs <= ctx.flightEndMs &&
                it.coherence >= ctx.params[Params.F1_COHERENCE]
        }
        if (episodes.isEmpty()) return null
        val recovery = ctx.params.ms(Params.F1_RECOVERY)
        val unrecovered = episodes.filter { (it.endMs ?: ctx.nowMs) >= ctx.flightEndMs - recovery }.maxByOrNull { it.maxRateDegS }
        if (unrecovered != null) {
            val gapS = (ctx.flightEndMs - (unrecovered.endMs ?: ctx.nowMs)).coerceAtLeast(0) / 1000.0
            return Evidence(Reason("F1",
                "${describe(unrecovered, ctx)} not recovered: flight ended ${fmt(gapS)} s later " +
                    "(at least ${fmt(recovery / 1000.0)} s of normal flight expected)$GROUND_SPIRAL_NOTE", Effect.BEGRUENDET),
                Suspicion.HOCH)
        }
        if (SensorKind.BAROMETER !in ctx.sensors) return null
        val landing = ctx.vario.baroAltitudeAt(ctx.flightEndMs) ?: return null
        val window = ctx.params.ms(Params.F1_LOW_WINDOW)
        val minHeight = ctx.params[Params.F1_MIN_HEIGHT]
        for (e in episodes.filter { (it.endMs ?: ctx.nowMs) >= ctx.flightEndMs - window }) {
            val lowest = ctx.vario.minBaroAltitude(e.startMs, e.endMs ?: ctx.nowMs) ?: continue
            val height = lowest - landing
            if (height < minHeight) {
                return Evidence(Reason("F1",
                    "${describe(e, ctx)} down to ${fmt(height)} m above the landing point " +
                        "(barometer, threshold ${fmt(minHeight)} m)$GROUND_SPIRAL_NOTE", Effect.BEGRUENDET),
                    Suspicion.HOCH)
            }
        }
        return null
    }

    private fun describe(r: MotionAnalyzer.Rotation, ctx: FlightEndContext): String {
        val seconds = fmt(((r.endMs ?: ctx.nowMs) - r.startMs) / 1000.0)
        return if (r.meanLoadG >= ctx.params[Params.F1_LOAD]) {
            "Spiral (${fmt(r.maxRateDegS)} °/s, ${fmt(r.meanLoadG)} g, $seconds s)"
        } else {
            "Uncontrolled rotation, e.g. autorotation or twist (${fmt(r.maxRateDegS)} °/s at only ${fmt(r.meanLoadG)} g, $seconds s)"
        }
    }
}

/**
 * E6 – tumble or fall on the ground at the landing (scenario): an impact peak while the pilot was
 * still moving fast, e.g. a tumble, being pulled over by the wing or a fall against a rock. No
 * minimum rotation: a fall can also happen without rotating.
 */
internal object ModuleE6 : FlightEndModule {
    override val info = info("E6")
    override fun evaluate(ctx: FlightEndContext): Evidence? {
        val threshold = ctx.params[Params.E6_IMPACT_G]
        val minSpeed = ctx.params[Params.E6_SPEED]
        val window = ctx.params.ms(Params.E6_SPEED_WINDOW)
        val from = ctx.flightEndMs - ctx.params.ms(Params.IMPACT_WINDOW_BEFORE)
        val hit = ctx.motion.impacts(from, ctx.nowMs)
            .filter { it.g >= threshold }
            .mapNotNull { impact -> ctx.maxGroundSpeed(impact.tMs - window, impact.tMs)?.let { impact to it } }
            .filter { it.second >= minSpeed }
            .maxByOrNull { it.first.g } ?: return null
        val (impact, speed) = hit
        val deltaS = (ctx.flightEndMs - impact.tMs) / 1000.0
        val timing = if (deltaS >= 0) "${fmt(deltaS)} s before the end of flight" else "${fmt(-deltaS)} s after the end of flight"
        return Evidence(Reason("E6",
            "Impact peak ${fmt(impact.g)} g (threshold ${fmt(threshold)} g) at ${fmt(speed)} m/s ground speed " +
                "(threshold ${fmt(minSpeed)} m/s), $timing – tumble or fall at the landing", Effect.BEGRUENDET),
            Suspicion.HOCH)
    }
}

/** E5 – launch accident: a short flight that ends with an impact (scenario). */
internal object ModuleE5 : FlightEndModule {
    override val info = info("E5")
    override fun evaluate(ctx: FlightEndContext): Evidence? {
        val takeoff = ctx.takeoffMs ?: return null
        val duration = ctx.flightEndMs - takeoff
        val maxFlight = ctx.params.ms(Params.E5_MAX_FLIGHT)
        if (duration > maxFlight) return null
        val threshold = ctx.params[Params.E5_IMPACT_G]
        val impact = ctx.motion.maxImpact(takeoff, ctx.nowMs) ?: return null
        if (impact.g < threshold) return null
        return Evidence(Reason("E5",
            "Short flight of ${fmt(duration / 1000.0)} s (at most ${fmt(maxFlight / 1000.0)} s) with impact peak " +
                "${fmt(impact.g)} g (threshold ${fmt(threshold)} g)", Effect.BEGRUENDET),
            Suspicion.HOCH)
    }
}

/** E5 – reason for an impact after a take-off run without a detected flight. */
internal fun reasonE5Launch(impact: MotionAnalyzer.Impact, threshold: Double, runEndMs: Long): Reason =
    Reason("E5", "Take-off run, then impact peak ${fmt(impact.g)} g (threshold ${fmt(threshold)} g) " +
        "${fmt(((impact.tMs - runEndMs).coerceAtLeast(0)) / 1000.0)} s after the last running steps, no flight detected",
        Effect.BEGRUENDET)

/** E7 – strong sink before the end of flight (scenario, GNSS is enough). */
internal object ModuleE7 : FlightEndModule {
    override val info = info("E7")
    override fun evaluate(ctx: FlightEndContext): Evidence? {
        val window = ctx.params.ms(Params.E7_WINDOW)
        val sink = -(ctx.meanVerticalSpeed(ctx.flightEndMs - window, ctx.flightEndMs) ?: return null)
        val threshold = ctx.params[Params.E7_SINK]
        if (sink < threshold) return null
        return Evidence(
            Reason("E7", "Mean descent ${fmt(sink)} m/s in the last ${fmt(window / 1000.0)} s before the end of flight " +
                "(threshold ${fmt(threshold)} m/s)", Effect.BEGRUENDET),
            Suspicion.ERHOEHT,
        )
    }
}

/** M1 – touchdown behaviour (amplifier or attenuator, needs barometer). */
internal object ModuleM1 : FlightEndModule {
    override val info = info("M1")
    override fun evaluate(ctx: FlightEndContext): Evidence? {
        val window = ctx.params.ms(Params.TOUCHDOWN_WINDOW)
        val mean = ctx.vario.meanBaroVerticalSpeed(ctx.flightEndMs - window, ctx.flightEndMs - 500) ?: return null
        val sink = -mean
        val hard = ctx.params[Params.TOUCHDOWN_HARD]
        val soft = ctx.params[Params.TOUCHDOWN_SOFT]
        return when {
            sink >= hard -> Evidence(Reason("M1",
                "Touchdown with ${fmt(sink)} m/s descent (threshold ${fmt(hard)} m/s) – no flare detected", Effect.VERSTAERKT))
            sink <= soft -> Evidence(Reason("M1",
                "Gentle touchdown with ${fmt(sink)} m/s descent (below ${fmt(soft)} m/s)", Effect.ABGESCHWAECHT))
            else -> null
        }
    }
}

/** All modules evaluated at the end of flight. New modules are added here. */
internal val flightEndModules: List<FlightEndModule> = listOf(ModuleE1, ModuleE5, ModuleE6, ModuleE7, ModuleF1, ModuleM1)

/**
 * Evaluates all modules and combines them:
 * base level = highest level of the scenarios (otherwise KEINE/none); each amplifier raises it by
 * one level, each attenuator lowers it by one. A scenario with HOCH (high) is lowered at most to
 * ERHOEHT (elevated) (principle: better one check-back too many).
 */
internal class FlightEndAssessment(val base: Suspicion, val final: Suspicion, val reasons: List<Reason>)

internal fun assessFlightEnd(ctx: FlightEndContext): FlightEndAssessment {
    val reasons = mutableListOf<Reason>()
    val evidence = mutableListOf<Evidence>()
    for (module in flightEndModules) {
        val missing = module.info.requires - ctx.sensors
        if (missing.isNotEmpty()) {
            reasons += Reason(module.info.id,
                "${module.info.name} not evaluated – missing: ${missing.joinToString { it.label }}", Effect.HINWEIS)
            continue
        }
        module.evaluate(ctx)?.let { evidence += it }
    }
    val base = evidence.mapNotNull { it.level }.maxOrNull() ?: Suspicion.KEINE
    val shift = evidence.count { it.reason.effect == Effect.VERSTAERKT } -
        evidence.count { it.reason.effect == Effect.ABGESCHWAECHT }
    val levels = Suspicion.entries
    var index = (base.ordinal + shift).coerceIn(0, levels.lastIndex)
    if (base == Suspicion.HOCH) index = maxOf(index, Suspicion.ERHOEHT.ordinal)
    return FlightEndAssessment(base, levels[index], evidence.map { it.reason } + reasons)
}

/** N1 – reason at the time of the check-back. */
internal fun reasonN1(flightEndMs: Long, nowMs: Long): Reason =
    Reason("N1", "No locomotion (walking, running, flying) for ${fmt((nowMs - flightEndMs) / 60_000.0)} min after the end of flight")
