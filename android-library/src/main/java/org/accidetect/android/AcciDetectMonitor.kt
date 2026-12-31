/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android

import android.content.Context
import android.location.Location
import org.accidetect.core.model.Discipline
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.simple.SafetyLevel
import org.accidetect.core.simple.SafetyResult

/**
 * Integration stage 1 for Android: reads the sensors, detects flights and suspected accidents.
 *
 * ```kotlin
 * val safety = AcciDetectMonitor.start(context) { result ->
 *     if (result.level == SafetyLevel.CRITICAL_SUSPECT) askPilotOrInformSomebody(result)
 * }
 * safety.imOk()   // the pilot says that everything is fine
 * safety.stop()
 * ```
 *
 * The callback runs on the main thread whenever the level or the flying state changes.
 *
 * **This library alerts nobody.** The app decides what happens on [SafetyLevel.CRITICAL_SUSPECT].
 *
 * The app has to obtain the location permission (precise). Without it the level stays
 * [SafetyLevel.NOT_READY]; it changes by itself once the permission is granted. To keep working with
 * the screen off, the app needs a running foreground service of type "location", as tracking apps
 * usually have one.
 */
class AcciDetectMonitor private constructor(private val runner: DetectionRunner) {

    /** The latest result; null until the first sensor values have arrived. */
    val result: SafetyResult? get() = runner.result

    /** The pilot says that everything is fine: ends the current suspicion, monitoring goes on. */
    fun imOk() = runner.imOk()

    /** The pilot has ended the flight in the app: ends the current suspicion, monitoring goes on. */
    fun endFlight() = runner.endFlight()

    /**
     * Passes on a location the app already has, e.g. from its own tracking. As long as such locations
     * arrive at least every 10 s, the library's own GNSS pauses and uses no battery; it starts again by
     * itself when they stop.
     */
    fun addLocation(location: Location) = runner.addLocation(location)

    /** Ends monitoring. No more callbacks. For a new start, call [start] again. */
    fun stop() = runner.stop()

    companion object {
        /**
         * Starts monitoring. Call [stop] on the returned object to end it.
         *
         * @param simulate plays a synthetic flight with an impact instead of reading the sensors, to
         * try out the integration on the ground
         * @param gpsOnly base version: GNSS only, the motion sensors stay off. Uses the least battery,
         * but impacts and steps are not detected; walking 40 m away from the landing point gives the all-clear
         */
        @JvmStatic
        @JvmOverloads
        fun start(
            context: Context,
            discipline: Discipline = Discipline.GLEITSCHIRM,
            params: ParameterSet = ParameterSet(),
            simulate: Boolean = false,
            gpsOnly: Boolean = false,
            onResult: (SafetyResult) -> Unit,
        ): AcciDetectMonitor {
            val runner = DetectionRunner(context, discipline, params, contactCount = 0, simulate, onEvent = {}, onResult, gpsOnly)
            runner.start()
            return AcciDetectMonitor(runner)
        }
    }
}
