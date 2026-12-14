/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.flight

import org.accidetect.core.model.FlightPhase
import org.accidetect.core.model.GnssSample
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.params.Params
import kotlin.math.abs

/**
 * Erkennt Start und Flugende aus GNSS und Vertikalgeschwindigkeit.
 *
 * BEKANNTE GRENZEN dieser ersten Fassung (siehe Konzept):
 * - Soaring mit Gegenwind gleich der Eigengeschwindigkeit und ohne Steigen/Sinken sieht aus wie
 *   Stillstand. Abhilfe: Höhe über Grund aus dem Geländemodell (Landbarkeitskarte).
 * - Autofahrten können als Flug erkannt werden. Die App sollte die Überwachung erst starten,
 *   wenn sie selbst die Flugaufzeichnung startet.
 * - Bleiben GNSS-Daten aus, bleibt die Phase stehen (Grundsatz G8 noch nicht umgesetzt).
 */
internal class FlightPhaseTracker(private val p: ParameterSet) {

    sealed interface Transition {
        data class Takeoff(val tMs: Long) : Transition
        data class Landing(val flightEndMs: Long) : Transition
    }

    var phase: FlightPhase = FlightPhase.BEREIT
        private set
    var flightEndMs: Long? = null
        private set

    private var movingSinceMs: Long? = null
    private var stationarySinceMs: Long? = null

    fun onGnss(s: GnssSample, vertical: VerticalSpeed): Transition? {
        val vs = abs(vertical.value)
        val takeoffVertical = if (vertical.coarse) p[Params.TAKEOFF_VERTICAL_COARSE] else p[Params.TAKEOFF_VERTICAL]
        val endVertical = if (vertical.coarse) p[Params.END_VERTICAL_COARSE] else p[Params.END_VERTICAL]
        val moving = s.groundSpeedMs > p[Params.TAKEOFF_SPEED] || vs > takeoffVertical
        val stationary = s.groundSpeedMs < p[Params.END_SPEED] && vs < endVertical

        return if (phase == FlightPhase.FLUG) {
            if (!stationary) {
                stationarySinceMs = null
                null
            } else {
                val since = stationarySinceMs ?: s.tMs.also { stationarySinceMs = it }
                if (s.tMs - since >= p.ms(Params.END_CONFIRM)) land(since) else null
            }
        } else {
            if (!moving) {
                movingSinceMs = null
                null
            } else {
                val since = movingSinceMs ?: s.tMs.also { movingSinceMs = it }
                if (s.tMs - since >= p.ms(Params.TAKEOFF_CONFIRM)) takeoff(since) else null
            }
        }
    }

    fun land(flightEndMs: Long): Transition.Landing {
        phase = FlightPhase.NACH_DEM_FLUG
        this.flightEndMs = flightEndMs
        movingSinceMs = null
        stationarySinceMs = null
        return Transition.Landing(flightEndMs)
    }

    private fun takeoff(tMs: Long): Transition.Takeoff {
        phase = FlightPhase.FLUG
        flightEndMs = null
        movingSinceMs = null
        stationarySinceMs = null
        return Transition.Takeoff(tMs)
    }
}
