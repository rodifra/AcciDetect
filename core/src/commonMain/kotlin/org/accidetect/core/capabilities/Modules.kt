/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.capabilities

import org.accidetect.core.model.SensorKind
import org.accidetect.core.model.SensorKind.BAROMETER
import org.accidetect.core.model.SensorKind.BESCHLEUNIGUNG
import org.accidetect.core.model.SensorKind.GNSS
import org.accidetect.core.model.SensorKind.GYROSKOP
import org.accidetect.core.model.SensorKind.KARTEN
import org.accidetect.core.model.SensorKind.VERKEHR

enum class ModuleKind(val label: String) {
    GRUNDFUNKTION("Grundfunktion"),
    ENTWARNUNG("Entwarnung"),
    SZENARIO("Szenario"),
    VERSTAERKER("Verstärker"),
    ABSCHWAECHER("Abschwächer"),
    VERSTAERKER_ABSCHWAECHER("Verstärker/Abschwächer"),
}

/**
 * Ein Baustein der Erkennung. Jeder Baustein sagt selbst, welche Datenquellen er zwingend braucht
 * ([requires]) und welche ihn verbessern ([improvedBy], mit Erklärung). So lässt sich für jede
 * Sensorkombination ablesen, was das System kann und was nicht.
 */
data class ModuleInfo(
    val id: String,
    val name: String,
    val kind: ModuleKind,
    val implemented: Boolean,
    val requires: Set<SensorKind>,
    val improvedBy: Map<SensorKind, String>,
    val summary: String,
)

enum class Availability(val label: String) {
    AKTIV("aktiv"),
    EINGESCHRAENKT("eingeschränkt"),
    FEHLT_SENSOR("nicht verfügbar"),
    GEPLANT("geplant"),
}

data class ModuleStatus(
    val module: ModuleInfo,
    val availability: Availability,
    val missingRequired: Set<SensorKind>,
    val missingImprovements: List<String>,
)

/** Was das System mit den verfügbaren Datenquellen kann und was nicht. */
data class CapabilityReport(
    val sensors: Set<SensorKind>,
    val modules: List<ModuleStatus>,
) {
    val minimumMet: Boolean get() = sensors.containsAll(ModuleCatalog.MINIMUM)

    fun summary(): String = buildString {
        val missingMin = ModuleCatalog.MINIMUM - sensors
        if (missingMin.isEmpty()) {
            val extras = sensors - ModuleCatalog.MINIMUM
            append("Minimum erfüllt")
            if (extras.isNotEmpty()) append(" + ").append(extras.joinToString { it.label })
        } else {
            append("Unter dem Minimum – fehlt: ").append(missingMin.joinToString { it.label })
            append(" – die Erkennung ist nicht zuverlässig")
        }
        val active = modules.filter { it.availability == Availability.AKTIV || it.availability == Availability.EINGESCHRAENKT }
        val missing = modules.filter { it.availability == Availability.FEHLT_SENSOR }
        append(". Aktiv: ").append(active.joinToString { it.module.id }.ifEmpty { "keine" })
        if (missing.isNotEmpty()) append(". Fehlender Sensor für: ").append(missing.joinToString { it.module.id })
    }
}

/**
 * Katalog aller Bausteine gemäss Konzept (docs/02_Konzept.md, Abschnitte 4 und 11).
 * Neue Szenarien werden hier eingetragen und erscheinen automatisch in der Fähigkeitsübersicht.
 */
object ModuleCatalog {

    /** Absolutes Minimum: GNSS und Bewegungssensor (Beschleunigung und Gyroskop). */
    val MINIMUM: Set<SensorKind> = setOf(GNSS, BESCHLEUNIGUNG, GYROSKOP)

    /** Standard-Stufen für Übersichten: jede Stufe enthält die vorherige. */
    val TIERS: List<Pair<String, Set<SensorKind>>> = listOf(
        "Minimum" to MINIMUM,
        "+ Barometer" to MINIMUM + BAROMETER,
        "+ Karten" to MINIMUM + BAROMETER + KARTEN,
        "+ Verkehr" to MINIMUM + BAROMETER + KARTEN + VERKEHR,
    )

