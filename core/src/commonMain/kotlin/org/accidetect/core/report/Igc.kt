/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.report

import org.accidetect.core.model.BaroSample
import org.accidetect.core.model.GnssSample
import org.accidetect.core.model.ImuSample
import org.accidetect.core.model.Sample
import org.accidetect.core.util.STANDARD_GRAVITY
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Writes a flight as an IGC file that ordinary flight analysis programs can open, and that also
 * contains everything the core needs to replay the flight. See docs/IGC_Format.md.
 *
 * - One B record per GNSS fix. ACZ in it is the highest total load since the previous fix.
 * - One K record per motion sample (usually 50 per second) with the acceleration and turn rate in the
 *   axes of the phone and the air pressure.
 * - L records for inputs and events.
 *
 * The file is not signed and therefore not valid as proof of a flight. Not thread-safe.
 *
 * @param gyro the phone has a gyroscope
 * @param baro the phone has a barometer
 * @param line receives each line without line break; IGC files use CR LF
 */
class IgcWriter(
    startMs: Long,
    pilot: String = "",
    glider: String = "",
    device: String = "",
    appVersion: String = "",
    private val gyro: Boolean = true,
    private val baro: Boolean = true,
    private val line: (String) -> Unit,
) {
    private var pressure: BaroSample? = null
    private var peakLoadG = 0.0

    init {
        line("AXYYACCIDT")
        line("HFDTEDATE:" + Igc.date(startMs) + ",01")
        line(clean("HFPLTPILOTINCHARGE:$pilot"))
        line(clean("HFGTYGLIDERTYPE:$glider"))
        line("HFDTMGPSDATUM:WGS84")
        line(clean("HFRFWFIRMWAREVERSION:$appVersion"))
        line("${Igc.OWN_FILE},Test app")
        line(clean("HFGPSRECEIVER:$device"))
        line(clean("HFPRSPRESSALTSENSOR:" + if (baro) device else "NIL"))
        line("HFALGALTGPS:ELL")
        line("HFALPALTPRESSURE:" + if (baro) "ISA" else "NIL")
        line("I063638FXA3941TDS4243LAD4445LOD4650GSP5154ACZ")
        val columns = listOf("TDS" to 3, "ACX" to 6, "ACY" to 6, "ACZ" to 6) +
            (if (gyro) listOf("ANX" to 6, "ANY" to 6, "ANZ" to 6) else emptyList()) +
            (if (baro) listOf("XXP" to 6) else emptyList())
        var at = 8
        line("J" + Igc.digits(columns.size.toLong(), 2) + columns.joinToString("") { (code, width) ->
            val from = at
            at += width
            Igc.digits(from.toLong(), 2) + Igc.digits(at - 1L, 2) + code
        })
        line("LXYYB RECORD ACZ=HIGHEST TOTAL LOAD SINCE LAST FIX IN 0.01 G, GSP IN 0.01 KM/H")
        line("LXYYK RECORD AC=ACCELERATION INCL. GRAVITY IN 0.001 G, AN=TURN RATE IN 0.1 DEG/S, PHONE AXES")
        if (baro) line("LXYYK RECORD XXP=AIR PRESSURE IN 0.01 HPA")
        line("LXYYNOT SIGNED, FOR ACCIDENT DETECTION TESTS ONLY")
    }

    fun add(sample: Sample) {
        when (sample) {
            is ImuSample -> imu(sample)
            is GnssSample -> fix(sample)
            is BaroSample -> pressure = sample
            else -> Unit
        }
    }

    /** Input or event with its time, e.g. "ACTION,IM_OK". */
    fun note(tMs: Long, text: String) = line(clean("LXYY" + Igc.time(tMs) + Igc.millis(tMs) + "," + text))

    private fun imu(s: ImuSample) {
        peakLoadG = maxOf(peakLoadG, sqrt(s.ax * s.ax + s.ay * s.ay + s.az * s.az) / STANDARD_GRAVITY)
        line(buildString {
            append('K').append(Igc.time(s.tMs)).append(Igc.millis(s.tMs))
            for (a in listOf(s.ax, s.ay, s.az)) append(Igc.signed(a / STANDARD_GRAVITY * 1000, 6))
            if (gyro) for (w in listOf(s.gx, s.gy, s.gz)) append(if (w == null) Igc.UNKNOWN else Igc.signed(w * 180 / PI * 10, 6))
            if (baro) append(Igc.signed((pressure?.pressureHpa ?: 0.0) * 100, 6))
        })
    }

    private fun fix(s: GnssSample) {
        val lat = Igc.angle(s.lat, 2)
        val lon = Igc.angle(s.lon, 3)
        val pressureAlt = pressure?.takeIf { s.tMs - it.tMs < 5_000 }?.let { Igc.altitude(it.pressureHpa) }
        line(buildString {
            append('B').append(Igc.time(s.tMs))
            append(lat.dropLast(2)).append(if (s.lat < 0) 'S' else 'N')
            append(lon.dropLast(2)).append(if (s.lon < 0) 'W' else 'E')
            append(if (s.altM == null) 'V' else 'A')
            append(Igc.signed(pressureAlt ?: 0.0, 5)).append(Igc.signed(s.altM ?: 0.0, 5))
            // FXA is a 95 % value; phones report about 68 %.
            append(Igc.signed(s.horizontalAccuracyM * 2, 3))
            append(Igc.millis(s.tMs))
            append(lat.takeLast(2)).append(lon.takeLast(2))
            append(Igc.signed(s.groundSpeedMs * 360, 5))
            append(Igc.signed(peakLoadG * 100, 4))
        })
        peakLoadG = 0.0
    }

    /** Only characters that are allowed in IGC files, at most 99 per line. */
    private fun clean(text: String) = buildString {
        for (c in text) append(when (c) {
            'ä' -> "ae"; 'ö' -> "oe"; 'ü' -> "ue"; 'Ä' -> "Ae"; 'Ö' -> "Oe"; 'Ü' -> "Ue"; 'ß' -> "ss"
            'à', 'á', 'â' -> "a"; 'è', 'é', 'ê', 'ë' -> "e"; 'ì', 'í', 'î', 'ï' -> "i"
            'ò', 'ó', 'ô' -> "o"; 'ù', 'ú', 'û' -> "u"; 'ç' -> "c"; 'ñ' -> "n"; 'É' -> "E"; '–' -> "-"
            '$', '*', '!', '\\', '^', '~' -> " "
            in ' '..'}' -> c.toString()
            else -> " "
        })
    }.take(99)
}

