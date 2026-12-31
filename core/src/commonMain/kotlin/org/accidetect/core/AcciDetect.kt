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
import org.accidetect.core.model.Suspicion
import org.accidetect.core.model.Tick
import org.accidetect.core.model.TrafficSample
import org.accidetect.core.model.UserAction
import org.accidetect.core.motion.MotionAnalyzer
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.params.Params
import org.accidetect.core.scenarios.FlightEndContext
import org.accidetect.core.scenarios.assessFlightEnd
import org.accidetect.core.scenarios.reasonE5Launch
import org.accidetect.core.util.fmt

/** Snapshot for display and tracking. */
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
 * Entry point for apps.
 *
 * The app delivers samples ([onSample]), the pilot's input ([onUserAction]) and results of executed
 * actions ([onActionResult]). The core reports events via the [listener].
 *
 * The core detects itself from the samples which data sources are present. It runs with the
 * minimum (GNSS and motion sensor) and uses every further source as soon as it delivers data.
 * What is possible with the current sources is given by [capabilities] and the event
 * [DetectionEvent.SensorsChanged].
 *
 * The core itself accesses no sensors, no network and no clock. It is not thread-safe: all calls
 * must come from the same thread. The listener is called synchronously; calls back into the core
 * should only be made after it has returned.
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
    private var takeoffMs: Long? = null
    private var lastRunMs: Long? = null
    private var handledLaunchImpactMs: Long? = null
    private val groundSpeeds = ArrayDeque<Pair<Long, Double>>()
    private val verticalSpeeds = ArrayDeque<Pair<Long, Double>>()

    /** Base version (no motion sensor): position at the landing, for walking away (C4). */
    private var landingFix: GnssSample? = null

    val phase: FlightPhase get() = tracker.phase

    /**
     * Whether the gyroscope is needed right now: only in flight, where it detects spirals and
     * SAT-like rotation, and at the start until it has delivered data once (so that it appears in the
     * capability overview). Apps may switch it off otherwise to save battery; the core then still
     * counts it as available.
     */
    val gyroscopeNeeded: Boolean get() = tracker.phase == FlightPhase.FLUG || !sensors.gyroSeen

    /** What the system can and cannot do with the currently available data sources. */
    val capabilities: CapabilityReport get() = ModuleCatalog.report(sensors.available)

    /**
     * The app reports whether the terrain model and landability map are loaded for the region.
     * (The map modules E2–E4 and M2 are still planned.)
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
        sensors.setGyroPaused(!gyroscopeNeeded, now)
        refreshSensors(now)

        when (sample) {
            is ImuSample -> motion.onImu(sample)
            is BaroSample -> vario.onBaro(sample)
            is GnssSample -> {
                lastGnss = sample
                groundSpeeds.addLast(sample.tMs to sample.groundSpeedMs)
                while (groundSpeeds.isNotEmpty() && sample.tMs - groundSpeeds.first().first > SPEED_MEMORY_MS) groundSpeeds.removeFirst()
                vario.onGnss(sample)
                val vertical = vario.verticalSpeed(sample)
                lastVarioSource = vertical.source
                if (vertical.source != VarioSource.KEINE) verticalSpeeds.addLast(sample.tMs to vertical.value)
                while (verticalSpeeds.isNotEmpty() && sample.tMs - verticalSpeeds.first().first > SPEED_MEMORY_MS) verticalSpeeds.removeFirst()
                tracker.onGnss(sample, vertical)?.let { handle(it, now) }
            }
            is TrafficSample, is Tick -> Unit
        }

        checkLaunchAccident(now)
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
                takeoffMs = transition.tMs
                lastRunMs = null
                escalation.flightResumed(now)
                escalation.reset()
                listener.onEvent(DetectionEvent.PhaseChanged(now, FlightPhase.FLUG))
            }
            is FlightPhaseTracker.Transition.Landing -> {
                listener.onEvent(DetectionEvent.PhaseChanged(now, FlightPhase.NACH_DEM_FLUG))
                val ctx = FlightEndContext(
                    now, transition.flightEndMs, takeoffMs, motion, vario, params, sensors.available,
                    maxGroundSpeed = { from, to -> groundSpeeds.filter { it.first in from..to }.maxOfOrNull { it.second } },
                    meanVerticalSpeed = { from, to ->
                        verticalSpeeds.filter { it.first in from..to }.takeIf { it.size >= MIN_VERTICAL_VALUES }
                            ?.map { it.second }?.average()
                    },
                )
                landingFix = null
                val result = assessFlightEnd(ctx)
                val landingSteps = motion.stepTimes(transition.flightEndMs - params.ms(Params.LANDING_STEP_WINDOW))
                escalation.startPostFlight(now, transition.flightEndMs, result.base, result.final, result.reasons, landingSteps)
            }
        }
    }

    /**
     * E5 before a detected launch: a take-off run followed by an impact. The impact is treated as the
     * end of flight; walking, running or flying afterwards gives the all-clear as usual.
     */
    private fun checkLaunchAccident(now: Long) {
        if (tracker.phase == FlightPhase.FLUG || escalation.isMonitoring) return
        val window = params.ms(Params.STEP_WINDOW)
        motion.locomotion(now, now - window, params[Params.E5_RUN_STEPS].toInt())
            ?.takeIf { it.running }
            ?.let { lastRunMs = now }
        val run = lastRunMs ?: return
        if (now - run > params.ms(Params.E5_WINDOW)) {
            lastRunMs = null
            return
        }
        val threshold = params[Params.E5_IMPACT_G]
        val impact = motion.maxImpact(run - window, now) ?: return
        if (impact.g < threshold || impact.tMs <= (handledLaunchImpactMs ?: Long.MIN_VALUE)) return
        handledLaunchImpactMs = impact.tMs
        lastRunMs = null
        val reason = reasonE5Launch(impact, threshold, run)
        val wasPhase = tracker.phase
        tracker.land(impact.tMs)
        if (wasPhase != FlightPhase.NACH_DEM_FLUG) listener.onEvent(DetectionEvent.PhaseChanged(now, FlightPhase.NACH_DEM_FLUG))
        escalation.reset()
        escalation.startPostFlight(now, impact.tMs, Suspicion.HOCH, Suspicion.HOCH, listOf(reason))
    }

    /** Principle G4: walking or running after the flight means "no accident". */
    private fun checkLocomotion(now: Long) {
        when (tracker.phase) {
            FlightPhase.FLUG -> {
                // Landing with immediately walking or running away: steps at low speed.
                val gnss = lastGnss ?: return
                if (gnss.groundSpeedMs >= params[Params.TAKEOFF_SPEED]) return
                val walk = motion.locomotion(now, now - params.ms(Params.STEP_WINDOW)) ?: return
                handle(tracker.land(walk.firstStepMs), now)
                escalation.locomotion(now, describe(walk))
            }
            FlightPhase.NACH_DEM_FLUG -> {
                if (!escalation.isMonitoring) return
                val flightEnd = tracker.flightEndMs ?: return
                if (SensorKind.BESCHLEUNIGUNG !in sensors.available && checkWalkingAway()) return
                motion.locomotion(now, flightEnd)?.let {
                    escalation.locomotion(now, describe(it))
                    return
                }
                motion.irregularSteps(now, flightEnd)?.let {
                    escalation.locomotion(now, "Irregular steps (e.g. gathering the wing): ${it.pairs} step pairs in ${fmt(it.windowS)} s")
                    return
                }
                checkLandingSteps(flightEnd)
            }
            FlightPhase.BEREIT -> Unit
        }
    }

    /** Steps from shortly before the end of flight on give a provisional all-clear (see [Escalation.stepsAfterLanding]). */
    private fun checkLandingSteps(flightEndMs: Long) {
        val steps = motion.stepTimes(flightEndMs - params.ms(Params.LANDING_STEP_WINDOW))
        if (steps.isEmpty()) return
        if (escalation.provisional || steps.size >= params[Params.LANDING_STEPS].toInt()) {
            escalation.stepsAfterLanding(steps.size, steps.last())
        }
    }

    /**
     * C4, base version without motion sensor: the first accurate position after the landing is the
     * reference; an accurate position at least [Params.MOVE_AWAY_DISTANCE] away gives the all-clear.
     */
    private fun checkWalkingAway(): Boolean {
        val gnss = lastGnss ?: return false
        if (gnss.horizontalAccuracyM > params[Params.MOVE_AWAY_ACCURACY]) return false
        val reference = landingFix ?: run { landingFix = gnss; return false }
        val distance = distanceM(reference, gnss)
        if (distance < params[Params.MOVE_AWAY_DISTANCE]) return false
        escalation.locomotion(gnss.tMs, "Walked ${fmt(distance)} m away from the landing point (GNSS, no motion sensor)")
        return true
    }

    private fun distanceM(a: GnssSample, b: GnssSample): Double {
        val metresPerDegree = 111_320.0
        val dy = (b.lat - a.lat) * metresPerDegree
        val dx = (b.lon - a.lon) * metresPerDegree * kotlin.math.cos(a.lat * kotlin.math.PI / 180.0)
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun describe(l: MotionAnalyzer.Locomotion) =
        "${if (l.running) "Running" else "Walking"}: ${l.steps} steps, ${fmt(l.cadenceHz)} Hz"

    private fun position(): Position? = lastGnss?.let {
        Position(it.lat, it.lon, it.altM, it.horizontalAccuracyM, it.tMs)
    }

    private companion object {
        /** How long GNSS ground speeds are kept for the evaluation at the end of flight (E6). */
        const val SPEED_MEMORY_MS = 120_000L

        /** E7 averages the vertical speed only over at least this many values. */
        const val MIN_VERTICAL_VALUES = 3
    }
}