    private fun m(
        id: String, name: String, kind: ModuleKind, implemented: Boolean,
        requires: Set<SensorKind>, improvedBy: Map<SensorKind, String> = emptyMap(), summary: String,
    ) = ModuleInfo(id, name, kind, implemented, requires, improvedBy, summary)

    val all: List<ModuleInfo> = listOf(
        // Grundfunktionen
        m("P1", "Flugphase (Start, Flugende)", ModuleKind.GRUNDFUNKTION, true, setOf(GNSS),
            mapOf(
                BAROMETER to "genauere Vertikalgeschwindigkeit, sichereres Flugende",
                KARTEN to "Höhe über Grund: trennt Soaring im Stillstand vom Flugende",
            ),
            "Start und Flugende aus Geschwindigkeit und Vertikalgeschwindigkeit"),
        m("P2", "Vario", ModuleKind.GRUNDFUNKTION, true, setOf(GNSS),
            mapOf(BAROMETER to "Vertikalgeschwindigkeit präzise statt grob aus der GNSS-Höhe"),
            "Vertikalgeschwindigkeit: GNSS-Doppler, sonst Barometer, sonst GNSS-Höhe"),

        // Entwarnung
        m("C1", "Gehen oder Rennen", ModuleKind.ENTWARNUNG, true, setOf(BESCHLEUNIGUNG),
            summary = "Regelmässige Schrittfrequenz nach dem Flugende"),
        m("C2", "Erneuter Flug", ModuleKind.ENTWARNUNG, true, setOf(GNSS),
            summary = "Erneuter Start nach der Landung"),
        m("C3", "Bedienung", ModuleKind.ENTWARNUNG, true, emptySet(),
            summary = "„Alles OK“ oder „Flug beenden“ in der App"),

        // Szenarien
        m("E1", "Harter Aufprall", ModuleKind.SZENARIO, true, setOf(GNSS, BESCHLEUNIGUNG),
            summary = "Aufprallspitze über der Schwelle kurz vor dem Flugende"),
        m("N1", "Lange keine Fortbewegung", ModuleKind.SZENARIO, true, setOf(GNSS, BESCHLEUNIGUNG),
            summary = "Auffangnetz: nach dem Flugende kein Gehen, Rennen oder Fliegen innerhalb der Frist"),
        m("E5", "Startunfall", ModuleKind.SZENARIO, false, setOf(GNSS, BESCHLEUNIGUNG),
            summary = "Startlauf, kurzer Flug, abruptes Ende"),
        m("F1", "Spirale, Autorotation, Twist", ModuleKind.SZENARIO, false, setOf(BESCHLEUNIGUNG, GYROSKOP),
            mapOf(BAROMETER to "Sinkrate präzise", KARTEN to "Höhe über Grund"),
            "Hohe Drehrate mit Lastvielfachem oder unkoordinierte Drehung bis in Bodennähe"),
        m("F2", "Kollaps oder Stall in Bodennähe", ModuleKind.SZENARIO, false, setOf(BESCHLEUNIGUNG, GYROSKOP),
            mapOf(BAROMETER to "Sinkrate präzise", KARTEN to "Höhe über Grund"),
            "Ruck- und Gier-Signatur bei wenig Höhe über Grund"),
        m("F3", "Abstieg am Rettungsschirm", ModuleKind.SZENARIO, false, setOf(GNSS, BESCHLEUNIGUNG, GYROSKOP),
            mapOf(BAROMETER to "Aufsetzen ohne Flare sicher erkennbar"),
            "Notsituation, danach kein Gleitflug relativ zur Luft bis zum Boden"),
        m("F4", "Kollision", ModuleKind.SZENARIO, false, setOf(GNSS, BESCHLEUNIGUNG, VERKEHR),
            mapOf(GYROSKOP to "abrupte Drehung nach dem Zusammenstoss"),
            "Nahbegegnung laut Verkehrsdaten, danach Anomalie"),
        m("H2", "Handy verloren", ModuleKind.SZENARIO, false, setOf(BESCHLEUNIGUNG, GYROSKOP),
            mapOf(BAROMETER to "Fallgeschwindigkeit präzise"),
            "Freier Fall, Taumeln, sehr harter Aufprall des Geräts"),
        m("N2", "Gerät verstummt", ModuleKind.SZENARIO, false, emptySet(),
            summary = "Nur mit eigenem Backend der App: letzte Meldung auffällig, danach Stille"),

        // Verstärker und Abschwächer
        m("M1", "Aufsetzverhalten", ModuleKind.VERSTAERKER_ABSCHWAECHER, true, setOf(GNSS, BAROMETER),
            summary = "Aufsetzen ohne Flare verstärkt, sanftes Aufsetzen schwächt ab"),
        m("E2", "Flugende über Grund (Baum, Seil)", ModuleKind.VERSTAERKER, false, setOf(GNSS, BAROMETER, KARTEN),
            summary = "Nur Verstärker: Fehlerbereiche von GNSS-Höhe und Geländemodell überlappen, " +
                "ein Hängen im Baum ist allein daraus nicht sicher erkennbar"),
        m("E3", "Nicht landbares Gelände", ModuleKind.VERSTAERKER, false, setOf(GNSS, KARTEN),
            summary = "Flugende in Wald, Fels, Steilhang, Gletscher"),
        m("E4", "Wasser", ModuleKind.VERSTAERKER, false, setOf(GNSS, KARTEN),
            summary = "Flugende auf einer Wasserfläche"),
        m("M2", "Bekannter Landeplatz", ModuleKind.ABSCHWAECHER, false, setOf(GNSS, KARTEN),
            summary = "Flugende auf einem offiziellen Landeplatz"),
        m("H1", "Handy abgelegt", ModuleKind.ABSCHWAECHER, false, setOf(BESCHLEUNIGUNG),
            summary = "Gerät liegt nach der Landung völlig still, ohne Körperbewegung"),
    )

