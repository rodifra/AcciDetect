/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.report

import org.accidetect.core.CoreStatus
import org.accidetect.core.capabilities.CapabilityReport
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Position
import org.accidetect.core.model.Reason

/**
 * Short description of an event in English, for display, logs and tracking.
 * Times are given relative to the event.
 */
fun DetectionEvent.describe(): String = when (this) {
    is DetectionEvent.SensorsChanged -> "Data sources: " + report.summary()
    is DetectionEvent.PhaseChanged -> "Phase: $phase"
    is DetectionEvent.FlightEnded -> buildString {
        append("End of flight detected, suspicion ").append(suspicion)
        if (baseSuspicion != suspicion) append(" (base level ").append(baseSuspicion).append(")")
        append(", check-back in ").append((askAtMs - tMs) / 1000).append(" s")
    }
    is DetectionEvent.AskPilot -> "Check-back \"Are you OK?\", deadline ${(deadlineMs - tMs) / 1000} s"
    is DetectionEvent.Siren -> "Siren at full volume, ${(deadlineMs - tMs) / 1000} s left"
    is DetectionEvent.Alarm -> "Alarm to " + (contactIndex?.let { "contact ${it + 1}" } ?: "broadcast channels (no contacts)")
    is DetectionEvent.AlarmDelivered -> "Alarm delivered – siren off, reassure the person"
    is DetectionEvent.ContactAcknowledged -> "Contact ${contactIndex + 1} has confirmed"
    is DetectionEvent.AllContactsTried -> "All contacts tried, no confirmation"
    is DetectionEvent.AllClear -> "All-clear: $reason – $detail" + if (revokeAlarm) " (alarm revoked)" else ""
}

/**
 * JSON lines for the test tracking (tools-tracker). One line per record; [seq] is consecutive per
 * device so that lines sent twice can be recognised.
 *
 * The keys are German identifiers and part of the tracking format (e.g. geraet = device,
 * ereignis = event, gruende = reasons). Deliberately without a JSON library so the core has no
 * dependencies.
 */
object TrackingJson {

    fun event(device: String, seq: Long, e: DetectionEvent): String = obj {
        common(device, seq, "ereignis", e.tMs)
        str("art", e::class.simpleName ?: "?")
        str("text", e.describe())
        when (e) {
            is DetectionEvent.SensorsChanged -> {
                arr("sensoren", e.sensors.map { q(it.name) })
                capabilities(e.report)
            }
            is DetectionEvent.PhaseChanged -> str("phase", e.phase.name)
            is DetectionEvent.FlightEnded -> {
                num("flugende", e.flightEndMs)
                str("grundstufe", e.baseSuspicion.name)
                str("verdacht", e.suspicion.name)
                num("rueckfrage", e.askAtMs)
                reasons(e.reasons)
            }
            is DetectionEvent.AskPilot -> { num("frist", e.deadlineMs); reasons(e.reasons) }
            is DetectionEvent.Siren -> num("frist", e.deadlineMs)
            is DetectionEvent.Alarm -> {
                e.contactIndex?.let { num("kontakt", it.toLong()) }
                position(e.position)
                reasons(e.reasons)
            }
            is DetectionEvent.AlarmDelivered -> e.contactIndex?.let { num("kontakt", it.toLong()) }
            is DetectionEvent.ContactAcknowledged -> num("kontakt", e.contactIndex.toLong())
            is DetectionEvent.AllContactsTried -> Unit
            is DetectionEvent.AllClear -> {
                str("grund", e.reason.name)
                str("detail", e.detail)
                bool("widerruf", e.revokeAlarm)
            }
        }
    }

    fun status(device: String, seq: Long, s: CoreStatus): String = obj {
        common(device, seq, "status", s.tMs)
        str("phase", s.phase.name)
        str("eskalation", s.escalation.name)
        arr("sensoren", s.sensors.map { q(it.name) })
        str("vario", s.varioSource.name)
        position(s.position)
        s.askAtMs?.let { num("rueckfrage", it) }
        s.deadlineMs?.let { num("frist", it) }
    }

    /** Free log entry from the app, e.g. "test alarm sent by SMS". */
    fun note(device: String, seq: Long, tMs: Long, text: String): String = obj {
        common(device, seq, "notiz", tMs)
        str("text", text)
    }

    /**
     * Marks a new beginning: the map and the list of confirmations ignore everything before this
     * line. Written at every start of tracking and when the app is reset. The older lines stay in
     * the log. [name] is the display name the pilot chose for the shared map (optional).
     */
    fun restart(device: String, seq: Long, tMs: Long, text: String, name: String = ""): String = obj {
        common(device, seq, "neustart", tMs)
        str("text", text)
        if (name.isNotBlank()) str("name", name.trim().take(MAX_NAME))
    }

    /** Tracking has ended: the shared map shows the pilot as finished. */
    fun end(device: String, seq: Long, tMs: Long, text: String): String = obj {
        common(device, seq, "ende", tMs)
        str("text", text)
    }

    /** Longest display name on the shared map. */
    const val MAX_NAME = 40

    // --- minimal JSON writer -------------------------------------------------------------------

    private class Obj {
        val parts = mutableListOf<String>()
        fun raw(key: String, value: String) { parts += q(key) + ":" + value }
        fun str(key: String, value: String) = raw(key, q(value))
        fun num(key: String, value: Long) = raw(key, value.toString())
        fun num(key: String, value: Double) = raw(key, if (value.isFinite()) value.toString() else "null")
        fun bool(key: String, value: Boolean) = raw(key, value.toString())
        fun arr(key: String, values: List<String>) = raw(key, values.joinToString(",", "[", "]"))

        fun common(device: String, seq: Long, type: String, tMs: Long) {
            str("geraet", device); num("seq", seq); str("typ", type); num("t", tMs)
        }

        fun position(p: Position?) {
            if (p == null) return
            num("lat", p.lat); num("lon", p.lon)
            p.altM?.let { num("hoehe", it) }
            num("genauigkeit", p.accuracyM)
        }

        fun reasons(list: List<Reason>) = arr("gruende", list.map {
            "{" + q("id") + ":" + q(it.scenarioId) + "," + q("wirkung") + ":" + q(it.effect.name) + "," +
                q("text") + ":" + q(it.text) + "}"
        })

        fun capabilities(r: CapabilityReport) {
            str("faehigkeiten", r.summary())
            arr("module", r.modules.map {
                "{" + q("id") + ":" + q(it.module.id) + "," + q("name") + ":" + q(it.module.name) + "," +
                    q("stand") + ":" + q(it.availability.name) + "}"
            })
        }
    }

    private fun obj(block: Obj.() -> Unit): String = Obj().apply(block).parts.joinToString(",", "{", "}")

    internal fun q(s: String): String = buildString {
        append('"')
        for (c in s) when {
            c == '"' -> append("\\\"")
            c == '\\' -> append("\\\\")
            c == '\n' -> append("\\n")
            c == '\r' -> append("\\r")
            c == '\t' -> append("\\t")
            c < ' ' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> append(c)
        }
        append('"')
    }
}
