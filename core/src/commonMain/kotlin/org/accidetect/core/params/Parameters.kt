/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.params

import org.accidetect.core.util.fmt
import kotlin.math.roundToLong

/** An adjustable parameter with default value, unit and description. */
class Param internal constructor(
    val key: String,
    val default: Double,
    val unit: String,
    val description: String,
)

/**
 * All parameters of the core. The keys are German identifiers and part of the file format.
 *
 * WARNING: the default values are first assumptions and NOT yet validated with flight data.
 */
object Params {
    private val list = mutableListOf<Param>()

    private fun p(key: String, default: Double, unit: String, description: String): Param =
        Param(key, default, unit, description).also { list += it }

    // --- Flight phase -------------------------------------------------------------------------
    val TAKEOFF_SPEED = p("flug.start.geschwindigkeit", 5.0, "m/s",
        "Ground speed from which movement counts as a possible flight")
    val TAKEOFF_VERTICAL = p("flug.start.vertikal", 1.5, "m/s",
        "Absolute vertical speed from which movement counts as a possible flight")
    val TAKEOFF_VERTICAL_COARSE = p("flug.start.vertikal_grob", 3.0, "m/s",
        "Like flug.start.vertikal, when the vertical speed is only a rough estimate from GNSS altitude")
    val TAKEOFF_CONFIRM = p("flug.start.dauer", 10.0, "s",
        "How long the flight movement must last before a launch is detected")
    val END_SPEED = p("flug.ende.geschwindigkeit", 2.0, "m/s",
        "Below this ground speed the device counts as stationary")
    val END_VERTICAL = p("flug.ende.vertikal", 0.7, "m/s",
        "Below this absolute vertical speed the device counts as stationary")
    val END_VERTICAL_COARSE = p("flug.ende.vertikal_grob", 2.0, "m/s",
        "Like flug.ende.vertikal, when the vertical speed is only a rough estimate from GNSS altitude")
    val END_CONFIRM = p("flug.ende.dauer", 15.0, "s",
        "How long the standstill must last before an end of flight is detected")

    // --- E1 Hard impact ----------------------------------------------------------------------
    val IMPACT_G = p("e1.aufprall.schwelle", 6.0, "g",
        "Acceleration peak from which an impact is counted")
    val IMPACT_WINDOW_BEFORE = p("e1.aufprall.fenster_vorher", 10.0, "s",
        "How long before the end of flight an impact peak is taken into account")

    // --- M1 Touchdown behaviour (needs barometer) ------------------------------------------
    val TOUCHDOWN_WINDOW = p("m1.fenster", 4.0, "s",
        "Period before the end of flight in which the descent at touchdown is measured")
    val TOUCHDOWN_HARD = p("m1.sinken.hart", 2.5, "m/s",
        "Descent at touchdown from which no flare is assumed (amplifier)")
    val TOUCHDOWN_SOFT = p("m1.sinken.sanft", 0.8, "m/s",
        "Descent at touchdown below which a gentle touchdown is assumed (attenuator)")

    // --- F1 Spiral, autorotation, twist (needs gyroscope) ---------------------------------
    val F1_TURN_RATE = p("f1.drehrate", 90.0, "°/s",
        "Turn rate from which a rotation episode (spiral, autorotation, twist) begins")
    val F1_MIN_DURATION = p("f1.dauer.min", 3.0, "s",
        "Minimum duration of a rotation episode")
    val F1_LOAD = p("f1.lastvielfaches", 2.0, "g",
        "Mean load factor from which a rotation counts as a spiral; below it as an uncontrolled rotation")
    val F1_COHERENCE = p("f1.gleichrichtung", 0.7, "",
        "Share of the rotation that must go in one direction (1 = always the same axis and sense). A swinging " +
            "or flapping cockpit, e.g. after unzipping the harness before landing, stays far below")
    val F1_RECOVERY = p("f1.ausleitung", 15.0, "s",
        "Normal flight needed between the end of a rotation and the end of flight; less means not recovered")
    val F1_MIN_HEIGHT = p("f1.hoehe.min", 15.0, "m",
        "With barometer: a rotation reaching below this height above the landing point counts as unintended")
    val F1_LOW_WINDOW = p("f1.hoehe.fenster", 60.0, "s",
        "With barometer: how long before the end of flight a rotation is compared with the landing altitude")