/** An input or event from an IGC file written by [IgcWriter]. */
data class IgcNote(val tMs: Long, val text: String)

/** Contents of an IGC file in the order of time. */
class IgcFlight(val samples: List<Sample>, val notes: List<IgcNote>)

/** Reads IGC files: those of [IgcWriter] completely, those of other recorders with position and altitude. */
object Igc {
    internal const val OWN_FILE = "HFFTYFRTYPE:AcciDetect"
    internal const val UNKNOWN = "999999"
    private const val DAY_MS = 86_400_000L
    private val NOTE = Regex("LXYY\\d{9},.*")

    private class Column(val from: Int, val to: Int) {
        fun of(line: String) = if (line.length >= to) line.substring(from - 1, to) else null
    }

    fun read(lines: List<String>): IgcFlight {
        val own = lines.any { it.startsWith(OWN_FILE) }
        val fixColumns = columns(lines.firstOrNull { it.startsWith("I") })
        val dataColumns = columns(lines.firstOrNull { it.startsWith("J") })
        var day = lines.firstNotNullOfOrNull { l -> if (l.startsWith("HFDTE")) parseDate(l) else null }
            ?: throw IllegalArgumentException("No date (HFDTE record) – not an IGC file?")
        var last: Long? = null
        fun timeOf(hhmmss: String, millis: String?): Long {
            val t = hhmmss.toLong()
            val ofDay = (t / 10000 * 3600 + t / 100 % 100 * 60 + t % 100) * 1000 +
                (millis?.padEnd(3, '0')?.take(3)?.toLong() ?: 0)
            // A large step back means that midnight (UTC) has passed.
            last?.let { if (day + ofDay < it - DAY_MS / 2) day += DAY_MS }
            return (day + ofDay).also { last = it }
        }

        val samples = mutableListOf<Sample>()
        val notes = mutableListOf<IgcNote>()
        var previous: GnssSample? = null
        var baroMs = 0L
        var baroText = ""
        lines.forEachIndexed { index, raw ->
            val l = raw.trimEnd()
            try {
                when {
                    l.startsWith("B") && l.length >= 35 -> {
                        val t = timeOf(l.substring(1, 7), fixColumns["TDS"]?.of(l))
                        val pressureAlt = l.substring(25, 30)
                        if (!own && pressureAlt != "00000") samples += BaroSample(t, pressure(pressureAlt.toDouble()))
                        val lat = parseAngle(l.substring(7, 14), fixColumns["LAD"]?.of(l), 2) * if (l[14] == 'S') -1 else 1
                        val lon = parseAngle(l.substring(15, 23), fixColumns["LOD"]?.of(l), 3) * if (l[23] == 'W') -1 else 1
                        val before = previous
                        // Other recorders use different units for GSP; there the speed comes from the fixes.
                        val speed = (if (own) fixColumns["GSP"]?.of(l)?.toDoubleOrNull()?.div(360) else null)
                            ?: if (before == null || t <= before.tMs) 0.0
                            else distance(before.lat, before.lon, lat, lon) / ((t - before.tMs) / 1000.0)
                        val fix = GnssSample(t, lat, lon, if (l[24] == 'A') l.substring(30, 35).toDouble() else null, speed, null,
                            (fixColumns["FXA"]?.of(l)?.toDoubleOrNull() ?: 20.0) / 2)
                        previous = fix
                        samples += fix
                    }
                    own && l.startsWith("K") -> {
                        val t = timeOf(l.substring(1, 7), dataColumns["TDS"]?.of(l))
                        fun value(code: String) = dataColumns[code]?.of(l)?.takeIf { it != UNKNOWN }?.toDouble()
                        fun acceleration(code: String) = (value(code) ?: 0.0) / 1000 * STANDARD_GRAVITY
                        fun turnRate(code: String) = value(code)?.let { it / 10 * PI / 180 }
                        val p = dataColumns["XXP"]?.of(l)
                        if (p != null && p != "000000" && (p != baroText || t - baroMs >= 100)) {
                            samples += BaroSample(t, p.toDouble() / 100)
                            baroMs = t
                            baroText = p
                        }
                        samples += ImuSample(t, acceleration("ACX"), acceleration("ACY"), acceleration("ACZ"),
                            turnRate("ANX"), turnRate("ANY"), turnRate("ANZ"))
                    }
                    own && NOTE.matches(l) -> notes += IgcNote(timeOf(l.substring(4, 10), l.substring(10, 13)), l.substring(14))
                }
            } catch (e: RuntimeException) {
                throw IllegalArgumentException("Line ${index + 1}: ${e.message} – \"$l\"", e)
            }
        }
        return IgcFlight(samples.sortedBy { it.tMs }, notes.sortedBy { it.tMs })
    }

