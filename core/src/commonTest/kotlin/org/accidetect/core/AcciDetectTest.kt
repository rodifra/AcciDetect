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
     * Spielt die Messwerte ab. [react] wird NACH jedem Messwert für neue Ereignisse aufgerufen und
     * darf dabei Eingaben an den Kern machen (wie eine App).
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
    fun normaleLandungMitGehen_entwarntOhneRueckfrage() {
        val events = replay(SyntheticFlight().stillstand(5.0).flug(120.0).stillstand(3.0).gehen(30.0).samples())

        assertTrue(events.ofType<PhaseChanged>().any { it.phase == FlightPhase.FLUG }, "Start nicht erkannt")
        assertEquals(ClearReason.GEHEN_ODER_RENNEN, events.ofType<AllClear>().single().reason)
        assertTrue(events.ofType<AskPilot>().isEmpty(), "Unnötige Rückfrage")
        assertTrue(events.ofType<Alarm>().isEmpty(), "Unnötiger Alarm")
    }

    @Test
    fun harterAufprallOhneBewegung_eskaliertBisZuAllenKontakten() {
        val events = replay(SyntheticFlight().stillstand(5.0).flug(120.0).aufprall(8.0).stillstand(600.0).samples())

        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.HOCH, ended.suspicion)
        assertTrue(ended.reasons.any { it.scenarioId == "E1" })
        assertEquals(ended.flightEndMs + 20_000, ended.askAtMs)

        val ask = events.ofType<AskPilot>().single()
        val siren = events.ofType<Siren>().single()
        val alarms = events.ofType<Alarm>()
        assertEquals(listOf(0, 1), alarms.map { it.contactIndex })
        assertTrue(alarms.first().position != null, "Alarm ohne Position")
        assertTrue((siren.tMs - ask.tMs) in 40_000L..40_100L)
        assertTrue((alarms[0].tMs - ask.tMs) in 60_000L..60_100L)
        assertTrue((alarms[1].tMs - alarms[0].tMs) in 180_000L..180_100L)
        assertEquals(1, events.ofType<AllContactsTried>().size)

        // Reihenfolge der Stufen
        val order = events.map { it::class }
        assertTrue(order.indexOf(FlightEnded::class) < order.indexOf(AskPilot::class))
        assertTrue(order.indexOf(AskPilot::class) < order.indexOf(Siren::class))
        assertTrue(order.indexOf(Siren::class) < order.indexOf(Alarm::class))
    }

    @Test
    fun unauffaelligesFlugende_N1RueckfrageNachFuenfMinuten() {
        val events = replay(SyntheticFlight().stillstand(5.0).flug(120.0).stillstand(400.0).samples())

        val ended = events.ofType<FlightEnded>().single()
        assertEquals(Suspicion.KEINE, ended.suspicion)
        val ask = events.ofType<AskPilot>().single()
        assertTrue((ask.tMs - ended.flightEndMs) in 300_000L..300_100L)
        assertTrue(ask.reasons.any { it.scenarioId == "N1" })
    }

    @Test
    fun pilotOkWaehrendRueckfrage_beendetUeberwachung() {
        val events = replay(SyntheticFlight().stillstand(5.0).flug(120.0).aufprall(8.0).stillstand(300.0).samples()) { d, e ->
            if (e is AskPilot) d.onUserAction(UserAction.ImOk)
        }

        val clear = events.ofType<AllClear>().single()
        assertEquals(ClearReason.PILOT_OK, clear.reason)
        assertEquals(false, clear.revokeAlarm)
        assertTrue(events.ofType<Siren>().isEmpty())
        assertTrue(events.ofType<Alarm>().isEmpty())
    }

    @Test
    fun gehenWaehrendCountdown_entwarnt() {
        val events = replay(SyntheticFlight().stillstand(5.0).flug(120.0).aufprall(8.0).stillstand(40.0).gehen(20.0).samples())

        assertEquals(1, events.ofType<AskPilot>().size)
        assertEquals(ClearReason.GEHEN_ODER_RENNEN, events.ofType<AllClear>().single().reason)
        assertTrue(events.ofType<Alarm>().isEmpty())
    }

    @Test
    fun zugestellterAlarm_meldetBeruhigung_undBestaetigungStopptAbfolge() {
        val events = replay(SyntheticFlight().stillstand(5.0).flug(120.0).aufprall(8.0).stillstand(600.0).samples()) { d, e ->
            if (e is Alarm && e.contactIndex == 0) d.onActionResult(ActionResult.AlarmDelivered(0))
            if (e is Alarm && e.contactIndex == 1) d.onActionResult(ActionResult.ContactAcknowledged(1))
        }

        assertEquals(1, events.ofType<AlarmDelivered>().size)
        assertEquals(1, events.ofType<ContactAcknowledged>().single().contactIndex)
        assertTrue(events.ofType<AllContactsTried>().isEmpty())
    }

    @Test
    fun pendelnImBaum_istKeinGehen() {
        val events = replay(SyntheticFlight().stillstand(5.0).flug(120.0).pendeln(400.0).samples())

        assertEquals(1, events.ofType<AskPilot>().size)
        assertTrue(events.ofType<AllClear>().isEmpty(), "Pendeln wurde fälschlich als Gehen gewertet")
    }

    @Test
    fun erneuterStartNachLandung_entwarntDurchFliegen() {
        val events = replay(SyntheticFlight().stillstand(5.0).flug(120.0).stillstand(30.0).flug(60.0).samples())

        assertEquals(ClearReason.FLIEGEN, events.ofType<AllClear>().single().reason)
        assertEquals(2, events.ofType<PhaseChanged>().count { it.phase == FlightPhase.FLUG })
    }

    @Test
    fun hilfeAngefordert_alarmiertSofort() {
        var asked = false
        val events = replay(SyntheticFlight().stillstand(5.0).flug(60.0).samples(), contacts = 1) { d, e ->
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
    fun ohneKontakte_alarmiertRundrufKanaele() {
        val events = replay(SyntheticFlight().stillstand(5.0).flug(120.0).aufprall(8.0).stillstand(200.0).samples(), contacts = 0)

        assertEquals(null, events.ofType<Alarm>().single().contactIndex)
        assertEquals(1, events.ofType<AllContactsTried>().size)
    }

    @Test
    fun parameterDatei_wirdGelesen_undUnbekannteSchluesselAbgelehnt() {
        val params = ParameterSet.parse(
            """
            # Beispiel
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
    fun parameterBeschreibung_istWiederEinlesbar() {
        val original = ParameterSet(mapOf(Params.IMPACT_G.key to 5.5))
        val reparsed = ParameterSet.parse(original.describe())
        Params.all.forEach { assertEquals(original[it], reparsed[it], it.key) }
    }

    // --- Sensorkombinationen ------------------------------------------------------------------

    @Test
    fun minimum_wirdErkanntUndMeldetFehlendeBausteine() {
        val events = replay(SyntheticFlight().stillstand(10.0).samples())
        val changed = events.ofType<DetectionEvent.SensorsChanged>().last()
        assertEquals(setOf(SensorKind.GNSS, SensorKind.BESCHLEUNIGUNG, SensorKind.GYROSKOP), changed.sensors)
        assertTrue(changed.report.minimumMet)
        val m1 = changed.report.modules.single { it.module.id == "M1" }
        assertEquals(Availability.FEHLT_SENSOR, m1.availability)
        assertEquals(setOf(SensorKind.BAROMETER), m1.missingRequired)
    }

    @Test
    fun ohneGyro_unterMinimum_aberAufprallWirdErkannt() {
        val events = replay(SyntheticFlight(gyro = false).stillstand(5.0).flug(120.0).aufprall(8.0).stillstand(60.0).samples())
        assertTrue(!events.ofType<DetectionEvent.SensorsChanged>().last().report.minimumMet)
        assertEquals(Suspicion.HOCH, events.ofType<FlightEnded>().single().suspicion)
    }

    @Test
    fun ohneBarometer_hinweisInDerBegruendung() {
        val events = replay(SyntheticFlight().stillstand(5.0).flug(120.0).aufprall(8.0).stillstand(60.0).samples())
        val reasons = events.ofType<FlightEnded>().single().reasons
        assertTrue(reasons.any { it.scenarioId == "M1" && it.effect == Effect.HINWEIS })
    }

    @Test
    fun mitBarometer_hartesAufsetzenVerstaerkt() {
        val samples = SyntheticFlight(baro = true).stillstand(5.0).flug(120.0).flug(10.0, verticalMs = -4.0)
            .stillstand(60.0).samples()
        val ended = replay(samples).ofType<FlightEnded>().single()
        assertEquals(Suspicion.KEINE, ended.baseSuspicion)
        assertEquals(Suspicion.ERHOEHT, ended.suspicion)
        assertTrue(ended.reasons.any { it.scenarioId == "M1" && it.effect == Effect.VERSTAERKT })
    }

    @Test
    fun mitBarometer_sanftesAufsetzenSchwaechtAb_aberHochBleibtMindestensErhoeht() {
        val soft = replay(SyntheticFlight(baro = true).stillstand(5.0).flug(120.0, verticalMs = -0.3).stillstand(60.0).samples())
            .ofType<FlightEnded>().single()
        assertEquals(Suspicion.NIEDRIG, soft.suspicion)

        val impact = replay(SyntheticFlight(baro = true).stillstand(5.0).flug(120.0, verticalMs = -0.3).aufprall(8.0).stillstand(60.0).samples())
            .ofType<FlightEnded>().single()
        assertEquals(Suspicion.HOCH, impact.baseSuspicion)
        assertEquals(Suspicion.ERHOEHT, impact.suspicion)
    }

    @Test
    fun ohneDoppler_flugendeMitGroberVertikalgeschwindigkeit() {
        val events = replay(SyntheticFlight(doppler = false).stillstand(5.0).flug(120.0).aufprall(8.0).stillstand(60.0).samples())
        assertEquals(1, events.ofType<FlightEnded>().size)
    }

    @Test
    fun trackingJson_istGueltigesJsonMitEscapes() {
        val json = TrackingJson.note("gerät \"1\"", 1, 0, "Zeile\nzwei")
        assertEquals("""{"geraet":"gerät \"1\"","seq":1,"typ":"notiz","t":0,"text":"Zeile\nzwei"}""", json)
    }

    @Test
    fun katalog_jederBausteinHatEineStufeOderIstAusgewiesen() {
        val matrix = ModuleCatalog.matrixMarkdown()
        ModuleCatalog.all.forEach { assertTrue(matrix.contains("| ${it.id} "), it.id) }
    }
}
