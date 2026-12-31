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
    GRUNDFUNKTION("basic function"),
    ENTWARNUNG("all-clear"),
    SZENARIO("scenario"),
    VERSTAERKER("amplifier"),
    ABSCHWAECHER("attenuator"),
    VERSTAERKER_ABSCHWAECHER("amplifier/attenuator"),
}

/**
 * A detection module. Each module states itself which data sources it strictly requires
 * ([requires]) and which improve it ([improvedBy], with explanation). This shows for every sensor
 * combination what the system can and cannot do.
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
    AKTIV("active"),
    EINGESCHRAENKT("limited"),
    FEHLT_SENSOR("not available"),
    GEPLANT("planned"),
}

data class ModuleStatus(
    val module: ModuleInfo,
    val availability: Availability,
    val missingRequired: Set<SensorKind>,
    val missingImprovements: List<String>,
)

/** What the system can and cannot do with the available data sources. */
data class CapabilityReport(
    val sensors: Set<SensorKind>,
    val modules: List<ModuleStatus>,
) {
    val minimumMet: Boolean get() = sensors.containsAll(ModuleCatalog.MINIMUM)

    /** Only GNSS, no motion sensor: the base version runs (see [ModuleCatalog.BASE]). */
    val baseOnly: Boolean get() = GNSS in sensors && BESCHLEUNIGUNG !in sensors

    fun summary(): String = buildString {
        val missingMin = ModuleCatalog.MINIMUM - sensors
        if (missingMin.isEmpty()) {
            val extras = sensors - ModuleCatalog.MINIMUM
            append("Minimum met")
            if (extras.isNotEmpty()) append(" + ").append(extras.joinToString { it.label })
        } else if (baseOnly) {
            append("Base version (GNSS only) – missing for the full version: ").append(missingMin.joinToString { it.label })
        } else {
            append("Below the minimum – missing: ").append(missingMin.joinToString { it.label })
            append(" – detection is not reliable")
        }
        val active = modules.filter { it.availability == Availability.AKTIV || it.availability == Availability.EINGESCHRAENKT }
        val missing = modules.filter { it.availability == Availability.FEHLT_SENSOR }
        append(". Active: ").append(active.joinToString { it.module.id }.ifEmpty { "none" })
        if (missing.isNotEmpty()) append(". Missing sensor for: ").append(missing.joinToString { it.module.id })
    }
}

/**
 * Catalogue of all modules according to the concept (docs/02_Concept.md, sections 2.1 and 4).
 * New scenarios are entered here and appear automatically in the capability overview.
 */
object ModuleCatalog {

    /** Absolute minimum: GNSS and motion sensor (accelerometer and gyroscope). */
    val MINIMUM: Set<SensorKind> = setOf(GNSS, BESCHLEUNIGUNG, GYROSKOP)

    /**
     * Base version: GNSS alone. It detects flight and landing, a strong sink before the end of flight
     * (E7) and walking away from the landing point (C4); impacts, steps and rotation need the motion
     * sensor.
     */
    val BASE: Set<SensorKind> = setOf(GNSS)

    /** Standard levels for overviews: each level includes the previous one. */
    val TIERS: List<Pair<String, Set<SensorKind>>> = listOf(
        "Base (GNSS only)" to BASE,
        "Minimum" to MINIMUM,
        "+ barometer" to MINIMUM + BAROMETER,
        "+ maps" to MINIMUM + BAROMETER + KARTEN,
        "+ traffic" to MINIMUM + BAROMETER + KARTEN + VERKEHR,
    )

    private fun m(
        id: String, name: String, kind: ModuleKind, implemented: Boolean,
        requires: Set<SensorKind>, improvedBy: Map<SensorKind, String> = emptyMap(), summary: String,
    ) = ModuleInfo(id, name, kind, implemented, requires, improvedBy, summary)

