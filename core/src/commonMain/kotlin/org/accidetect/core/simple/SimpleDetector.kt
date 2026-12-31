/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.simple

import org.accidetect.core.AcciDetect
import org.accidetect.core.model.ActionResult
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.Effect
import org.accidetect.core.model.EscalationState
import org.accidetect.core.model.FlightPhase
import org.accidetect.core.model.PilotProfile
import org.accidetect.core.model.Position
import org.accidetect.core.model.Sample
import org.accidetect.core.model.SensorKind
import org.accidetect.core.model.UserAction
import org.accidetect.core.params.ParameterSet

/**
 * What an app has to know at integration stage 1. The names follow the levels of the Paragliding
 * Safety Framework (I2 `level`: normal, watch, critical_suspect); its level `warning` is not used.
 */
enum class SafetyLevel {
    /**
     * GNSS data is missing: nothing can be detected right now. Not the same as [NORMAL]. Without the
     * motion sensor the base version runs (GNSS only); [SafetyResult.reasons] then says so.
     */
    NOT_READY,

    /** No suspicion (I2 `normal`). */
    NORMAL,

    /** The flight has ended and the pilot has not walked, run or flown yet. Normal after every landing (I2 `watch`). */
    WATCH,

    /** An accident is suspected: the pilot has not moved as expected. Somebody has to look at it (I2 `critical_suspect`). */
    CRITICAL_SUSPECT,
}

/**
 * The single result type of stage 1.
 *
 * @param flying true while a flight is detected
 * @param position last known position
 * @param reasons why the level was reached, in English, with measured values; may be empty
 */
data class SafetyResult(
    val level: SafetyLevel,
    val timeMs: Long,
    val flying: Boolean,
    val position: Position?,
    val reasons: List<String>,
)

/**
 * Integration stage 1 ("detect"): the same detection as [AcciDetect], reduced to one result.
 * It asks nobody and alerts nobody; what happens on [SafetyLevel.CRITICAL_SUSPECT] is up to the app.
 *
 * [onResult] is called whenever [SafetyResult.level] or [SafetyResult.flying] changes. Like the core
 * itself, this class needs samples from the app and is not thread-safe. On Android, the library
 * `accidetect-android` reads the sensors and uses this class.
 *
 * Stages 2 and 3 use it too: they additionally evaluate [onEvent] (check-back, siren, alarm to
 * contact 0, 1 … of [contactCount]). The detection is therefore the same at every stage.
 */
class SimpleDetector(
    discipline: Discipline = Discipline.GLEITSCHIRM,
    params: ParameterSet = ParameterSet(),
    contactCount: Int = 0,
    private val onEvent: (DetectionEvent) -> Unit = {},
    private val onResult: (SafetyResult) -> Unit,
) {
    private var clearedBy: String? = null
    private val core = AcciDetect(PilotProfile(discipline, contactCount = contactCount), params) {
        if (it is DetectionEvent.AllClear) clearedBy = it.detail
        if (it is DetectionEvent.FlightEnded) clearedBy = null
        onEvent(it)
    }

    /** The latest result; null before the first sample. */
    var result: SafetyResult? = null
        private set

    /** See [AcciDetect.gyroscopeNeeded]: only in flight. Switch the gyroscope off otherwise to save battery. */
    val gyroscopeNeeded: Boolean get() = core.gyroscopeNeeded

    /**
     * Passes on one sample. Without new data, send a [org.accidetect.core.model.Tick] about once per
     * second so that waiting times expire and missing sensors are noticed.
     */
    fun onSample(sample: Sample) {
        core.onSample(sample)
        update()
    }

    /** The pilot says that everything is fine: ends the current suspicion. */
    fun imOk() = action(UserAction.ImOk)

    /** The pilot has ended the flight in the app: ends the current suspicion. */
    fun endFlight() = action(UserAction.EndFlight)

    /** The pilot asks for help: alarm without waiting. */
    fun needHelp() = action(UserAction.NeedHelp)

    /** Stages 2 and 3: an alarm has been delivered or confirmed. */
    fun report(result: ActionResult) {
        if (this.result == null) return
        core.onActionResult(result)
        update()
    }

    private fun action(a: UserAction) {
        if (result == null) return
        core.onUserAction(a)
        update()
    }

    private fun update() {
        val s = core.status()
        val level = when (s.escalation) {
            EscalationState.WARTEN -> SafetyLevel.WATCH
            // Later escalation levels need contacts; for stage 1 the suspicion simply remains.
            EscalationState.RUECKFRAGE, EscalationState.SIRENE, EscalationState.ALARM,
            EscalationState.ALLE_KONTAKTE, EscalationState.BESTAETIGT -> SafetyLevel.CRITICAL_SUSPECT
            EscalationState.INAKTIV, EscalationState.ERLEDIGT ->
                if (SensorKind.GNSS in s.sensors) SafetyLevel.NORMAL else SafetyLevel.NOT_READY
        }
        val flying = s.phase == FlightPhase.FLUG
        val old = result
        if (old != null && old.level == level && old.flying == flying) return
        val reasons = when (level) {
            SafetyLevel.WATCH, SafetyLevel.CRITICAL_SUSPECT ->
                s.reasons.filter { it.effect != Effect.HINWEIS }.map { it.text }
            SafetyLevel.NORMAL -> if (old != null && old.level >= SafetyLevel.WATCH) listOfNotNull(clearedBy)
                else if (SensorKind.BESCHLEUNIGUNG !in s.sensors) listOf(BASE_VERSION_NOTE) else emptyList()
            SafetyLevel.NOT_READY -> listOf("No data from: ${SensorKind.GNSS.label}")
        }
        val new = SafetyResult(level, s.tMs, flying, s.position, reasons)
        result = new
        onResult(new)
    }

    private companion object {
        const val BASE_VERSION_NOTE =
            "Base version: GNSS only, no motion sensor – impacts and steps are not detected, walking away 40 m gives the all-clear"
    }
}
