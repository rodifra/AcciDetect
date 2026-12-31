/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android.ask

import android.content.Context
import android.location.Location
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.Position
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.simple.SafetyResult

enum class AskOutcome {
    /** The check-back is on the screen. For information; the library does everything itself. */
    ASKING,

    /** Nobody has answered, or the pilot asked for help. The app has to inform somebody now. */
    HELP_NEEDED,

    /** The pilot is fine. If [AskResult.revoke] is true, tell those who have been informed. */
    ALL_CLEAR,
}

/**
 * The result type of stage 2.
 *
 * @param pilotAsked with [AskOutcome.HELP_NEEDED]: true if the pilot pressed "Help!"
 * @param revoke with [AskOutcome.ALL_CLEAR]: true if [AskOutcome.HELP_NEEDED] came before
 * @param reasons in English, with measured values
 */
class AskResult internal constructor(
    val outcome: AskOutcome,
    val timeMs: Long,
    val position: Position?,
    val pilotAsked: Boolean,
    val revoke: Boolean,
    val reasons: List<String>,
    private val onInformed: () -> Unit,
) {
    /**
     * With [AskOutcome.HELP_NEEDED]: the app has passed on the message. The siren stops and the screen
     * reassures the person. Without this call the siren goes on until somebody answers.
     */
    fun helpInformed() = onInformed()

    override fun toString() = "AskResult($outcome, position=$position, pilotAsked=$pilotAsked, revoke=$revoke, reasons=$reasons)"
}

/**
 * Integration stage 2 for Android: detects suspected accidents and asks the pilot "Are you OK?" with a
 * ready-made screen, countdown and siren.
 *
 * ```kotlin
 * val safety = AcciDetectAsk.start(context) { result ->
 *     when (result.outcome) {
 *         AskOutcome.HELP_NEEDED -> { informSomebody(result.position); result.helpInformed() }
 *         AskOutcome.ALL_CLEAR -> if (result.revoke) informThatAllIsWell()
 *         AskOutcome.ASKING -> Unit
 *     }
 * }
 * ```
 *
 * The callback runs on the main thread. **The library itself sends nothing.** The same requirements
 * as for stage 1 apply (location permission, foreground service); in addition, the permission for
 * notifications is needed, see [missingPermissions].
 */
class AcciDetectAsk private constructor(private val controller: AskController) {

    /** Result of stage 1, e.g. to show that sensors are missing. */
    val status: SafetyResult? get() = controller.result

    /** Same as [AskResult.helpInformed]. */
    fun helpInformed() = controller.delivered(null)

    /** Same as the button on the screen. */
    fun imOk() = controller.imOk()

    /** The pilot asks for help, e.g. with a button in the app. */
    fun needHelp() = controller.needHelp()

    /** The pilot has ended the flight in the app: no check-back for this flight. */
    fun endFlight() = controller.endFlight()

    /**
     * Passes on a location the app already has, e.g. from its own tracking. As long as such locations
     * arrive at least every 10 s, the library's own GNSS pauses and uses no battery; it starts again by
     * itself when they stop.
     */
    fun addLocation(location: Location) = controller.addLocation(location)

    /**
     * Ends monitoring, check-back and siren. Ending by hand means "I'm OK": during a check-back or
     * an alarm you receive one last result ALL_CLEAR (revoke when help was informed), then no
     * more callbacks.
     */
    fun stop() = controller.stop()

    companion object {
        /**
         * @param style texts and colours; by default in the language of the phone (de, fr, en)
         * @param simulate plays a synthetic flight with an impact, to try it out on the ground
         * @param onStatus optional: the results of stage 1, e.g. missing sensors
         * @param gpsOnly base version: GNSS only, the motion sensors stay off (see `AcciDetectMonitor.start`)
         */
        @JvmStatic
        @JvmOverloads
        fun start(
            context: Context,
            style: AskStyle = AskStyle(),
            discipline: Discipline = Discipline.GLEITSCHIRM,
            params: ParameterSet = ParameterSet(),
            simulate: Boolean = false,
            onStatus: (SafetyResult) -> Unit = {},
            gpsOnly: Boolean = false,
            onResult: (AskResult) -> Unit,
        ): AcciDetectAsk {
            lateinit var controller: AskController
            controller = AskController(context, style, discipline, params, contactCount = 0, simulate, onEvent = { e ->
                askResult(e, controller.result?.position) { controller.delivered(null) }?.let(onResult)
            }, onStatus, gpsOnly)
            controller.start()
            return AcciDetectAsk(controller)
        }

        /** See [AskController.missingPermissions]. */
        @JvmStatic
        fun missingPermissions(context: Context): List<String> = AskController.missingPermissions(context)

        private fun askResult(e: DetectionEvent, position: Position?, informed: () -> Unit): AskResult? = when (e) {
            is DetectionEvent.AskPilot -> AskResult(AskOutcome.ASKING, e.tMs, position, false, false, e.reasons.map { it.text }, informed)
            is DetectionEvent.Alarm -> AskResult(AskOutcome.HELP_NEEDED, e.tMs, e.position,
                pilotAsked = e.reasons.any { it.scenarioId == "PILOT" }, false, e.reasons.map { it.text }, informed)
            is DetectionEvent.AllClear -> AskResult(AskOutcome.ALL_CLEAR, e.tMs, position, false, e.revokeAlarm, listOf(e.detail), informed)
            else -> null
        }
    }
}
