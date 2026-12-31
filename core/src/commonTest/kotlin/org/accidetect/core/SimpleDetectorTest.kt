/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core

import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.GnssSample
import org.accidetect.core.model.PilotProfile
import org.accidetect.core.model.Sample
import org.accidetect.core.sim.SyntheticFlight
import org.accidetect.core.simple.SafetyLevel
import org.accidetect.core.simple.SafetyResult
import org.accidetect.core.simple.SimpleDetector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SimpleDetectorTest {

    private fun run(samples: List<Sample>, react: (SimpleDetector, SafetyResult) -> Unit = { _, _ -> }): List<SafetyResult> {
        val results = mutableListOf<SafetyResult>()
        val detector = SimpleDetector { results += it }
        var seen = 0
        for (s in samples) {
            detector.onSample(s)
            while (seen < results.size) react(detector, results[seen++])
        }
        return results
    }

    private val crash = SyntheticFlight().still(10.0).fly(120.0).impact(8.0).still(600.0).samples()

    @Test
    fun crash_endsInOneLastingSuspicion() {
        val results = run(crash)
        assertEquals(
            listOf(SafetyLevel.NOT_READY, SafetyLevel.NORMAL, SafetyLevel.NORMAL, SafetyLevel.WATCH, SafetyLevel.CRITICAL_SUSPECT),
            results.map { it.level },
        )
        assertEquals(listOf(false, false, true, false, false), results.map { it.flying })
        assertNotNull(results.last().position)
        assertTrue(results.last().reasons.isNotEmpty())
    }

    @Test
    fun suspicion_comesAtTheSameMomentAsInTheFullCore() {
        var ask: Long? = null
        val core = AcciDetect(PilotProfile(Discipline.GLEITSCHIRM, contactCount = 2)) {
            if (it is DetectionEvent.AskPilot) ask = it.tMs
        }
        crash.forEach(core::onSample)
        assertEquals(ask, run(crash).single { it.level == SafetyLevel.CRITICAL_SUSPECT }.timeMs)
    }

    @Test
    fun normalLanding_isWatchedAndCleared() {
        val results = run(SyntheticFlight().still(10.0).fly(120.0).still(30.0).walk(30.0).still(600.0).samples())
        assertTrue(results.none { it.level == SafetyLevel.CRITICAL_SUSPECT })
        assertTrue(results.any { it.level == SafetyLevel.WATCH })
        assertEquals(SafetyLevel.NORMAL, results.last().level)
        assertTrue(results.last().reasons.isNotEmpty(), "The all-clear must say why")
    }

    @Test
    fun imOk_endsTheSuspicion() {
        val results = run(crash) { d, r -> if (r.level == SafetyLevel.CRITICAL_SUSPECT) d.imOk() }
        assertEquals(SafetyLevel.NORMAL, results.last().level)
        assertEquals(1, results.count { it.level == SafetyLevel.CRITICAL_SUSPECT })
    }

    @Test
    fun secondFlight_isDetectedAfterASuspicion() {
        val results = run(SyntheticFlight().still(10.0).fly(120.0).impact(8.0).still(300.0)
            .fly(120.0).impact(8.0).still(300.0).samples())
        assertEquals(2, results.count { it.level == SafetyLevel.CRITICAL_SUSPECT })
    }

    @Test
    fun withoutGnss_isNeverReportedAsOk() {
        val results = run(SyntheticFlight().still(60.0).samples().filter { it !is GnssSample })
        assertEquals(listOf(SafetyLevel.NOT_READY), results.map { it.level }.distinct())
        assertTrue(results.first().reasons.isNotEmpty())
    }

    @Test
    fun withGnssOnly_runsTheBaseVersionAndSaysSo() {
        val results = run(SyntheticFlight().still(60.0).samples().filter { it is GnssSample })
        val normal = results.last()
        assertEquals(SafetyLevel.NORMAL, normal.level)
        assertTrue(normal.reasons.single().startsWith("Base version"), normal.reasons.toString())
    }
}
