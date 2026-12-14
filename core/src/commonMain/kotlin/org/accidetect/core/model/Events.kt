/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.model

import org.accidetect.core.capabilities.CapabilityReport

enum class FlightPhase { BEREIT, FLUG, NACH_DEM_FLUG }

/**
 * Verdachtsstufe nach dem Flugende. Sie bestimmt, wie lange der Kern auf Gehen, Rennen oder
 * Fliegen wartet, bevor er zurückfragt.
 */
enum class Suspicion { NIEDRIG, KEINE, ERHOEHT, HOCH }

/** Eskalationsstufen gemäss Konzept Abschnitt 5. */
enum class EscalationState { INAKTIV, WARTEN, RUECKFRAGE, SIRENE, ALARM, ALLE_KONTAKTE, BESTAETIGT, ERLEDIGT }

enum class ClearReason { GEHEN_ODER_RENNEN, FLIEGEN, PILOT_OK, FLUG_BEENDET }

/** Wie eine Begründung auf den Verdacht wirkt. */
enum class Effect {
    /** Ein Szenario hat angeschlagen und setzt die Grundstufe. */
    BEGRUENDET,

    /** Ein Verstärker hebt den Verdacht um eine Stufe. */
    VERSTAERKT,

    /** Ein Abschwächer senkt den Verdacht um eine Stufe. */
    ABGESCHWAECHT,

    /** Reine Information, z. B. „Modul nicht ausgewertet, Barometer fehlt“. */
    HINWEIS,
}

/** Begründung in Klartext: welches Modul, welche Wirkung, welcher Messwert, welche Schwelle. */
data class Reason(
    val scenarioId: String,
    val text: String,
    val effect: Effect = Effect.BEGRUENDET,
)

data class Position(
    val lat: Double,
    val lon: Double,
    val altM: Double?,
    val accuracyM: Double,
    val tMs: Long,
)

/**
 * Ereignisse, die der Kern an die App meldet. Die App führt aus (Anzeige, Ton, Versand) und meldet
 * Ergebnisse über [org.accidetect.core.AcciDetect.onActionResult] zurück.
 */
sealed class DetectionEvent {
    abstract val tMs: Long

    /** Die verfügbaren Datenquellen haben sich geändert; [report] sagt, was damit möglich ist. */
    data class SensorsChanged(
        override val tMs: Long,
        val sensors: Set<SensorKind>,
        val report: CapabilityReport,
    ) : DetectionEvent()

    /** Flugphase hat gewechselt. */
    data class PhaseChanged(override val tMs: Long, val phase: FlightPhase) : DetectionEvent()

    /**
     * Flugende erkannt. [baseSuspicion] kommt aus den Szenarien, [suspicion] nach Verstärkern und
     * Abschwächern. Bis [askAtMs] wartet der Kern auf Gehen, Rennen oder Fliegen (Stufe 2).
     */
    data class FlightEnded(
        override val tMs: Long,
        val flightEndMs: Long,
        val baseSuspicion: Suspicion,
        val suspicion: Suspicion,
        val reasons: List<Reason>,
        val askAtMs: Long,
    ) : DetectionEvent()

    /** Stufe 3: Rückfrage „Alles OK?“ mit Vibration und Ton, Countdown bis [deadlineMs]. */
    data class AskPilot(override val tMs: Long, val deadlineMs: Long, val reasons: List<Reason>) : DetectionEvent()

    /** Stufe 4: schriller Alarm mit voller Lautstärke bis [deadlineMs]. */
    data class Siren(override val tMs: Long, val deadlineMs: Long) : DetectionEvent()

    /**
     * Stufe 5: Alarm an Kontakt [contactIndex] senden. `null` heisst: keine Kontakte hinterlegt,
     * nur Rundruf-Kanäle (z. B. FANET) verwenden.
     */
    data class Alarm(
        override val tMs: Long,
        val contactIndex: Int?,
        val position: Position?,
        val reasons: List<Reason>,
    ) : DetectionEvent()

    /** Stufe 5a: Alarm mit Koordinaten ist angekommen. Sirene aus, Person beruhigen. */
    data class AlarmDelivered(override val tMs: Long, val contactIndex: Int?) : DetectionEvent()

    /** Ein Kontakt hat den Alarm bestätigt. Die Abfolge der Kontakte endet. */
    data class ContactAcknowledged(override val tMs: Long, val contactIndex: Int) : DetectionEvent()

    /** Alle Kontakte wurden angegangen, keiner hat bestätigt. */
    data class AllContactsTried(override val tMs: Long) : DetectionEvent()

    /**
     * Entwarnung mit Grund und Detail (z. B. „9 Schritte, 1.8 Hz“). Mit [revokeAlarm] = true muss die
     * App bereits alarmierte Kontakte informieren.
     */
    data class AllClear(
        override val tMs: Long,
        val reason: ClearReason,
        val detail: String,
        val revokeAlarm: Boolean,
    ) : DetectionEvent()
}

fun interface DetectionListener {
    fun onEvent(event: DetectionEvent)
}