    // --- E5 Launch accident ----------------------------------------------------------------
    val E5_IMPACT_G = p("e5.aufprall.schwelle", 4.0, "g",
        "Acceleration peak from which an impact during or shortly after the launch counts")
    val E5_RUN_STEPS = p("e5.anlauf.schritte", 5.0, "",
        "Steps at running cadence within the step window that count as a take-off run")
    val E5_WINDOW = p("e5.fenster", 20.0, "s",
        "How long after the take-off run an impact counts as a launch accident")
    val E5_MAX_FLIGHT = p("e5.flugdauer.max", 60.0, "s",
        "Flights up to this duration that end with an impact count as a launch accident")

    // --- E6 Tumble or fall on the ground ----------------------------------------------------
    val E6_IMPACT_G = p("e6.aufprall.schwelle", 4.0, "g",
        "Acceleration peak at the landing that counts as a tumble or fall if the pilot was still fast")
    val E6_SPEED = p("e6.geschwindigkeit", 3.0, "m/s",
        "Ground speed shortly before the impact from which it counts as a tumble or fall")
    val E6_SPEED_WINDOW = p("e6.geschwindigkeit.fenster", 3.0, "s",
        "Period before the impact in which the ground speed is checked")

    // --- E7 Strong sink before the end of flight (GNSS) -------------------------------------
    val E7_SINK = p("e7.sinken", 4.0, "m/s",
        "Mean descent just before the end of flight from which it counts as a strong sink (reserve, spiral, collapse)")
    val E7_WINDOW = p("e7.fenster", 10.0, "s",
        "Period before the end of flight over which the descent is averaged")

    // --- All-clear by walking or running ---------------------------------------------------
    val STEP_PEAK = p("gehen.schritt.spitze", 2.0, "m/s²",
        "Minimum height of an acceleration peak (without gravity) that counts as a step")
    val STEP_MIN_INTERVAL = p("gehen.schritt.mindestabstand", 0.25, "s",
        "Minimum interval between two steps")
    val STEP_WINDOW = p("gehen.fenster", 8.0, "s",
        "Time window in which steps are counted")
    val STEP_MIN_COUNT = p("gehen.schritte.minimum", 8.0, "",
        "Number of steps needed in the time window for an all-clear")
    val CADENCE_MIN = p("gehen.frequenz.min", 1.2, "Hz",
        "Lowest step frequency (below that e.g. swinging in a tree)")
    val CADENCE_MAX = p("gehen.frequenz.max", 4.0, "Hz",
        "Highest step frequency")
    val CADENCE_RUN = p("gehen.frequenz.rennen", 2.5, "Hz",
        "From this step frequency the movement counts as running")
    val IRREGULAR_WINDOW = p("gehen.unregelmaessig.fenster", 30.0, "s",
        "Window for irregular steps after the end of flight (gathering the wing, taking off the harness)")
    val IRREGULAR_PAIRS = p("gehen.unregelmaessig.paare", 10.0, "",
        "Pairs of consecutive steps with a step-like interval (cadence between min and max) needed in that window")
    val STEP_IRREGULARITY = p("gehen.unregelmaessigkeit.max", 0.35, "",
        "Largest allowed spread of step intervals (coefficient of variation)")

