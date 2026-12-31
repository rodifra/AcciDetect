/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.replay

import org.accidetect.core.model.ActionResult
import org.accidetect.core.model.BaroSample
import org.accidetect.core.model.GnssSample
import org.accidetect.core.model.ImuSample
import org.accidetect.core.model.Sample
import org.accidetect.core.model.UserAction
import org.accidetect.core.report.Igc
import org.accidetect.core.report.IgcWriter
import java.io.File

/** One line in the log: sample, pilot input or app feedback. */
sealed interface LogEntry {
    val tMs: Long

    data class Data(val sample: Sample) : LogEntry {
        override val tMs: Long get() = sample.tMs
    }

    data class Action(override val tMs: Long, val action: UserAction) : LogEntry

    data class Result(override val tMs: Long, val result: ActionResult) : LogEntry
}

/**
 * Recordings of the test app: IGC files (docs/IGC_Format.md) and the CSV format of version 0.1:
 *
 * ```
 * # t_ms,TYPE,values…
 * 1767225600000,IMU,ax,ay,az[,gx,gy,gz]          m/s², rad/s
 * 1767225600000,GNSS,lat,lon,alt,speed,vs,acc     alt and vs may be empty
 * 1767225600000,BARO,hpa
 * 1767225600000,ACTION,IM_OK|NEED_HELP|END_FLIGHT
 * 1767225600000,RESULT,ALARM_DELIVERED,0          empty index = broadcast
 * 1767225600000,RESULT,CONTACT_ACK,1
 * ```
 */
object LogFormat {

    fun read(file: File): List<LogEntry> =
        if (file.extension.equals("igc", ignoreCase = true)) readIgc(file.readLines(Charsets.ISO_8859_1)) else read(file.readLines())

    private fun readIgc(lines: List<String>): List<LogEntry> {
        val flight = Igc.read(lines)
        val inputs = flight.notes.filter { it.text.startsWith("ACTION,") || it.text.startsWith("RESULT,") }
            // A reset or stopping the app ends an alarm like "I'm OK".
            .map { n -> parse("${n.tMs},${n.text.replace("ACTION,RESET", "ACTION,IM_OK").replace("ACTION,STOP", "ACTION,IM_OK")}".split(',')) }
        return (flight.samples.map { LogEntry.Data(it) } + inputs).sortedBy { it.tMs }
    }

    fun writeIgc(samples: List<Sample>, target: File) = target.bufferedWriter(Charsets.US_ASCII).use { out ->
        val igc = IgcWriter(samples.first().tMs, glider = "SIMULATION", baro = samples.any { it is BaroSample },
            gyro = samples.any { it is ImuSample && it.gx != null }) { out.write(it + "\r\n") }
        samples.forEach(igc::add)
    }

    fun read(lines: List<String>): List<LogEntry> = lines.mapIndexedNotNull { index, raw ->
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) return@mapIndexedNotNull null
        try {
            parse(line.split(',').map { it.trim() })
        } catch (e: RuntimeException) {
            throw IllegalArgumentException("Line ${index + 1}: ${e.message} – \"$line\"", e)
        }
    }.sortedBy { it.tMs }

    private fun parse(f: List<String>): LogEntry {
        val t = f[0].toLong()
        return when (f[1].uppercase()) {
            "IMU" -> LogEntry.Data(
                ImuSample(t, f[2].toDouble(), f[3].toDouble(), f[4].toDouble(),
                    f.getOrNull(5)?.toDoubleOrNull(), f.getOrNull(6)?.toDoubleOrNull(), f.getOrNull(7)?.toDoubleOrNull()),
            )
            "GNSS" -> LogEntry.Data(
                GnssSample(t, f[2].toDouble(), f[3].toDouble(), f[4].toDoubleOrNull(),
                    f[5].toDouble(), f[6].toDoubleOrNull(), f[7].toDouble()),
            )
            "BARO" -> LogEntry.Data(BaroSample(t, f[2].toDouble()))
            "ACTION" -> LogEntry.Action(
                t,
                when (f[2].uppercase()) {
                    "IM_OK" -> UserAction.ImOk
                    "NEED_HELP" -> UserAction.NeedHelp
                    "END_FLIGHT" -> UserAction.EndFlight
                    else -> error("Unknown action '${f[2]}'")
                },
            )
            "RESULT" -> LogEntry.Result(
                t,
                when (f[2].uppercase()) {
                    "ALARM_DELIVERED" -> ActionResult.AlarmDelivered(f.getOrNull(3)?.toIntOrNull())
                    "CONTACT_ACK" -> ActionResult.ContactAcknowledged(f[3].toInt())
                    else -> error("Unknown result '${f[2]}'")
                },
            )
            else -> error("Unknown type '${f[1]}'")
        }
    }
}
