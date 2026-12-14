/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core

import org.accidetect.core.capabilities.CapabilityReport
import org.accidetect.core.capabilities.ModuleCatalog
import org.accidetect.core.capabilities.SensorMonitor
import org.accidetect.core.escalation.Escalation
import org.accidetect.core.flight.FlightPhaseTracker
import org.accidetect.core.flight.VarioEstimator
import org.accidetect.core.flight.VarioSource
import org.accidetect.core.model.ActionResult
import org.accidetect.core.model.BaroSample
import org.accidetect.core.model.ClearReason
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.DetectionListener
import org.accidetect.core.model.EscalationState
import org.accidetect.core.model.FlightPhase
import org.accidetect.core.model.GnssSample
import org.accidetect.core.model.ImuSample
import org.accidetect.core.model.PilotProfile
import org.accidetect.core.model.Position
import org.accidetect.core.model.Reason
import org.accidetect.core.model.Sample
import org.accidetect.core.model.SensorKind
import org.accidetect.core.model.Tick
import org.accidetect.core.model.TrafficSample
import org.accidetect.core.model.UserAction
import org.accidetect.core.motion.MotionAnalyzer
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.params.Params
import org.accidetect.core.scenarios.FlightEndContext
import org.accidetect.core.scenarios.assessFlightEnd
import org.accidetect.core.util.fmt

/** Momentaufnahme für Anzeige und Tracking. */
data class CoreStatus(
    val tMs: Long,
    val phase: FlightPhase,
    val escalation: EscalationState,
    val sensors: Set<SensorKind>,
    val varioSource: VarioSource,
    val position: Position?,
    val askAtMs: Long?,
    val deadlineMs: Long?,
    val reasons: List<Reason>,
)

/**
 * Einstiegspunkt für Apps.
 *
 * Die App liefert Messwerte ([onSample]), Eingaben des Piloten ([onUserAction]) und Ergebnisse
 * ausgeführter Aktionen ([onActionResult]). Der Kern meldet Ereignisse über den [listener].
 *
 * Welche Datenquellen vorhanden sind, erkennt der Kern selbst aus den Messwerten. Er läuft mit dem
 * Minimum (GNSS und Bewegungssensor) und nutzt jede weitere Quelle, sobald sie Daten liefert.
 * Was mit den aktuellen Quellen möglich ist, sagt [capabilities] bzw. das Ereignis
 * [DetectionEvent.SensorsChanged].
 *
 * Der Kern greift selbst auf keine Sensoren, kein Netz und keine Uhr zu. Er ist nicht
 * thread-sicher: alle Aufrufe müssen aus demselben Thread kommen. Der Listener wird synchron
 * aufgerufen; Aufrufe zurück in den Kern sollten erst nach dessen Rückkehr erfolgen.
 */
