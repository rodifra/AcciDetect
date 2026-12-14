/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.params

import org.accidetect.core.util.fmt
import kotlin.math.roundToLong

/** Ein einstellbarer Parameter mit Standardwert, Einheit und Beschreibung. */
class Param internal constructor(
    val key: String,
    val default: Double,
    val unit: String,
    val description: String,
)

/**
 * Alle Parameter des Kerns.
 *
 * ACHTUNG: Die Standardwerte sind erste Annahmen und noch NICHT mit Flugdaten validiert.
 */
object Params {
    private val list = mutableListOf<Param>()

    private fun p(key: String, default: Double, unit: String, description: String): Param =
        Param(key, default, unit, description).also { list += it }

    // --- Flugphase -------------------------------------------------------------------------
    val TAKEOFF_SPEED = p("flug.start.geschwindigkeit", 5.0, "m/s",
        "Geschwindigkeit über Grund, ab der Bewegung als möglicher Flug gilt")
    val TAKEOFF_VERTICAL = p("flug.start.vertikal", 1.5, "m/s",
        "Betrag der Vertikalgeschwindigkeit, ab der Bewegung als möglicher Flug gilt")
    val TAKEOFF_VERTICAL_COARSE = p("flug.start.vertikal_grob", 3.0, "m/s",
        "Wie flug.start.vertikal, wenn die Vertikalgeschwindigkeit nur grob aus der GNSS-Höhe stammt")
    val TAKEOFF_CONFIRM = p("flug.start.dauer", 10.0, "s",
        "So lange muss die Flugbewegung anhalten, bis ein Start erkannt wird")
    val END_SPEED = p("flug.ende.geschwindigkeit", 2.0, "m/s",
        "Unter dieser Geschwindigkeit über Grund gilt das Gerät als stillstehend")
    val END_VERTICAL = p("flug.ende.vertikal", 0.7, "m/s",
        "Unter diesem Betrag der Vertikalgeschwindigkeit gilt das Gerät als stillstehend")
    val END_VERTICAL_COARSE = p("flug.ende.vertikal_grob", 2.0, "m/s",
        "Wie flug.ende.vertikal, wenn die Vertikalgeschwindigkeit nur grob aus der GNSS-Höhe stammt")
    val END_CONFIRM = p("flug.ende.dauer", 15.0, "s",
        "So lange muss der Stillstand anhalten, bis ein Flugende erkannt wird")

    // --- E1 Harter Aufprall ----------------------------------------------------------------
    val IMPACT_G = p("e1.aufprall.schwelle", 6.0, "g",
        "Beschleunigungsspitze, ab der ein Aufprall gezählt wird")
    val IMPACT_WINDOW_BEFORE = p("e1.aufprall.fenster_vorher", 10.0, "s",
        "So lange vor dem Flugende wird eine Aufprallspitze berücksichtigt")

    // --- M1 Aufsetzverhalten (braucht Barometer) -------------------------------------------
    val TOUCHDOWN_WINDOW = p("m1.fenster", 4.0, "s",
        "Zeitraum vor dem Flugende, in dem das Sinken beim Aufsetzen gemessen wird")
    val TOUCHDOWN_HARD = p("m1.sinken.hart", 2.5, "m/s",
        "Sinken beim Aufsetzen, ab dem kein Flare angenommen wird (Verstärker)")
    val TOUCHDOWN_SOFT = p("m1.sinken.sanft", 0.8, "m/s",
        "Sinken beim Aufsetzen, unter dem ein sanftes Aufsetzen angenommen wird (Abschwächer)")