    fun byId(id: String): ModuleInfo? = all.firstOrNull { it.id == id }

    fun report(sensors: Set<SensorKind>): CapabilityReport = CapabilityReport(
        sensors,
        all.map { module ->
            val missing = module.requires - sensors
            val missingImprovements = module.improvedBy.filterKeys { it !in sensors }
            val availability = when {
                !module.implemented -> Availability.GEPLANT
                missing.isNotEmpty() -> Availability.FEHLT_SENSOR
                missingImprovements.isNotEmpty() -> Availability.EINGESCHRAENKT
                else -> Availability.AKTIV
            }
            ModuleStatus(module, availability, missing, missingImprovements.map { (k, v) -> "${k.label}: $v" })
        },
    )

    /**
     * Übersicht als Markdown-Tabelle: welcher Baustein ab welcher Stufe nutzbar ist. Geplante
     * Bausteine zeigen, ab welcher Stufe sie nutzbar sein werden.
     */
    fun matrixMarkdown(): String = buildString {
        append("| Baustein | Art | Stand | ").append(TIERS.joinToString(" | ") { it.first }).append(" |\n")
        append("|---|---|---|").append(TIERS.joinToString("") { "---|" }).append("\n")
        for (module in all) {
            append("| ").append(module.id).append(" ").append(module.name)
            append(" | ").append(module.kind.label)
            append(" | ").append(if (module.implemented) "umgesetzt" else "geplant").append(" |")
            for ((_, set) in TIERS) {
                val cell = when {
                    !set.containsAll(module.requires) -> " – "
                    module.improvedBy.keys.any { it !in set } -> " ◐ "
                    else -> " ● "
                }
                append(cell).append("|")
            }
            append("\n")
        }
    }
}