class AcciDetect(
    val profile: PilotProfile,
    val params: ParameterSet = ParameterSet(),
    private val listener: DetectionListener,
) {
    private val motion = MotionAnalyzer(params)
    private val vario = VarioEstimator()
    private val tracker = FlightPhaseTracker(params)
    private val sensors = SensorMonitor()
    private val escalation = Escalation(params, profile.contactCount) { listener.onEvent(it) }

    private var nowMs: Long? = null
    private var lastGnss: GnssSample? = null
    private var lastVarioSource = VarioSource.KEINE

    val phase: FlightPhase get() = tracker.phase

    /** Was das System mit den aktuell verfügbaren Datenquellen kann und was nicht. */
    val capabilities: CapabilityReport get() = ModuleCatalog.report(sensors.available)

    /**
     * Die App meldet, ob Geländemodell und Landbarkeitskarte für die Region geladen sind.
     * (Die Kartenbausteine E2–E4 und M2 sind noch geplant.)
     */
    fun setMapsAvailable(available: Boolean) {
        sensors.mapsAvailable = available
        nowMs?.let { refreshSensors(it) }
    }

    fun status(): CoreStatus = CoreStatus(
        tMs = nowMs ?: 0,
        phase = tracker.phase,
        escalation = escalation.state,
        sensors = sensors.available,
        varioSource = lastVarioSource,
        position = position(),
        askAtMs = escalation.currentAskAtMs,
        deadlineMs = escalation.currentDeadlineMs,
        reasons = escalation.currentReasons,
    )

    fun onSample(sample: Sample) {
        val now = maxOf(nowMs ?: sample.tMs, sample.tMs)
        nowMs = now
        sensors.onSample(sample)
        refreshSensors(now)

        when (sample) {
            is ImuSample -> motion.onImu(sample)
            is BaroSample -> vario.onBaro(sample)
            is GnssSample -> {
                lastGnss = sample
                vario.onGnss(sample)
                val vertical = vario.verticalSpeed(sample)
                lastVarioSource = vertical.source
                tracker.onGnss(sample, vertical)?.let { handle(it, now) }
            }
            is TrafficSample, is Tick -> Unit
        }

        checkLocomotion(now)
        escalation.onTime(now, position())
    }

    fun onUserAction(action: UserAction) {
        val now = nowMs ?: return
        when (action) {
            UserAction.ImOk -> escalation.pilotOk(now)
            UserAction.NeedHelp -> escalation.needHelp(now, position())
            UserAction.EndFlight -> if (tracker.phase == FlightPhase.FLUG) {
                tracker.land(now)
                listener.onEvent(DetectionEvent.PhaseChanged(now, FlightPhase.NACH_DEM_FLUG))
                escalation.closeWithoutEscalation(now, ClearReason.FLUG_BEENDET)
            } else {
                escalation.endFlight(now)
            }
        }
    }

    fun onActionResult(result: ActionResult) {
        val now = nowMs ?: return
        when (result) {
            is ActionResult.AlarmDelivered -> escalation.alarmDelivered(now, result.contactIndex)
            is ActionResult.ContactAcknowledged -> escalation.contactAcknowledged(now, result.contactIndex)
        }
    }

    private fun refreshSensors(now: Long) {
        if (sensors.update(now)) {
            listener.onEvent(DetectionEvent.SensorsChanged(now, sensors.available, capabilities))
        }
    }

    private fun handle(transition: FlightPhaseTracker.Transition, now: Long) {
        when (transition) {
            is FlightPhaseTracker.Transition.Takeoff -> {
                escalation.flightResumed(now)
                escalation.reset()
                listener.onEvent(DetectionEvent.PhaseChanged(now, FlightPhase.FLUG))
            }
            is FlightPhaseTracker.Transition.Landing -> {
                listener.onEvent(DetectionEvent.PhaseChanged(now, FlightPhase.NACH_DEM_FLUG))
                val ctx = FlightEndContext(now, transition.flightEndMs, motion, vario, params, sensors.available)
                val result = assessFlightEnd(ctx)
                escalation.startPostFlight(now, transition.flightEndMs, result.base, result.final, result.reasons)
            }
        }
    }

    /** Grundsatz G4: Gehen oder Rennen nach dem Flug heisst „kein Unfall“. */
    private fun checkLocomotion(now: Long) {
        when (tracker.phase) {
            FlightPhase.FLUG -> {
                // Landung mit sofortigem Weggehen bzw. Rennen: Schritte bei geringer Geschwindigkeit.
                val gnss = lastGnss ?: return
                if (gnss.groundSpeedMs >= params[Params.TAKEOFF_SPEED]) return
                val walk = motion.locomotion(now, now - params.ms(Params.STEP_WINDOW)) ?: return
                handle(tracker.land(walk.firstStepMs), now)
                escalation.locomotion(now, describe(walk))
            }
            FlightPhase.NACH_DEM_FLUG -> {
                if (!escalation.isMonitoring) return
                val flightEnd = tracker.flightEndMs ?: return
                motion.locomotion(now, flightEnd)?.let { escalation.locomotion(now, describe(it)) }
            }
            FlightPhase.BEREIT -> Unit
        }
    }

    private fun describe(l: MotionAnalyzer.Locomotion) =
        "${if (l.running) "Rennen" else "Gehen"}: ${l.steps} Schritte, ${fmt(l.cadenceHz)} Hz"

    private fun position(): Position? = lastGnss?.let {
        Position(it.lat, it.lon, it.altM, it.horizontalAccuracyM, it.tMs)
    }
}
