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

/** Alles, was ein Baustein beim Flugende auswerten darf. */
internal class FlightEndContext(
    val nowMs: Long,
    val flightEndMs: Long,
    val motion: MotionAnalyzer,
    val vario: VarioEstimator,
    val params: ParameterSet,
    val sensors: Set<SensorKind>,
)

/** Ergebnis eines Bausteins: Begründung samt Wirkung; bei Szenarien zusätzlich die Grundstufe. */
internal data class Evidence(val reason: Reason, val level: Suspicion? = null)

/**
 * Ein Baustein, der beim Flugende ausgewertet wird. Er läuft nur, wenn alle Datenquellen aus
 * [info].requires verfügbar sind; sonst erscheint ein Hinweis in der Begründung.
 */
internal interface FlightEndModule {
    val info: ModuleInfo
    fun evaluate(ctx: FlightEndContext): Evidence?
}

private fun info(id: String) = requireNotNull(ModuleCatalog.byId(id)) { "Modul $id fehlt im Katalog" }

/** E1 – Harter Aufprall (Szenario). */
internal object ModuleE1 : FlightEndModule {
    override val info = info("E1")
    override fun evaluate(ctx: FlightEndContext): Evidence? {
        val threshold = ctx.params[Params.IMPACT_G]
        val from = ctx.flightEndMs - ctx.params.ms(Params.IMPACT_WINDOW_BEFORE)
        val impact = ctx.motion.maxImpact(from, ctx.nowMs) ?: return null
        val deltaS = (ctx.flightEndMs - impact.tMs) / 1000.0
        val timing = if (deltaS >= 0) "${fmt(deltaS)} s vor dem Flugende" else "${fmt(-deltaS)} s nach dem Flugende"
        return Evidence(
            Reason("E1", "Aufprallspitze ${fmt(impact.g)} g (Schwelle ${fmt(threshold)} g), $timing", Effect.BEGRUENDET),
            Suspicion.HOCH,
        )
    }
}

/** M1 – Aufsetzverhalten (Verstärker bzw. Abschwächer, braucht Barometer). */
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
                "Aufsetzen mit ${fmt(sink)} m/s Sinken (Schwelle ${fmt(hard)} m/s) – kein Flare erkennbar", Effect.VERSTAERKT))
            sink <= soft -> Evidence(Reason("M1",
                "Sanftes Aufsetzen mit ${fmt(sink)} m/s Sinken (unter ${fmt(soft)} m/s)", Effect.ABGESCHWAECHT))
            else -> null
        }
    }
}

/** Alle beim Flugende ausgewerteten Bausteine. Neue Bausteine werden hier ergänzt. */
internal val flightEndModules: List<FlightEndModule> = listOf(ModuleE1, ModuleM1)

/**
 * Wertet alle Bausteine aus und kombiniert sie:
 * Grundstufe = höchste Stufe der Szenarien (sonst KEINE); jeder Verstärker hebt um eine Stufe,
 * jeder Abschwächer senkt um eine Stufe. Ein Szenario mit HOCH wird höchstens auf ERHOEHT
 * gesenkt (Grundsatz: lieber eine Rückfrage zu viel).
 */
internal class FlightEndAssessment(val base: Suspicion, val final: Suspicion, val reasons: List<Reason>)

internal fun assessFlightEnd(ctx: FlightEndContext): FlightEndAssessment {
    val reasons = mutableListOf<Reason>()
    val evidence = mutableListOf<Evidence>()
    for (module in flightEndModules) {
        val missing = module.info.requires - ctx.sensors
        if (missing.isNotEmpty()) {
            reasons += Reason(module.info.id,
                "${module.info.name} nicht ausgewertet – fehlt: ${missing.joinToString { it.label }}", Effect.HINWEIS)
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

/** N1 – Begründung zum Zeitpunkt der Rückfrage. */
internal fun reasonN1(flightEndMs: Long, nowMs: Long): Reason =
    Reason("N1", "Seit ${fmt((nowMs - flightEndMs) / 60_000.0)} min nach dem Flugende keine Fortbewegung (Gehen, Rennen, Fliegen)")