    // --- Entwarnung durch Gehen oder Rennen ------------------------------------------------
    val STEP_PEAK = p("gehen.schritt.spitze", 2.0, "m/s²",
        "Mindesthöhe einer Beschleunigungsspitze (ohne Schwerkraft), die als Schritt zählt")
    val STEP_MIN_INTERVAL = p("gehen.schritt.mindestabstand", 0.25, "s",
        "Mindestabstand zwischen zwei Schritten")
    val STEP_WINDOW = p("gehen.fenster", 8.0, "s",
        "Zeitfenster, in dem die Schritte gezählt werden")
    val STEP_MIN_COUNT = p("gehen.schritte.minimum", 8.0, "",
        "So viele Schritte braucht es im Zeitfenster für eine Entwarnung")
    val CADENCE_MIN = p("gehen.frequenz.min", 1.2, "Hz",
        "Tiefste Schrittfrequenz (darunter z. B. Pendeln im Baum)")
    val CADENCE_MAX = p("gehen.frequenz.max", 4.0, "Hz",
        "Höchste Schrittfrequenz")
    val CADENCE_RUN = p("gehen.frequenz.rennen", 2.5, "Hz",
        "Ab dieser Schrittfrequenz gilt die Bewegung als Rennen")
    val STEP_IRREGULARITY = p("gehen.unregelmaessigkeit.max", 0.35, "",
        "Grösste erlaubte Streuung der Schrittabstände (Variationskoeffizient)")

    // --- Eskalation ------------------------------------------------------------------------
    val WAIT_SUSPECTED = p("eskalation.wartezeit.verdacht", 20.0, "s",
        "Wartezeit nach dem Flugende bis zur Rückfrage, wenn ein Verdacht besteht")
    val WAIT_ELEVATED = p("eskalation.wartezeit.erhoeht", 120.0, "s",
        "Wartezeit nach dem Flugende bis zur Rückfrage bei erhöhtem Verdacht")
    val N1_TIMEOUT = p("n1.keine_fortbewegung", 300.0, "s",
        "Wartezeit nach einem unauffälligen Flugende bis zur Rückfrage (Szenario N1)")
    val N1_RELAXED = p("n1.keine_fortbewegung.niedrig", 600.0, "s",
        "Wartezeit nach dem Flugende bis zur Rückfrage, wenn Abschwächer überwiegen")
    val ASK_COUNTDOWN = p("eskalation.countdown", 60.0, "s",
        "Dauer der Rückfrage bis zum Alarm an die Kontakte")
    val SIREN_BEFORE_END = p("eskalation.sirene", 20.0, "s",
        "So lange vor Ablauf des Countdowns ertönt die Sirene mit voller Lautstärke")
    val CONTACT_TIMEOUT = p("eskalation.kontakt.frist", 180.0, "s",
        "So lange wartet der Kern pro Kontakt auf eine Bestätigung")

    val all: List<Param> get() = list.toList()
}

/**
 * Konkrete Parameterwerte: Standardwerte plus Abweichungen.
 *
 * Das Dateiformat ist bewusst einfach und für Menschen lesbar:
 * ```
 * # Kommentar
 * e1.aufprall.schwelle = 5.5
 * ```
 */
class ParameterSet(overrides: Map<String, Double> = emptyMap()) {
    private val values: Map<String, Double>

    init {
        val known = Params.all.map { it.key }.toSet()
        val unknown = overrides.keys - known
        require(unknown.isEmpty()) { "Unbekannte Parameter: ${unknown.joinToString()}" }
        values = overrides.toMap()
    }

    operator fun get(param: Param): Double = values[param.key] ?: param.default

    internal fun ms(param: Param): Long = (get(param) * 1000.0).roundToLong()

    /** Alle Parameter mit aktuellem Wert, Einheit und Beschreibung, im Dateiformat. */
    fun describe(): String = Params.all.joinToString("\n") { p ->
        val marker = if (values.containsKey(p.key)) "  # (angepasst)" else ""
        "# ${p.description}\n${p.key} = ${fmt(get(p), 2)}${if (p.unit.isNotEmpty()) "   # ${p.unit}" else ""}$marker\n"
    }

    companion object {
        fun parse(text: String): ParameterSet {
            val map = mutableMapOf<String, Double>()
            text.lineSequence().forEachIndexed { index, raw ->
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) return@forEachIndexed
                val parts = line.split('=', limit = 2)
                require(parts.size == 2) { "Zeile ${index + 1}: erwartet 'schluessel = wert'" }
                val valueText = parts[1].trim()
                val value = valueText.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Zeile ${index + 1}: '$valueText' ist keine Zahl")
                map[parts[0].trim()] = value
            }
            return ParameterSet(map)
        }
    }
}
