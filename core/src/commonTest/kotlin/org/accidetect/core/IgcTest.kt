/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core

import org.accidetect.core.model.BaroSample
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.GnssSample
import org.accidetect.core.model.ImuSample
import org.accidetect.core.model.PilotProfile
import org.accidetect.core.model.Sample
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.report.Igc
import org.accidetect.core.report.IgcWriter
import org.accidetect.core.sim.SyntheticFlight
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IgcTest {
    /** 21 December 2026, 12:00:00 UTC */
    private val noon = 1_797_854_400_000L

    private fun write(samples: List<Sample>, start: Long = noon, gyro: Boolean = true, baro: Boolean = true): List<String> {
        val lines = mutableListOf<String>()
        val writer = IgcWriter(start, pilot = "Zoë Müller", device = "Phone", gyro = gyro, baro = baro) { lines += it }
        samples.forEach(writer::add)
        return lines
    }

    @Test fun recordsHaveTheRequiredForm() {
        val lines = write(listOf(
            BaroSample(noon, 1013.25),
            ImuSample(noon + 20, 0.0, -9.80665, 19.6133, 0.0, null, -1.0),
            GnssSample(noon + 250, 46.5, -7.25, 1234.4, 10.0, null, 4.0),
        ))
        assertEquals("AXYYACCIDT", lines.first())
        assertTrue("HFDTEDATE:211226,01" in lines)
        assertTrue("HFPLTPILOTINCHARGE:Zoe Mueller" in lines, lines.toString())
        assertTrue("J080810TDS1116ACX1722ACY2328ACZ2934ANX3540ANY4146ANZ4752XXP" in lines, lines.toString())
        assertEquals("K120000" + "020" + "000000" + "-01000" + "002000" + "000000" + "999999" + "-00573" + "101325",
            lines.single { it.startsWith("K") })
        assertEquals("B120000" + "4630000N" + "00715000W" + "A" + "00000" + "01234" + "008" + "250" + "00" + "00" + "03600" + "0224",
            lines.single { it.startsWith("B") })
        assertTrue(lines.all { it.length <= 99 && it.all { c -> c in ' '..'}' } })
    }

    @Test fun replayFromTheFileGivesTheSameResult() {
        for (gyro in listOf(true, false)) for (baro in listOf(true, false)) {
            // Shortly before midnight UTC, so that the date changes during the flight.
            val samples = SyntheticFlight(startMs = noon + 43_200_000 - 60_000, gyro = gyro, baro = baro, doppler = false)
                .still(5.0).fly(120.0).impact(8.0).still(300.0).samples()
            val back = Igc.read(write(samples, samples.first().tMs, gyro, baro)).samples
            assertEquals(samples.filterIsInstance<ImuSample>().map { it.tMs }, back.filterIsInstance<ImuSample>().map { it.tMs })
            val expected = events(samples)
            val actual = events(back)
            assertEquals(expected.map { it.first }, actual.map { it.first }, "gyro=$gyro baro=$baro")
            expected.zip(actual).forEach { (e, a) -> assertTrue(abs(e.second - a.second) <= 1000, "$e / $a") }
            assertTrue(actual.any { it.first == "Alarm" })
        }
    }

    /** Kind and time of every event. */
    private fun events(samples: List<Sample>): List<Pair<String?, Long>> {
        val out = mutableListOf<Pair<String?, Long>>()
        val core = AcciDetect(PilotProfile(Discipline.GLEITSCHIRM, contactCount = 1), ParameterSet()) { e: DetectionEvent ->
            out += e::class.simpleName to e.tMs
        }
        samples.forEach(core::onSample)
        return out
    }

    @Test fun valuesSurviveWritingAndReading() {
        val fix = GnssSample(noon + 123, -33.1234567, 151.7654321, null, 12.34, null, 7.5)
        val imu = ImuSample(noon + 140, -150.0, 3.3, 9.81, 0.5, -3.0, null)
        val back = Igc.read(write(listOf(fix, imu)))
        val f = back.samples.filterIsInstance<GnssSample>().single()
        assertEquals(fix.tMs, f.tMs)
        assertTrue(abs(f.lat - fix.lat) < 2e-7 && abs(f.lon - fix.lon) < 2e-7)
        assertNull(f.altM)
        assertTrue(abs(f.groundSpeedMs - 12.34) < 0.01)
        assertEquals(7.5, f.horizontalAccuracyM)
        val i = back.samples.filterIsInstance<ImuSample>().single()
        assertTrue(abs(i.ax + 150.0) < 0.01 && abs(i.ay - 3.3) < 0.01 && abs(i.gy!! + 3.0) < 0.002)
        assertNull(i.gz)
    }

    @Test fun notesAreKept() {
        val lines = mutableListOf<String>()
        IgcWriter(noon) { lines += it }.note(noon + 5_678, "ACTION,IM_OK")
        val note = Igc.read(lines).notes.single()
        assertEquals(noon + 5_678 to "ACTION,IM_OK", note.tMs to note.text)
    }

    @Test fun filesOfOtherRecorders() {
        val flight = Igc.read(listOf("AXCTabc", "HFDTE010320", "I023638FXA3940SIU",
            "B2359594630000N00800000EA010000105000510", "B0000014630000N00800020EA010000105000510", "K235959123"))
        val fixes = flight.samples.filterIsInstance<GnssSample>()
        assertEquals(2, fixes.size)
        assertEquals(2_000, fixes[1].tMs - fixes[0].tMs)
        assertEquals(1050.0, fixes[1].altM)
        assertTrue(fixes[1].groundSpeedMs in 12.0..14.0, fixes[1].toString())
        assertTrue(flight.samples.filterIsInstance<BaroSample>().first().pressureHpa in 898.0..900.0)
        assertFailsWith<IllegalArgumentException> { Igc.read(listOf("no igc")) }
    }
}
