/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.escalation

import org.accidetect.core.model.ClearReason
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Effect
import org.accidetect.core.model.EscalationState as State
import org.accidetect.core.model.Position
import org.accidetect.core.model.Reason
import org.accidetect.core.model.Suspicion
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.params.Params
import org.accidetect.core.scenarios.reasonN1
import org.accidetect.core.util.fmt

/**
 * State machine of the escalation levels (concept section 5):
 * waiting → check-back → siren → alarm to contacts one after another → (confirmed | all tried).
 * An all-clear is possible at any time. All times come from the timestamps of the samples.
 */
internal class Escalation(
    private val p: ParameterSet,
    private val contactCount: Int,
    private val emit: (DetectionEvent) -> Unit,
) {
    var state: State = State.INAKTIV
        private set

    val currentAskAtMs: Long? get() = if (state == State.WARTEN) askAtMs else null
    val currentDeadlineMs: Long? get() = if (state == State.RUECKFRAGE || state == State.SIRENE) deadlineMs else null
    val currentReasons: List<Reason> get() = reasons

    private var flightEndMs = 0L
    private var askAtMs = 0L
    private var deadlineMs = 0L
    private var sirenAtMs = 0L
    private var contactIndex = 0
    private var contactDeadlineMs = 0L
    private var reasons: List<Reason> = emptyList()
    private var position: Position? = null
    /** True after a provisional all-clear by steps at the landing, while waiting. */
    var provisional = false
        private set

    private val beforeAlarm get() = state == State.WARTEN || state == State.RUECKFRAGE || state == State.SIRENE
    private val alarmRaised get() = state == State.ALARM || state == State.ALLE_KONTAKTE || state == State.BESTAETIGT

    /** True as long as the current flight is still being monitored or escalated. */
    val isMonitoring: Boolean get() = beforeAlarm || alarmRaised

    fun reset() {
        state = State.INAKTIV
        reasons = emptyList()
        provisional = false
    }

    fun startPostFlight(
        nowMs: Long,
        flightEndMs: Long,
        base: Suspicion,
        suspicion: Suspicion,
        findings: List<Reason>,
        landingSteps: List<Long> = emptyList(),
    ) {
        this.flightEndMs = flightEndMs
        reasons = findings
        provisional = false
        val wait = when (suspicion) {
            Suspicion.HOCH -> p.ms(Params.WAIT_SUSPECTED)
            Suspicion.ERHOEHT -> p.ms(Params.WAIT_ELEVATED)
            Suspicion.KEINE -> p.ms(Params.N1_TIMEOUT)
            Suspicion.NIEDRIG -> p.ms(Params.N1_RELAXED)
        }
        askAtMs = flightEndMs + wait
        state = State.WARTEN
        if (landingSteps.size >= p[Params.LANDING_STEPS].toInt()) stepsAfterLanding(landingSteps.size, landingSteps.last())
        emit(DetectionEvent.FlightEnded(nowMs, flightEndMs, base, suspicion, reasons, askAtMs))
    }

    fun onTime(nowMs: Long, position: Position?) {
        if (position != null) this.position = position
        var guard = 0
        while (guard++ < MAX_STEPS_PER_CALL && step(nowMs)) Unit
    }

    private fun step(now: Long): Boolean = when (state) {
        State.WARTEN -> if (now >= askAtMs) {
            reasons = reasons + reasonN1(flightEndMs, now)
            deadlineMs = now + p.ms(Params.ASK_COUNTDOWN)
            sirenAtMs = deadlineMs - p.ms(Params.SIREN_BEFORE_END)
            state = State.RUECKFRAGE
            emit(DetectionEvent.AskPilot(now, deadlineMs, reasons))
            true
        } else false

        State.RUECKFRAGE -> if (now >= sirenAtMs) {
            state = State.SIRENE
            emit(DetectionEvent.Siren(now, deadlineMs))
            true
        } else false

        State.SIRENE -> if (now >= deadlineMs) {
            startAlarm(now)
            true
        } else false

        State.ALARM -> if (now >= contactDeadlineMs) {
            nextContact(now)
            true
        } else false

        else -> false
    }

    private fun startAlarm(now: Long) {
        contactIndex = 0
        if (contactCount == 0) {
            emit(DetectionEvent.Alarm(now, null, position, reasons))
            state = State.ALLE_KONTAKTE
            emit(DetectionEvent.AllContactsTried(now))
        } else {
            state = State.ALARM
            emit(DetectionEvent.Alarm(now, 0, position, reasons))
            contactDeadlineMs = now + p.ms(Params.CONTACT_TIMEOUT)
        }
    }

    private fun nextContact(now: Long) {
        contactIndex++
        if (contactIndex >= contactCount) {
            state = State.ALLE_KONTAKTE
            emit(DetectionEvent.AllContactsTried(now))
        } else {
            emit(DetectionEvent.Alarm(now, contactIndex, position, reasons))
            contactDeadlineMs = now + p.ms(Params.CONTACT_TIMEOUT)
        }
    }

    // --- Input ---------------------------------------------------------------------------------

    fun pilotOk(now: Long) {
        if (isMonitoring) clear(now, ClearReason.PILOT_OK, "Pilot confirmed \"I'm OK\"")
    }

    fun needHelp(now: Long, position: Position?) {
        if (alarmRaised) return
        if (position != null) this.position = position
        val previous = if (beforeAlarm) reasons else emptyList()
        reasons = previous + Reason("PILOT", "Pilot asked for help")
        startAlarm(now)
    }

    /**
     * Steps at the landing count as a provisional all-clear: whatever the suspicion, the check-back
     * only comes once no step was detected for [Params.IDLE_TIMEOUT]. Every further step (also an
     * irregular one) restarts that time. Walking or running still gives the final all-clear.
     */
    fun stepsAfterLanding(steps: Int, lastStepMs: Long) {
        if (state != State.WARTEN) return
        if (!provisional) {
            provisional = true
            reasons = reasons + Reason("C1",
                "$steps steps at the landing: provisional all-clear, check-back after " +
                    "${fmt(p[Params.IDLE_TIMEOUT])} s without steps", Effect.HINWEIS)
        }
        askAtMs = lastStepMs + p.ms(Params.IDLE_TIMEOUT)
    }

    fun endFlight(now: Long) {
        if (beforeAlarm) clear(now, ClearReason.FLUG_BEENDET, "Flight ended in the app")
    }

    fun locomotion(now: Long, detail: String) {
        if (isMonitoring) clear(now, ClearReason.GEHEN_ODER_RENNEN, detail)
    }

    fun flightResumed(now: Long) {
        if (isMonitoring) clear(now, ClearReason.FLIEGEN, "New launch detected")
    }

    /** The flight was ended in the app before the core detected an end of flight. */
    fun closeWithoutEscalation(now: Long, reason: ClearReason) {
        state = State.ERLEDIGT
        emit(DetectionEvent.AllClear(now, reason, "Flight ended in the app", revokeAlarm = false))
    }

    fun alarmDelivered(now: Long, contactIndex: Int?) {
        if (alarmRaised) emit(DetectionEvent.AlarmDelivered(now, contactIndex))
    }

    fun contactAcknowledged(now: Long, contactIndex: Int) {
        if (state == State.ALARM || state == State.ALLE_KONTAKTE) {
            state = State.BESTAETIGT
            emit(DetectionEvent.ContactAcknowledged(now, contactIndex))
        }
    }

    private fun clear(now: Long, reason: ClearReason, detail: String) {
        val revoke = alarmRaised
        state = State.ERLEDIGT
        emit(DetectionEvent.AllClear(now, reason, detail, revoke))
    }

    private companion object {
        const val MAX_STEPS_PER_CALL = 16
    }
}
