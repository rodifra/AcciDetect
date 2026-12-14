/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.model

import org.accidetect.core.capabilities.CapabilityReport

enum class FlightPhase { BEREIT, FLUG, NACH_DEM_FLUG }

/**
 * Suspicion level after the end of flight. It determines how long the core waits for walking,
 * running or flying before it checks back. (Enum values are German identifiers: LOW, NONE,
 * ELEVATED, HIGH.)
 */
enum class Suspicion { NIEDRIG, KEINE, ERHOEHT, HOCH }

/** Escalation levels according to the concept, section 5 (German identifiers: inactive, waiting, check-back, siren, alarm, all contacts, confirmed, done). */
enum class EscalationState { INAKTIV, WARTEN, RUECKFRAGE, SIRENE, ALARM, ALLE_KONTAKTE, BESTAETIGT, ERLEDIGT }

enum class ClearReason { GEHEN_ODER_RENNEN, FLIEGEN, PILOT_OK, FLUG_BEENDET }

/** How a reason affects the suspicion. */
enum class Effect {
    /** A scenario has triggered and sets the base level. */
    BEGRUENDET,

    /** An amplifier raises the suspicion by one level. */
    VERSTAERKT,

    /** An attenuator lowers the suspicion by one level. */
    ABGESCHWAECHT,

    /** Information only, e.g. "module not evaluated, barometer missing". */
    HINWEIS,
}

/** Plain-language reason: which module, which effect, which measured value, which threshold. */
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
 * Events the core reports to the app. The app executes them (display, sound, sending) and reports
 * results back via [org.accidetect.core.AcciDetect.onActionResult].
 */
sealed class DetectionEvent {
    abstract val tMs: Long

    /** The available data sources have changed; [report] says what is possible with them. */
    data class SensorsChanged(
        override val tMs: Long,
        val sensors: Set<SensorKind>,
        val report: CapabilityReport,
    ) : DetectionEvent()

    /** The flight phase has changed. */
    data class PhaseChanged(override val tMs: Long, val phase: FlightPhase) : DetectionEvent()

    /**
     * End of flight detected. [baseSuspicion] comes from the scenarios, [suspicion] after amplifiers
     * and attenuators. Until [askAtMs] the core waits for walking, running or flying (level 2).
     */
    data class FlightEnded(
        override val tMs: Long,
        val flightEndMs: Long,
        val baseSuspicion: Suspicion,
        val suspicion: Suspicion,
        val reasons: List<Reason>,
        val askAtMs: Long,
    ) : DetectionEvent()

    /** Level 3: check-back "Are you OK?" with vibration and sound, countdown until [deadlineMs]. */
    data class AskPilot(override val tMs: Long, val deadlineMs: Long, val reasons: List<Reason>) : DetectionEvent()

    /** Level 4: shrill alarm at full volume until [deadlineMs]. */
    data class Siren(override val tMs: Long, val deadlineMs: Long) : DetectionEvent()

    /**
     * Level 5: send the alarm to contact [contactIndex]. `null` means: no contacts entered, use
     * broadcast channels only (e.g. FANET).
     */
    data class Alarm(
        override val tMs: Long,
        val contactIndex: Int?,
        val position: Position?,
        val reasons: List<Reason>,
    ) : DetectionEvent()

    /** Level 5a: the alarm with coordinates has arrived. Siren off, reassure the person. */
    data class AlarmDelivered(override val tMs: Long, val contactIndex: Int?) : DetectionEvent()

    /** A contact has confirmed the alarm. The contact sequence ends. */
    data class ContactAcknowledged(override val tMs: Long, val contactIndex: Int) : DetectionEvent()

    /** All contacts have been tried, none has confirmed. */
    data class AllContactsTried(override val tMs: Long) : DetectionEvent()

    /**
     * All-clear with reason and detail (e.g. "9 steps, 1.8 Hz"). With [revokeAlarm] = true the app
     * must inform contacts that have already been alerted.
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
