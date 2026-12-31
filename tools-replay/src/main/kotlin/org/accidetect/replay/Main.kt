/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.replay

import org.accidetect.core.AcciDetect
import org.accidetect.core.capabilities.Availability
import org.accidetect.core.capabilities.ModuleCatalog
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.ImuSample
import org.accidetect.core.model.PilotProfile
import org.accidetect.core.model.Reason
import org.accidetect.core.model.Tick
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.report.TrackingJson
import org.accidetect.core.sim.SyntheticFlight
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Locale

private const val USAGE = """
AcciDetect Replay – plays back a recorded flight and shows what the core detects.

Usage:
  accidetect-replay <flight.igc> [--params file] [--contacts n]
  accidetect-replay --demo [--params file] [--contacts n]    Synthetic flight with a hard impact
  accidetect-replay --demo-walk [...]                          Synthetic flight, normal landing, walking away
  accidetect-replay --demo-igc <target.igc>                    Write the demo flight as IGC file (shows the format)
  accidetect-replay --scenarios                                Modules with implementation status and sensor needs
  accidetect-replay --sensors                                  Overview: what is possible with which sensors
  accidetect-replay --params-list [--params file]              All parameters with values and description

Simulate demo sensors:     --no-gyro  --with-baro  --no-doppler
Base version (GNSS only):  --gps-only   drops all motion data, also from recorded flights
Send to the test tracking: --tracking <url> --token <token> [--device name]

CSV recordings of version 0.1 can still be read.

The former German options (--kontakte, --demo-gehen, --szenarien, --sensoren, --parameter,
--ohne-gyro, --mit-baro, --ohne-doppler, --geraet, --hilfe) still work.
"""

fun main(args: Array<String>) {
    if (args.isEmpty() || "--help" in args || "--hilfe" in args || "-h" in args) {
        println(USAGE.trimIndent())
        return
    }

    var params = ParameterSet()
    var contacts = 2
    var logFile: String? = null
    var demo = false
    var demoIgc: String? = null
    var showParams = false
    var walkDemo = false
    var gyro = true
    var baro = false
    var doppler = true
    var tracking: Tracking? = null
    var trackingUrl: String? = null
    var token = ""
    var device = "replay-demo"
    var gpsOnly = false

    var i = 0
    while (i < args.size) {
        when (val arg = args[i]) {
            "--params" -> params = ParameterSet.parse(File(args[++i]).readText())
            "--contacts", "--kontakte" -> contacts = args[++i].toInt()
            "--demo" -> demo = true
            "--demo-walk", "--demo-gehen" -> { demo = true; walkDemo = true }
            "--demo-igc" -> demoIgc = args[++i]
            "--scenarios", "--szenarien" -> { printCatalog(); return }
            "--sensors", "--sensoren" -> { println(ModuleCatalog.matrixMarkdown()); return }
            "--no-gyro", "--ohne-gyro" -> gyro = false
            "--with-baro", "--mit-baro" -> baro = true
            "--no-doppler", "--ohne-doppler" -> doppler = false
            "--gps-only", "--nur-gps" -> gpsOnly = true
            "--tracking" -> trackingUrl = args[++i]
            "--token" -> token = args[++i]
            "--device", "--geraet" -> device = args[++i]
            "--params-list", "--parameter" -> showParams = true
            else -> logFile = arg
        }
        i++
    }

    if (showParams) {
        println(params.describe())
        return
    }
    val demoFlight = { if (walkDemo) walkSamples(gyro, baro, doppler) else demoSamples(gyro, baro, doppler) }
    trackingUrl?.let { tracking = Tracking(it, token, device) }
    demoIgc?.let {
        LogFormat.writeIgc(demoFlight(), File(it))
        println("Demo flight written: $it")
        return
    }

    val entries = when {
        demo -> demoFlight().map { LogEntry.Data(it) }
        logFile != null -> LogFormat.read(File(logFile))
        else -> { println(USAGE.trimIndent()); return }
    }.filter { !gpsOnly || !(it is LogEntry.Data && it.sample is ImuSample) }
    replay(entries, params, contacts, tracking)
    tracking?.flush()
}

private fun demoSamples(gyro: Boolean, baro: Boolean, doppler: Boolean) =
    SyntheticFlight(gyro = gyro, baro = baro, doppler = doppler)
        .still(5.0).fly(180.0).impact(8.0).still(500.0).samples()

private fun walkSamples(gyro: Boolean, baro: Boolean, doppler: Boolean) =
    SyntheticFlight(gyro = gyro, baro = baro, doppler = doppler)
        .still(5.0).fly(180.0).fly(15.0, verticalMs = -0.5).still(40.0).walk(60.0).still(30.0).samples()

private fun printCatalog() {
    println("ID  Kind                    Status      requires")
    ModuleCatalog.all.forEach {
        val needs = it.requires.joinToString { s -> s.label }.ifEmpty { "–" }
        println("%-3s %-23s %-11s %s".format(it.id, it.kind.label, if (it.implemented) "implemented" else "planned", needs))
        println("    ${it.name}: ${it.summary}")
        it.improvedBy.forEach { (k, v) -> println("    better with ${k.label}: $v") }
    }
}