    // --- Provisional all-clear by steps at the landing ---------------------------------------
    val LANDING_STEPS = p("entwarnung.landung.schritte", 4.0, "",
        "Steps from shortly before the end of flight on that count as a provisional all-clear")
    val LANDING_STEP_WINDOW = p("entwarnung.landung.fenster", 10.0, "s",
        "How long before the end of flight steps count (run-out after the touchdown)")
    val IDLE_TIMEOUT = p("entwarnung.vorlaeufig.ruhe", 60.0, "s",
        "After a provisional all-clear: check-back when no step was detected for this long")

    // --- All-clear by walking away (base version: GNSS without motion sensor) ---------------
    val MOVE_AWAY_DISTANCE = p("entwarnung.weggehen.distanz", 40.0, "m",
        "Without motion sensor: distance from the landing point that counts as walking away")
    val MOVE_AWAY_ACCURACY = p("entwarnung.weggehen.genauigkeit", 20.0, "m",
        "Only GNSS positions with at least this accuracy count for walking away")

    // --- Escalation ------------------------------------------------------------------------
    // 90 s: after a perfectly soft speed landing (30 Dec 2026) the check-back came after 20 s, while the
    // pilot was still standing, taking off the harness and switching off devices. Steps need more time.
    val WAIT_SUSPECTED = p("eskalation.wartezeit.verdacht", 90.0, "s",
        "Waiting time after the end of flight until the check-back when there is a suspicion")
    val WAIT_ELEVATED = p("eskalation.wartezeit.erhoeht", 120.0, "s",
        "Waiting time after the end of flight until the check-back at elevated suspicion")
    val N1_TIMEOUT = p("n1.keine_fortbewegung", 300.0, "s",
        "Waiting time after an unremarkable end of flight until the check-back (scenario N1)")
    val N1_RELAXED = p("n1.keine_fortbewegung.niedrig", 600.0, "s",
        "Waiting time after the end of flight until the check-back when attenuators prevail")
    val ASK_COUNTDOWN = p("eskalation.countdown", 60.0, "s",
        "Duration of the check-back until the alarm to the contacts")
    val SIREN_BEFORE_END = p("eskalation.sirene", 20.0, "s",
        "How long before the countdown expires the siren sounds at full volume")
    val CONTACT_TIMEOUT = p("eskalation.kontakt.frist", 180.0, "s",
        "How long the core waits per contact for a confirmation")

    val all: List<Param> get() = list.toList()
}

/**
 * Concrete parameter values: defaults plus overrides.
 *
 * The file format is deliberately simple and human-readable:
 * ```
 * # comment
 * e1.aufprall.schwelle = 5.5
 * ```
 */
class ParameterSet(overrides: Map<String, Double> = emptyMap()) {
    private val values: Map<String, Double>

    init {
        val known = Params.all.map { it.key }.toSet()
        val unknown = overrides.keys - known
        require(unknown.isEmpty()) { "Unknown parameters: ${unknown.joinToString()}" }
        values = overrides.toMap()
    }

    operator fun get(param: Param): Double = values[param.key] ?: param.default

    internal fun ms(param: Param): Long = (get(param) * 1000.0).roundToLong()

    /** All parameters with current value, unit and description, in the file format. */
    fun describe(): String = Params.all.joinToString("\n") { p ->
        val marker = if (values.containsKey(p.key)) "  # (changed)" else ""
        "# ${p.description}\n${p.key} = ${fmt(get(p), 2)}${if (p.unit.isNotEmpty()) "   # ${p.unit}" else ""}$marker\n"
    }

    companion object {
        fun parse(text: String): ParameterSet {
            val map = mutableMapOf<String, Double>()
            text.lineSequence().forEachIndexed { index, raw ->
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) return@forEachIndexed
                val parts = line.split('=', limit = 2)
                require(parts.size == 2) { "Line ${index + 1}: expected 'key = value'" }
                val valueText = parts[1].trim()
                val value = valueText.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Line ${index + 1}: '$valueText' is not a number")
                map[parts[0].trim()] = value
            }
            return ParameterSet(map)
        }
    }
}
