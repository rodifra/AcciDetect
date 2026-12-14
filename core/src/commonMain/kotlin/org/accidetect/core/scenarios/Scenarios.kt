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
    val motion: MotionAnalyzer,
    val vario: VarioEstimator,
    val params: ParameterSet,
    val sensors: Set<SensorKind>,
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
        val deltaS = (ctx.flightEndMs - impact.tMs) / 1000.0
        val timing = if (deltaS >= 0) "${fmt(deltaS)} s before the end of flight" else "${fmt(-deltaS)} s after the end of flight"
        return Evidence(
            Reason("E1", "Impact peak ${fmt(impact.g)} g (threshold ${fmt(threshold)} g), $timing", Effect.BEGRUENDET),
            Suspicion.HOCH,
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
internal val flightEndModules: List<FlightEndModule> = listOf(ModuleE1, ModuleM1)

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