/** Sends events and status as JSON lines to tools-tracker (for testing the web app without a phone). */
class Tracking(private val url: String, private val token: String, val device: String) {
    private val lines = mutableListOf<String>()
    private var seq = 0L
    fun nextSeq() = ++seq
    fun add(line: String) { lines += line }
    fun flush() {
        if (lines.isEmpty()) return
        val request = HttpRequest.newBuilder(URI.create(url.trimEnd('/') + "/api/v1/upload?geraet=" + device))
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/x-ndjson; charset=utf-8")
            .POST(HttpRequest.BodyPublishers.ofString(lines.joinToString("\n", postfix = "\n")))
            .build()
        val response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString())
        println("\nTracking: ${lines.size} lines sent, response ${response.statusCode()} ${response.body()}")
        lines.clear()
    }
}

fun replay(entries: List<LogEntry>, params: ParameterSet, contacts: Int, tracking: Tracking? = null) {
    val start = entries.firstOrNull()?.tMs ?: run { println("Log is empty."); return }
    println("Replay with $contacts contact(s), ${entries.size} entries\n")

    val detector = AcciDetect(PilotProfile(Discipline.GLEITSCHIRM, contactCount = contacts), params) { event ->
        println(render(event, start))
        tracking?.let { it.add(TrackingJson.event(it.device, it.nextSeq(), event)) }
    }
    var nextStatusMs = start
    for (entry in entries) {
        if (tracking != null && entry.tMs >= nextStatusMs) {
            nextStatusMs = entry.tMs + 5_000
            if (entry.tMs > start) tracking.add(TrackingJson.status(tracking.device, tracking.nextSeq(), detector.status()))
        }
        when (entry) {
            is LogEntry.Data -> detector.onSample(entry.sample)
            is LogEntry.Action -> {
                detector.onSample(Tick(entry.tMs))
                println("${clock(entry.tMs - start)}  [Pilot] ${entry.action}")
                detector.onUserAction(entry.action)
            }
            is LogEntry.Result -> {
                detector.onSample(Tick(entry.tMs))
                println("${clock(entry.tMs - start)}  [App] ${entry.result}")
                detector.onActionResult(entry.result)
            }
        }
    }
}

private fun clock(ms: Long): String {
    val s = ms / 1000
    return "%02d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60)
}

private fun reasons(list: List<Reason>): String =
    list.joinToString("") { "\n            · [${it.scenarioId}] ${effect(it)}${it.text}" }

private fun effect(r: Reason) = when (r.effect) {
    org.accidetect.core.model.Effect.BEGRUENDET -> ""
    org.accidetect.core.model.Effect.VERSTAERKT -> "▲ "
    org.accidetect.core.model.Effect.ABGESCHWAECHT -> "▼ "
    org.accidetect.core.model.Effect.HINWEIS -> "ⓘ "
}

private fun render(e: DetectionEvent, start: Long): String {
    val text = when (e) {
        is DetectionEvent.SensorsChanged -> "Data sources: ${e.report.summary()}" +
            e.report.modules.filter { it.availability == Availability.EINGESCHRAENKT || it.availability == Availability.FEHLT_SENSOR }
                .joinToString("") { m ->
                    "\n            · [${m.module.id}] ${m.availability.label}: " +
                        (m.missingRequired.joinToString { it.label }.ifEmpty { m.missingImprovements.joinToString("; ") })
                }
        is DetectionEvent.PhaseChanged -> "Phase: ${e.phase}"
        is DetectionEvent.FlightEnded ->
            "End of flight detected (end of flight ${clock(e.flightEndMs - start)}), suspicion ${e.suspicion}" +
                (if (e.baseSuspicion != e.suspicion) " (base level ${e.baseSuspicion})" else "") +
                ", check-back at ${clock(e.askAtMs - start)}" + reasons(e.reasons)
        is DetectionEvent.AskPilot -> "CHECK-BACK \"Are you OK?\" – deadline ${clock(e.deadlineMs - start)}" + reasons(e.reasons)
        is DetectionEvent.Siren -> "SIREN at full volume until ${clock(e.deadlineMs - start)}"
        is DetectionEvent.Alarm -> {
            val target = e.contactIndex?.let { "contact ${it + 1}" } ?: "broadcast channels (no contacts entered)"
            val pos = e.position?.let { String.format(Locale.ROOT, " – position %.5f, %.5f (±%.0f m)", it.lat, it.lon, it.accuracyM) } ?: " – no position"
            "ALARM to $target$pos"
        }
        is DetectionEvent.AlarmDelivered -> "Alarm delivered – siren off, reassure the person: \"An alarm has been raised, help has been informed.\""
        is DetectionEvent.ContactAcknowledged -> "Contact ${e.contactIndex + 1} has confirmed"
        is DetectionEvent.AllContactsTried -> "All contacts tried, no confirmation"
        is DetectionEvent.AllClear -> "ALL-CLEAR: ${e.reason} – ${e.detail}" + if (e.revokeAlarm) " (alarm revoked)" else ""
    }
    return "${clock(e.tMs - start)}  $text"
}
