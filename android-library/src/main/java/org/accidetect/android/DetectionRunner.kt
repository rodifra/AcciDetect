/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android

import android.content.Context
import android.location.Location
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import org.accidetect.core.model.ActionResult
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.ImuSample
import org.accidetect.core.model.Tick
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.sim.SyntheticFlight
import org.accidetect.core.simple.SafetyLevel
import org.accidetect.core.simple.SafetyResult
import org.accidetect.core.simple.SimpleDetector

/**
 * Common basis of the integration stages 1 to 3: reads the sensors (or plays a synthetic flight) and
 * runs the detection on its own thread. Apps normally use the stages, not this class.
 *
 * All callbacks run on the main thread; after [stop] there are none.
 */
class DetectionRunner(
    context: Context,
    discipline: Discipline,
    params: ParameterSet,
    contactCount: Int,
    private val simulate: Boolean,
    onEvent: (DetectionEvent) -> Unit,
    onResult: (SafetyResult) -> Unit,
    /** Base version: GNSS only, the motion sensors stay off (see [PhoneSensors]). */
    private val gpsOnly: Boolean = false,
) {
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("accidetect").also { it.start() }
    private val handler = Handler(thread.looper)

    /** The latest result; null until the first sensor values have arrived. */
    @Volatile var result: SafetyResult? = null
        private set

    @Volatile private var stopped = false

    // The detector is only used on [thread], because the core is not thread-safe.
    private val detector = SimpleDetector(discipline, params, contactCount, onEvent = { e ->
        main.post { if (!stopped) onEvent(e) }
    }) { r ->
        result = r
        main.post { if (!stopped) onResult(r) }
    }
    private val sensors: PhoneSensors = PhoneSensors(context, handler, motionSensors = !gpsOnly) {
        if (!stopped) {
            detector.onSample(it)
            if (!simulate) sensors.setGyroscope(detector.gyroscopeNeeded)
        }
    }

    /** One line for logs: how the sensors are read (battery saving or not). */
    val sensorMode: String get() = if (simulate) "Simulation" else sensors.description

    // Without batching the phone stops delivering motion data soon after the screen goes off: then
    // the processor has to stay awake. With batching the wake-up sensors wake it every 2 s.
    private val wakeLock = (context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "accidetect:monitor")
        .apply { setReferenceCounted(false) }

    fun start() {
        @Suppress("WakelockTimeout") // released in stop(); a timeout would end monitoring unnoticed
        if (simulate || sensors.needsWakeLock) wakeLock.acquire()
        onThread {
            if (simulate) {
                playSimulation()
            } else {
                sensors.start()
                tick()
            }
        }
    }

    fun imOk() = onThread { detector.imOk() }
    fun needHelp() = onThread { detector.needHelp() }
    fun endFlight() = onThread { detector.endFlight() }
    fun report(result: ActionResult) = onThread { detector.report(result) }

    /** A location the app already has; the own GNSS then pauses (see [PhoneSensors.addLocation]). */
    fun addLocation(location: Location) = onThread { if (!simulate) sensors.addLocation(location) }

    fun stop() {
        if (stopped) return
        stopped = true
        handler.removeCallbacksAndMessages(null)
        handler.post { sensors.stop() }
        thread.quitSafely()
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun onThread(block: () -> Unit) {
        handler.post { if (!stopped) block() }
    }

    private fun tick() {
        sensors.retryLocation()
        detector.onSample(Tick(System.currentTimeMillis()))
        handler.postDelayed({ if (!stopped) tick() }, 1000)
    }

    /** Flight with impact: ten times faster up to the end of flight, then in real time. */
    private fun playSimulation() {
        val start = System.currentTimeMillis()
        val samples = SyntheticFlight(startMs = start, baro = true, doppler = false)
            .still(10.0).fly(150.0).impact(8.0).still(900.0).samples()
            .filter { !gpsOnly || it !is ImuSample }
        var index = 0
        var simNow = start
        var lastReal = SystemClock.elapsedRealtime()
        fun step() {
            if (stopped) return
            val now = SystemClock.elapsedRealtime()
            val afterFlight = (result?.level ?: SafetyLevel.NOT_READY) >= SafetyLevel.WATCH
            simNow += (now - lastReal) * (if (afterFlight) 1 else 10)
            lastReal = now
            while (index < samples.size && samples[index].tMs <= simNow) detector.onSample(samples[index++])
            if (index < samples.size) handler.postDelayed({ step() }, 50)
        }
        step()
    }
}