    private fun columns(record: String?): Map<String, Column> {
        val l = record?.trimEnd() ?: return emptyMap()
        return (3..l.length - 7 step 7).associate { i ->
            l.substring(i + 4, i + 7) to Column(l.substring(i, i + 2).toInt(), l.substring(i + 2, i + 4).toInt())
        }
    }

    // --- Numbers ---------------------------------------------------------------------------------

    internal fun digits(value: Long, width: Int) = value.toString().padStart(width, '0')

    /** Fixed width; a negative sign replaces the first digit. Values that do not fit are limited. */
    internal fun signed(value: Double, width: Int): String {
        var limit = 1L
        repeat(width - 1) { limit *= 10 }
        val v = value.roundToLong().coerceIn(-(limit - 1), limit * 10 - 2)
        return if (v < 0) "-" + digits(-v, width - 1) else digits(v, width)
    }

    /** Degrees and minutes with five decimals: DDMMmmmmm or DDDMMmmmmm. */
    internal fun angle(degrees: Double, width: Int): String {
        val units = (abs(degrees) * 6_000_000).roundToLong()
        return digits(units / 6_000_000, width) + digits(units % 6_000_000, 7)
    }

    private fun parseAngle(text: String, more: String?, width: Int): Double {
        val minutes = (text.substring(width) + (more ?: "")).let { it.toDouble() / 10.0.pow(it.length - 2) }
        return text.substring(0, width).toDouble() + minutes / 60
    }

    /** Altitude in the ICAO standard atmosphere and back. */
    internal fun altitude(hPa: Double) = 44_330.77 * (1 - (hPa / 1013.25).pow(0.190263))
    private fun pressure(altitudeM: Double) = 1013.25 * (1 - altitudeM / 44_330.77).pow(1 / 0.190263)

    private fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = PI / 180
        val a = sin((lat2 - lat1) * r / 2).pow(2) + cos(lat1 * r) * cos(lat2 * r) * sin((lon2 - lon1) * r / 2).pow(2)
        return 2 * 6_371_000 * asin(sqrt(a))
    }

    // --- Date and time (UTC) ----------------------------------------------------------------------

    internal fun millis(tMs: Long) = digits(tMs.mod(1000L), 3)

    internal fun time(tMs: Long): String {
        val s = tMs.mod(DAY_MS) / 1000
        return digits(s / 3600, 2) + digits(s / 60 % 60, 2) + digits(s % 60, 2)
    }

    /** DDMMYY. The year is counted from 1 March, so that the leap day is its last day. */
    internal fun date(tMs: Long): String {
        val z = tMs.floorDiv(DAY_MS) + 719_468
        val era = z.floorDiv(146_097L)
        val doe = z.mod(146_097L)
        val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val month = if (mp < 10) mp + 3 else mp - 9
        val year = yoe + era * 400 + if (month <= 2) 1 else 0
        return digits(doy - (153 * mp + 2) / 5 + 1, 2) + digits(month, 2) + digits(year.mod(100L), 2)
    }

    /** "HFDTE211226" or "HFDTEDATE:211226,01" → start of the day in ms */
    private fun parseDate(record: String): Long? {
        val d = Regex("\\d{6}").find(record)?.value ?: return null
        val month = d.substring(2, 4).toLong()
        val year = d.substring(4, 6).toLong().let { if (it >= 80) 1900 + it else 2000 + it } - if (month <= 2) 1 else 0
        val doy = (153 * (month + if (month > 2) -3 else 9) + 2) / 5 + d.substring(0, 2).toLong() - 1
        val yoe = year.mod(400L)
        return (year.floorDiv(400L) * 146_097 + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719_468) * DAY_MS
    }
}
