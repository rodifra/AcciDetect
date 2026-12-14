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

/** Eine Zeile im Log: Messwert, Eingabe des Piloten oder Rückmeldung der App. */
sealed interface LogEntry {
    val tMs: Long

    data class Data(val sample: Sample) : LogEntry {
        override val tMs: Long get() = sample.tMs
    }

    data class Action(override val tMs: Long, val action: UserAction) : LogEntry

    data class Result(override val tMs: Long, val result: ActionResult) : LogEntry
}

/**
 * Einfaches CSV-Logformat (Entwurf, wird mit der Community festgelegt):
 *
 * ```
 * # t_ms,TYP,werte…
 * 1767225600000,IMU,ax,ay,az[,gx,gy,gz]          m/s², rad/s
 * 1767225600000,GNSS,lat,lon,alt,speed,vs,acc     alt und vs dürfen leer sein
 * 1767225600000,BARO,hpa
 * 1767225600000,ACTION,IM_OK|NEED_HELP|END_FLIGHT
 * 1767225600000,RESULT,ALARM_DELIVERED,0          Index leer = Rundruf
 * 1767225600000,RESULT,CONTACT_ACK,1
 * ```
 */
object LogFormat {

    fun read(lines: List<String>): List<LogEntry> = lines.mapIndexedNotNull { index, raw ->
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) return@mapIndexedNotNull null
        try {
            parse(line.split(',').map { it.trim() })
        } catch (e: RuntimeException) {
            throw IllegalArgumentException("Zeile ${index + 1}: ${e.message} – \"$line\"", e)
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
                    else -> error("Unbekannte Aktion '${f[2]}'")
                },
            )
            "RESULT" -> LogEntry.Result(
                t,
                when (f[2].uppercase()) {
                    "ALARM_DELIVERED" -> ActionResult.AlarmDelivered(f.getOrNull(3)?.toIntOrNull())
                    "CONTACT_ACK" -> ActionResult.ContactAcknowledged(f[3].toInt())
                    else -> error("Unbekannte Rückmeldung '${f[2]}'")
                },
            )
            else -> error("Unbekannter Typ '${f[1]}'")
        }
    }

    fun write(samples: List<Sample>): String = buildString {
        appendLine("# AcciDetect-Log: t_ms,TYP,werte…")
        for (s in samples) {
            when (s) {
                is ImuSample -> appendLine(listOf(s.tMs, "IMU", s.ax, s.ay, s.az, s.gx ?: "", s.gy ?: "", s.gz ?: "").joinToString(","))
                is GnssSample -> appendLine(listOf(s.tMs, "GNSS", s.lat, s.lon, s.altM ?: "", s.groundSpeedMs, s.verticalSpeedMs ?: "", s.horizontalAccuracyM).joinToString(","))
                is BaroSample -> appendLine("${s.tMs},BARO,${s.pressureHpa}")
                else -> Unit
            }
        }
    }
}