    val all: List<ModuleInfo> = listOf(
        // Basic functions
        m("P1", "Flight phase (launch, end of flight)", ModuleKind.GRUNDFUNKTION, true, setOf(GNSS),
            mapOf(
                BAROMETER to "more accurate vertical speed, more reliable end of flight",
                KARTEN to "height above ground: separates stationary soaring from the end of flight",
            ),
            "Launch and end of flight from speed and vertical speed"),
        m("P2", "Vario", ModuleKind.GRUNDFUNKTION, true, setOf(GNSS),
            mapOf(BAROMETER to "precise vertical speed instead of a rough one from GNSS altitude"),
            "Vertical speed: GNSS Doppler, otherwise barometer, otherwise GNSS altitude"),

        // All-clear
        m("C1", "Walking or running", ModuleKind.ENTWARNUNG, true, setOf(BESCHLEUNIGUNG),
            summary = "Regular step frequency after the end of flight"),
        m("C2", "Flying again", ModuleKind.ENTWARNUNG, true, setOf(GNSS),
            summary = "New launch after landing"),
        m("C3", "Phone use", ModuleKind.ENTWARNUNG, true, emptySet(),
            summary = "\"I'm OK\" or \"End flight\" in the app"),
        m("C4", "Walking away (base version)", ModuleKind.ENTWARNUNG, true, setOf(GNSS),
            summary = "Without motion sensor: the position moves at least 40 m away from the landing point"),

        // Scenarios
        m("E1", "Hard impact", ModuleKind.SZENARIO, true, setOf(GNSS, BESCHLEUNIGUNG),
            summary = "Impact peak above the threshold shortly before the end of flight"),
        m("N1", "No locomotion for a long time", ModuleKind.SZENARIO, true, setOf(GNSS),
            mapOf(BESCHLEUNIGUNG to "steps detect walking and running; without it only walking away (C4) counts"),
            summary = "Safety net: no walking, running or flying within the deadline after the end of flight"),
        m("E5", "Launch accident", ModuleKind.SZENARIO, true, setOf(GNSS, BESCHLEUNIGUNG),
            summary = "Take-off run or short flight, then an impact and no walking, running or flying"),
        m("E6", "Tumble or fall on the ground", ModuleKind.SZENARIO, true, setOf(GNSS, BESCHLEUNIGUNG),
            summary = "Impact at the landing while the pilot was still moving fast, with or without rotation"),
        m("E7", "Strong sink before the end of flight", ModuleKind.SZENARIO, true, setOf(GNSS),
            mapOf(BAROMETER to "precise descent rate instead of the GNSS estimate"),
            "Mean descent above the threshold just before the end of flight, e.g. under the reserve or in a spiral"),
        m("F1", "Spiral, autorotation, twist", ModuleKind.SZENARIO, true, setOf(BESCHLEUNIGUNG, GYROSKOP),
            mapOf(
                BAROMETER to "rotation below 15 m above the landing point counts even if recovered",
                KARTEN to "height above ground everywhere (planned)",
            ),
            "Spiral or uncontrolled rotation that is not recovered before the end of flight"),
        m("F2", "Collapse or stall close to the ground", ModuleKind.SZENARIO, false, setOf(BESCHLEUNIGUNG, GYROSKOP),
            mapOf(BAROMETER to "precise descent rate", KARTEN to "height above ground"),
            "Jerk and yaw signature at low height above ground"),
        m("F3", "Descent under the reserve", ModuleKind.SZENARIO, false, setOf(GNSS, BESCHLEUNIGUNG, GYROSKOP),
            mapOf(BAROMETER to "touchdown without flare reliably detectable"),
            "Emergency, then no gliding relative to the air down to the ground"),
        m("F4", "Collision", ModuleKind.SZENARIO, false, setOf(GNSS, BESCHLEUNIGUNG, VERKEHR),
            mapOf(GYROSKOP to "abrupt rotation after the collision"),
            "Close encounter according to traffic data, then an anomaly"),
        m("H2", "Phone lost", ModuleKind.SZENARIO, false, setOf(BESCHLEUNIGUNG, GYROSKOP),
            mapOf(BAROMETER to "precise fall speed"),
            "Free fall, tumbling, very hard impact of the device"),
        m("N2", "Device goes silent", ModuleKind.SZENARIO, false, emptySet(),
            summary = "Only with the app's own backend: last message suspicious, then silence"),

        // Amplifiers and attenuators
        m("M1", "Touchdown behaviour", ModuleKind.VERSTAERKER_ABSCHWAECHER, true, setOf(GNSS, BAROMETER),
            summary = "Touchdown without flare amplifies, a gentle touchdown attenuates"),
        m("E2", "End of flight above ground (tree, cable)", ModuleKind.VERSTAERKER, false, setOf(GNSS, BAROMETER, KARTEN),
            summary = "Amplifier only: the error ranges of GNSS altitude and terrain model overlap, " +
                "so hanging in a tree cannot be reliably detected from them alone"),
        m("E3", "Unlandable terrain", ModuleKind.VERSTAERKER, false, setOf(GNSS, KARTEN),
            summary = "End of flight in forest, rock, steep slope, glacier"),
        m("E4", "Water", ModuleKind.VERSTAERKER, false, setOf(GNSS, KARTEN),
            summary = "End of flight on a water surface"),
        m("M2", "Known landing field", ModuleKind.ABSCHWAECHER, false, setOf(GNSS, KARTEN),
            summary = "End of flight on an official landing field"),
        m("H1", "Phone put down", ModuleKind.ABSCHWAECHER, false, setOf(BESCHLEUNIGUNG),
            summary = "Device lies completely still after landing, without body movement"),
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
     * Overview as a Markdown table: which module can be used from which level. Planned modules
     * show from which level they will be usable.
     */
    fun matrixMarkdown(): String = buildString {
        append("| Module | Kind | Status | ").append(TIERS.joinToString(" | ") { it.first }).append(" |\n")
        append("|---|---|---|").append(TIERS.joinToString("") { "---|" }).append("\n")
        for (module in all) {
            append("| ").append(module.id).append(" ").append(module.name)
            append(" | ").append(module.kind.label)
            append(" | ").append(if (module.implemented) "implemented" else "planned").append(" |")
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
