/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core

import org.accidetect.core.model.ActionResult
import org.accidetect.core.model.ClearReason
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.DetectionEvent.AlarmDelivered
import org.accidetect.core.model.DetectionEvent.AllClear
import org.accidetect.core.model.DetectionEvent.AllContactsTried
import org.accidetect.core.model.DetectionEvent.Alarm
import org.accidetect.core.model.DetectionEvent.AskPilot
import org.accidetect.core.model.DetectionEvent.ContactAcknowledged
import org.accidetect.core.model.DetectionEvent.FlightEnded
import org.accidetect.core.model.DetectionEvent.PhaseChanged
import org.accidetect.core.model.DetectionEvent.Siren
import org.accidetect.core.capabilities.Availability
import org.accidetect.core.capabilities.ModuleCatalog
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.Effect
import org.accidetect.core.model.SensorKind
import org.accidetect.core.report.TrackingJson
import org.accidetect.core.model.FlightPhase
import org.accidetect.core.model.PilotProfile
import org.accidetect.core.model.Sample
import org.accidetect.core.model.Suspicion
import org.accidetect.core.model.UserAction
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.params.Params
import org.accidetect.core.sim.SyntheticFlight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AcciDetectTest {

    /**
     * Plays back the samples. [react] is called AFTER each sample for new events and may send input
     * to the core (like an app).
     */
    private fun replay(
        samples: List<Sample>,
        contacts: Int = 2,
        react: (AcciDetect, DetectionEvent) -> Unit = { _, _ -> },
    ): List<DetectionEvent> {
        val events = mutableListOf<DetectionEvent>()
        val pending = mutableListOf<DetectionEvent>()
        val detector = AcciDetect(PilotProfile(Discipline.GLEITSCHIRM, contactCount = contacts), ParameterSet()) {
            events += it
            pending += it
        }
        for (sample in samples) {
            detector.onSample(sample)
            while (pending.isNotEmpty()) react(detector, pending.removeAt(0))
        }
        return events
    }

    private inline fun <reified T : DetectionEvent> List<DetectionEvent>.ofType(): List<T> = filterIsInstance<T>()

    @Test
    fun normalLandingWithWalking_clearsWithoutCheckBack() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).still(3.0).walk(30.0).samples())

        assertTrue(events.ofType<PhaseChanged>().any { it.phase == FlightPhase.FLUG }, "Launch not detected")
        assertEquals(ClearReason.GEHEN_ODER_RENNEN, events.ofType<AllClear>().single().reason)
        assertTrue(events.ofType<AskPilot>().isEmpty(), "Unnecessary check-back")
        assertTrue(events.ofType<Alarm>().isEmpty(), "Unnecessary alarm")
    }

    @Test
    fun hardImpactWithoutMovement_escalatesToAllContacts() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).impact(8.0).still(600.0).samples())

        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.HOCH, ended.suspicion)
        assertTrue(ended.reasons.any { it.scenarioId == "E1" })
        assertEquals(ended.flightEndMs + 90_000, ended.askAtMs)

        val ask = events.ofType<AskPilot>().single()
        val siren = events.ofType<Siren>().single()
        val alarms = events.ofType<Alarm>()
        assertEquals(listOf(0, 1), alarms.map { it.contactIndex })
        assertTrue(alarms.first().position != null, "Alarm without position")
        assertTrue((siren.tMs - ask.tMs) in 40_000L..40_100L)
        assertTrue((alarms[0].tMs - ask.tMs) in 60_000L..60_100L)
        assertTrue((alarms[1].tMs - alarms[0].tMs) in 180_000L..180_100L)
        assertEquals(1, events.ofType<AllContactsTried>().size)

        // Order of the levels
        val order = events.map { it::class }
        assertTrue(order.indexOf(FlightEnded::class) < order.indexOf(AskPilot::class))
        assertTrue(order.indexOf(AskPilot::class) < order.indexOf(Siren::class))
        assertTrue(order.indexOf(Siren::class) < order.indexOf(Alarm::class))
    }

    @Test
    fun unremarkableEndOfFlight_N1CheckBackAfterFiveMinutes() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).still(400.0).samples())

        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.KEINE, ended.suspicion)
        val ask = events.ofType<AskPilot>().single()
        assertTrue((ask.tMs - ended.flightEndMs) in 300_000L..300_100L)
        assertTrue(ask.reasons.any { it.scenarioId == "N1" })
    }

    @Test
    fun pilotOkDuringCheckBack_endsMonitoring() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).impact(8.0).still(300.0).samples()) { d, e ->
            if (e is AskPilot) d.onUserAction(UserAction.ImOk)
        }

        val clear = events.ofType<AllClear>().single()
        assertEquals(ClearReason.PILOT_OK, clear.reason)
        assertEquals(false, clear.revokeAlarm)
        assertTrue(events.ofType<Siren>().isEmpty())
        assertTrue(events.ofType<Alarm>().isEmpty())
    }

    @Test
    fun walkingDuringCountdown_clears() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).impact(8.0).still(110.0).walk(20.0).samples())

        assertEquals(1, events.ofType<AskPilot>().size)
        assertEquals(ClearReason.GEHEN_ODER_RENNEN, events.ofType<AllClear>().single().reason)
        assertTrue(events.ofType<Alarm>().isEmpty())
    }

    /** A few single steps (short acceleration peaks) with irregular pauses, too few for walking. */
    private fun SyntheticFlight.fewSteps(): SyntheticFlight =
        still(0.5).impact(2.0).still(0.7).impact(2.0).still(0.6).impact(2.0).still(0.8).impact(2.0).still(0.5).impact(2.0)

    @Test
    fun stepsAtLanding_areProvisionalAllClear_checkBackAfter60sWithoutSteps() {
        // Hard impact (E1, suspicion HIGH), then steps: provisional all-clear, check-back 60 s after the last step.
        val samples = SyntheticFlight().still(5.0).fly(120.0).impact(8.0).fewSteps().still(200.0).samples()
        val events = replay(samples)
        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.HOCH, ended.suspicion)
        assertTrue(ended.reasons.any { it.scenarioId == "C1" && "provisional" in it.text }, ended.reasons.toString())
        val ask = events.ofType<AskPilot>().single()
        val sinceEnd = ask.tMs - ended.flightEndMs
        assertTrue(sinceEnd in 60_000L..70_000L, "Check-back $sinceEnd ms after the end of flight")
    }

    @Test
    fun furtherStepAfterProvisionalAllClear_postponesCheckBack() {
        val samples = SyntheticFlight().still(5.0).fly(120.0).impact(8.0).fewSteps().still(50.0).impact(2.0).still(0.6).impact(2.0).still(200.0).samples()
        val events = replay(samples)
        val ended = events.ofType<FlightEnded>().single()
        val sinceEnd = events.ofType<AskPilot>().single().tMs - ended.flightEndMs
        assertTrue(sinceEnd in 110_000L..125_000L, "Check-back $sinceEnd ms after the end of flight")
    }

    @Test
    fun standingAfterLanding_thenWalking_noCheckBack() {
        // Even with a suspicion the pilot first stands for a while (harness, devices) and then walks off.
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).impact(8.0).still(60.0).walk(30.0).samples())

        assertEquals(Suspicion.HOCH, events.ofType<FlightEnded>().single().suspicion)
        assertTrue(events.ofType<AskPilot>().isEmpty(), "Check-back although the pilot walked off within the waiting time")
        assertEquals(ClearReason.GEHEN_ODER_RENNEN, events.ofType<AllClear>().single().reason)
    }

    @Test
    fun deliveredAlarm_reportsReassurance_andConfirmationStopsSequence() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).impact(8.0).still(600.0).samples()) { d, e ->
            if (e is Alarm && e.contactIndex == 0) d.onActionResult(ActionResult.AlarmDelivered(0))
            if (e is Alarm && e.contactIndex == 1) d.onActionResult(ActionResult.ContactAcknowledged(1))
        }

        assertEquals(1, events.ofType<AlarmDelivered>().size)
        assertEquals(1, events.ofType<ContactAcknowledged>().single().contactIndex)
        assertTrue(events.ofType<AllContactsTried>().isEmpty())
    }

    @Test
    fun swingingInTree_isNotWalking() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).swing(400.0).samples())

        assertEquals(1, events.ofType<AskPilot>().size)
        assertTrue(events.ofType<AllClear>().isEmpty(), "Swinging was wrongly counted as walking")
    }

    @Test
    fun newLaunchAfterLanding_clearsByFlying() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).still(30.0).fly(60.0).samples())

        assertEquals(ClearReason.FLIEGEN, events.ofType<AllClear>().single().reason)
        assertEquals(2, events.ofType<PhaseChanged>().count { it.phase == FlightPhase.FLUG })
    }

    @Test
    fun helpRequested_alarmsImmediately() {
        var asked = false
        val events = replay(SyntheticFlight().still(5.0).fly(60.0).samples(), contacts = 1) { d, e ->
            if (e is PhaseChanged && e.phase == FlightPhase.FLUG && !asked) {
                asked = true
                d.onUserAction(UserAction.NeedHelp)
            }
        }

        val alarm = events.ofType<Alarm>().single()
        assertEquals(0, alarm.contactIndex)
        assertTrue(alarm.reasons.any { it.scenarioId == "PILOT" })
    }

    @Test
    fun withoutContacts_alarmsBroadcastChannels() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).impact(8.0).still(200.0).samples(), contacts = 0)

        assertEquals(null, events.ofType<Alarm>().single().contactIndex)
        assertEquals(1, events.ofType<AllContactsTried>().size)
    }

    @Test
    fun parameterFile_isRead_andUnknownKeysRejected() {
        val params = ParameterSet.parse(
            """
            # example
            e1.aufprall.schwelle = 4.5   # g
            eskalation.countdown=45
            """.trimIndent(),
        )
        assertEquals(4.5, params[Params.IMPACT_G])
        assertEquals(45.0, params[Params.ASK_COUNTDOWN])
        assertEquals(Params.N1_TIMEOUT.default, params[Params.N1_TIMEOUT])

        assertFailsWith<IllegalArgumentException> { ParameterSet.parse("gibt.es.nicht = 1") }
        assertFailsWith<IllegalArgumentException> { ParameterSet.parse("e1.aufprall.schwelle = viel") }
    }

    @Test
    fun parameterDescription_canBeReadBack() {
        val original = ParameterSet(mapOf(Params.IMPACT_G.key to 5.5))
        val reparsed = ParameterSet.parse(original.describe())
        Params.all.forEach { assertEquals(original[it], reparsed[it], it.key) }
    }

    // --- Sensor combinations ----------------------------------------------------------------

    @Test
    fun minimum_isDetectedAndReportsMissingModules() {
        val events = replay(SyntheticFlight().still(10.0).samples())
        val changed = events.ofType<DetectionEvent.SensorsChanged>().last()
        assertEquals(setOf(SensorKind.GNSS, SensorKind.BESCHLEUNIGUNG, SensorKind.GYROSKOP), changed.sensors)
        assertTrue(changed.report.minimumMet)
        val m1 = changed.report.modules.single { it.module.id == "M1" }
        assertEquals(Availability.FEHLT_SENSOR, m1.availability)
        assertEquals(setOf(SensorKind.BAROMETER), m1.missingRequired)
    }

    @Test
    fun withoutGyro_belowMinimum_butImpactIsDetected() {
        val events = replay(SyntheticFlight(gyro = false).still(5.0).fly(120.0).impact(8.0).still(60.0).samples())
        assertTrue(!events.ofType<DetectionEvent.SensorsChanged>().last().report.minimumMet)
        assertEquals(Suspicion.HOCH, events.ofType<FlightEnded>().single().suspicion)
    }

    @Test
    fun withoutBarometer_noteInReasons() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).impact(8.0).still(60.0).samples())
        val reasons = events.ofType<FlightEnded>().single().reasons
        assertTrue(reasons.any { it.scenarioId == "M1" && it.effect == Effect.HINWEIS })
    }

    @Test
    fun withBarometer_hardTouchdownAmplifies() {
        val samples = SyntheticFlight(baro = true).still(5.0).fly(120.0).fly(10.0, verticalMs = -4.0)
            .still(60.0).samples()
        val ended = replay(samples).ofType<FlightEnded>().single()
        assertEquals(Suspicion.KEINE, ended.baseSuspicion)
        assertEquals(Suspicion.ERHOEHT, ended.suspicion)
        assertTrue(ended.reasons.any { it.scenarioId == "M1" && it.effect == Effect.VERSTAERKT })
    }

    @Test
    fun withBarometer_gentleTouchdownAttenuates_butHighStaysAtLeastElevated() {
        val soft = replay(SyntheticFlight(baro = true).still(5.0).fly(120.0, verticalMs = -0.3).still(60.0).samples())
            .ofType<FlightEnded>().single()
        assertEquals(Suspicion.NIEDRIG, soft.suspicion)

        val impact = replay(SyntheticFlight(baro = true).still(5.0).fly(120.0, verticalMs = -0.3).impact(8.0).still(60.0).samples())
            .ofType<FlightEnded>().single()
        assertEquals(Suspicion.HOCH, impact.baseSuspicion)
        assertEquals(Suspicion.ERHOEHT, impact.suspicion)
    }

    @Test
    fun withoutDoppler_endOfFlightWithRoughVerticalSpeed() {
        val events = replay(SyntheticFlight(doppler = false).still(5.0).fly(120.0).impact(8.0).still(60.0).samples())
        assertEquals(1, events.ofType<FlightEnded>().size)
    }

    @Test
    fun trackingJson_isValidJsonWithEscapes() {
        val json = TrackingJson.note("dévice \"1\"", 1, 0, "line\ntwo")
        assertEquals("""{"geraet":"dévice \"1\"","seq":1,"typ":"notiz","t":0,"text":"line\ntwo"}""", json)
    }

    @Test
    fun trackingJson_restartCarriesTheDisplayNameAndEndIsMarked() {
        assertEquals("""{"geraet":"d","seq":2,"typ":"neustart","t":5,"text":"Tracking started","name":"Roman D."}""",
            TrackingJson.restart("d", 2, 5, "Tracking started", " Roman D. "))
        assertEquals("""{"geraet":"d","seq":3,"typ":"neustart","t":5,"text":"App reset"}""", TrackingJson.restart("d", 3, 5, "App reset"))
        assertEquals("""{"geraet":"d","seq":4,"typ":"ende","t":6,"text":"Tracking ended"}""", TrackingJson.end("d", 4, 6, "Tracking ended"))
    }

    @Test
    fun catalogue_everyModuleHasALevelOrIsListed() {
        val matrix = ModuleCatalog.matrixMarkdown()
        ModuleCatalog.all.forEach { assertTrue(matrix.contains("| ${it.id} "), it.id) }
    }

    // --- Base version: GNSS only, no motion sensor ---------------------------------------------

    private fun List<Sample>.gnssOnly() = filter { it is org.accidetect.core.model.GnssSample }

    @Test
    fun baseVersion_walkingAwayFromTheLandingPoint_clears() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).still(30.0).walk(60.0).still(600.0).samples().gnssOnly())

        assertTrue(events.ofType<PhaseChanged>().any { it.phase == FlightPhase.FLUG }, "Launch not detected")
        val clear = events.ofType<AllClear>().single()
        assertEquals(ClearReason.GEHEN_ODER_RENNEN, clear.reason)
        assertTrue("landing point" in clear.detail, clear.detail)
        assertTrue(events.ofType<AskPilot>().isEmpty(), "Unnecessary check-back")
        val report = events.ofType<DetectionEvent.SensorsChanged>().last().report
        assertTrue(report.baseOnly)
        assertTrue(report.summary().startsWith("Base version"), report.summary())
    }

    @Test
    fun baseVersion_noMovement_asksAfterTheWaitingTimeWithoutSuspicion() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).still(700.0).samples().gnssOnly())

        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.KEINE, ended.suspicion)
        assertTrue(ended.reasons.any { it.scenarioId == "E1" && it.effect == Effect.HINWEIS }, "Note that E1 is not evaluated is missing")
        val ask = events.ofType<AskPilot>().single()
        val expected = ended.flightEndMs + ParameterSet().ms(Params.N1_TIMEOUT)
        assertTrue(kotlin.math.abs(ask.tMs - expected) <= 1_000, "Check-back at ${ask.tMs}, expected about $expected")
    }

    @Test
    fun baseVersion_standingAtTheLandingWithGnssNoise_isNoWalkingAway() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).still(250.0).samples().gnssOnly())
        assertTrue(events.ofType<AllClear>().isEmpty(), "Standing still must not count as walking away")
    }

    @Test
    fun strongSinkBeforeTheEndOfFlight_isE7Elevated() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).fly(20.0, speedMs = 3.0, verticalMs = -5.5).still(300.0).samples())

        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.ERHOEHT, ended.baseSuspicion)
        assertTrue(ended.reasons.any { it.scenarioId == "E7" && it.effect == Effect.BEGRUENDET }, ended.reasons.toString())
    }

    @Test
    fun normalApproach_isNoE7() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0, verticalMs = -1.5).still(300.0).samples())
        assertTrue(events.ofType<FlightEnded>().single().reasons.none { it.scenarioId == "E7" })
    }

    // --- Irregular steps after landing ---------------------------------------------------------

    @Test
    fun gatheringWingWithIrregularSteps_clears() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).still(20.0).gatherWing(40.0).still(600.0).samples())
        val clear = events.ofType<AllClear>().single()
        assertEquals(ClearReason.GEHEN_ODER_RENNEN, clear.reason)
        assertTrue(events.ofType<AskPilot>().isEmpty(), "Unnecessary check-back")
    }

    @Test
    fun swingingInTreeAtOneHertz_isNotWalking() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).swing(400.0, frequencyHz = 1.0).samples())
        assertTrue(events.ofType<AllClear>().isEmpty(), "Swinging counted as steps")
        assertTrue(events.ofType<AskPilot>().isNotEmpty())
    }

    // --- F1 Spiral -------------------------------------------------------------------------

    @Test
    fun spiralNotRecovered_isF1High() {
        val events = replay(SyntheticFlight().still(5.0).fly(60.0).spiral(10.0).still(400.0).samples())
        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.HOCH, ended.baseSuspicion)
        val f1 = ended.reasons.single { it.scenarioId == "F1" && it.effect == Effect.BEGRUENDET }
        assertTrue("Spiral" in f1.text && "ground spirals" in f1.text, f1.text)
        assertTrue(events.ofType<AskPilot>().isNotEmpty())
    }

    @Test
    fun uncontrolledRotationWithoutLoad_isNamedAsSuch() {
        val events = replay(SyntheticFlight().still(5.0).fly(60.0).spiral(8.0, turnRateDegS = 200.0, loadG = 1.1).still(60.0).samples())
        val f1 = events.ofType<FlightEnded>().single().reasons.single { it.scenarioId == "F1" }
        assertTrue("Uncontrolled rotation" in f1.text, f1.text)
    }

    @Test
    fun spiralRecovered_isNoSuspicion() {
        val events = replay(SyntheticFlight().still(5.0).fly(60.0).spiral(10.0).fly(60.0).still(60.0).samples())
        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.KEINE, ended.baseSuspicion)
        assertTrue(ended.reasons.none { it.scenarioId == "F1" })
    }

    @Test
    fun cockpitFallingAfterTouchdown_isNoF1() {
        // Soft landing, the pilot stands up, the cockpit falls forward and swings (30 Dec 2026).
        // The rotation starts about 1 s after the touchdown, inside the former 2 s tolerance.
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).still(1.0)
            .spiral(5.0, turnRateDegS = 246.0, loadG = 1.2, speedMs = 0.2, verticalMs = 0.0).still(60.0).samples())
        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.KEINE, ended.baseSuspicion)
        assertTrue(ended.reasons.none { it.scenarioId == "F1" }, ended.reasons.toString())
    }

    @Test
    fun gyroscopeOnlyNeededInFlight_switchedOffGyroStaysAvailable() {
        var sensors: Set<SensorKind> = emptySet()
        val detector = AcciDetect(PilotProfile(Discipline.GLEITSCHIRM, contactCount = 0), ParameterSet()) {
            if (it is DetectionEvent.SensorsChanged) sensors = it.sensors
        }
        val ground = SyntheticFlight().still(10.0).samples()
        ground.forEach(detector::onSample)
        assertTrue(!detector.gyroscopeNeeded, "Gyroscope needed on the ground although it has delivered data")

        // The app switches the gyroscope off: it stays in the capability overview.
        val off = SyntheticFlight(startMs = ground.last().tMs + 20, gyro = false).still(30.0).samples()
        off.forEach(detector::onSample)
        assertTrue(SensorKind.GYROSKOP in sensors, sensors.toString())

        // After the launch it is needed again.
        SyntheticFlight(startMs = off.last().tMs + 20).fly(30.0).samples().forEach(detector::onSample)
        assertTrue(detector.gyroscopeNeeded, "Gyroscope not needed in flight")
        assertTrue(SensorKind.GYROSKOP in sensors, sensors.toString())
    }

    @Test
    fun cockpitFlappingBeforeTouchdown_isNoF1() {
        // Pilot out of the harness before the landing: the cockpit tips forward and flaps back and forth.
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).flap(8.0).still(60.0).samples())
        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.KEINE, ended.baseSuspicion)
        assertTrue(ended.reasons.none { it.scenarioId == "F1" }, ended.reasons.toString())
    }

    @Test
    fun withoutGyro_F1NotEvaluated_butSpiralIntoTheGroundIsE7() {
        val events = replay(SyntheticFlight(gyro = false).still(5.0).fly(60.0).spiral(10.0).still(60.0).samples())
        val ended = events.ofType<FlightEnded>().single()
        // Without gyroscope the rotation is not seen, but the strong sink right before the end of flight is.
        assertEquals(Suspicion.ERHOEHT, ended.baseSuspicion)
        assertTrue(ended.reasons.any { it.scenarioId == "F1" && it.effect == Effect.HINWEIS })
        assertTrue(ended.reasons.any { it.scenarioId == "E7" && it.effect == Effect.BEGRUENDET })
    }

    @Test
    fun withBarometer_recoveredSpiralCloseToLandingPoint_isF1() {
        val flight = { baro: Boolean ->
            SyntheticFlight(baro = baro).still(5.0).fly(60.0).spiral(8.0).fly(20.0, verticalMs = -0.5).still(60.0).samples()
        }
        val withBaro = replay(flight(true)).ofType<FlightEnded>().single()
        assertEquals(Suspicion.HOCH, withBaro.baseSuspicion)
        assertTrue(withBaro.reasons.any { it.scenarioId == "F1" && "above the landing point" in it.text })

        val withoutBaro = replay(flight(false)).ofType<FlightEnded>().single()
        assertEquals(Suspicion.KEINE, withoutBaro.baseSuspicion)
    }

    // --- E6 Tumble or fall on the ground ----------------------------------------------------

    @Test
    fun impactWhileStillFast_withoutRotation_isE6() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).impact(5.0).still(60.0).samples())
        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.HOCH, ended.baseSuspicion)
        assertTrue(ended.reasons.any { it.scenarioId == "E6" && it.effect == Effect.BEGRUENDET }, ended.reasons.toString())
        assertTrue(ended.reasons.none { it.scenarioId == "E1" || it.scenarioId == "F1" })
    }

    @Test
    fun impactAfterStandingStill_isNoE6() {
        val events = replay(SyntheticFlight().still(5.0).fly(120.0).still(6.0).impact(5.0).still(60.0).samples())
        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.KEINE, ended.baseSuspicion)
        assertTrue(ended.reasons.none { it.scenarioId == "E6" }, ended.reasons.toString())
    }

    // --- E5 Launch accident ----------------------------------------------------------------

    @Test
    fun takeoffRunThenImpactAndLyingStill_isE5() {
        val events = replay(SyntheticFlight().still(5.0).run(6.0).impact(5.0).still(200.0).samples())
        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.HOCH, ended.baseSuspicion)
        assertTrue(ended.reasons.single().scenarioId == "E5")
        assertTrue(events.ofType<AskPilot>().isNotEmpty())
        assertTrue(events.ofType<Alarm>().isNotEmpty())
    }

    @Test
    fun takeoffRunThenImpactThenWalking_clears() {
        val events = replay(SyntheticFlight().still(5.0).run(6.0).impact(5.0).still(3.0).walk(20.0).samples())
        assertTrue(events.ofType<FlightEnded>().single().reasons.any { it.scenarioId == "E5" })
        assertEquals(ClearReason.GEHEN_ODER_RENNEN, events.ofType<AllClear>().single().reason)
        assertTrue(events.ofType<AskPilot>().isEmpty())
    }

    @Test
    fun takeoffRunThenNormalFlight_noE5() {
        val events = replay(SyntheticFlight().still(5.0).run(6.0).fly(120.0).still(3.0).walk(30.0).samples())
        assertTrue(events.ofType<FlightEnded>().none { r -> r.reasons.any { it.scenarioId == "E5" } })
        assertTrue(events.ofType<AskPilot>().isEmpty())
    }

    @Test
    fun shortFlightEndingWithImpact_isE5() {
        val events = replay(SyntheticFlight().still(5.0).fly(30.0).impact(4.5).still(200.0).samples())
        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.HOCH, ended.baseSuspicion)
        assertTrue(ended.reasons.any { it.scenarioId == "E5" && "Short flight" in it.text })
        assertTrue(ended.reasons.none { it.scenarioId == "E1" && it.effect == Effect.BEGRUENDET }, "4.5 g is below the E1 threshold")
    }
}
