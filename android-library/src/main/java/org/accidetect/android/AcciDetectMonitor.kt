/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.Sample
import org.accidetect.core.model.Tick
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.sim.SyntheticFlight
import org.accidetect.core.simple.SafetyLevel
import org.accidetect.core.simple.SafetyResult
import org.accidetect.core.simple.SimpleDetector

/**
 * Integration stage 1 for Android: reads the sensors, detects flights and suspected accidents.
 *
 * ```kotlin
 * val safety = AcciDetectMonitor.start(context) { result ->
 *     if (result.level == SafetyLevel.SUSPECTED) askPilotOrInformSomebody(result)
 * }
 * safety.imOk()   // the pilot says that everything is fine
 * safety.stop()
 * ```
 *
 * The callback runs on the main thread whenever the level or the flying state changes.
 *
 * **This library alerts nobody.** The app decides what happens on [SafetyLevel.SUSPECTED].
 *
 * The app has to obtain the location permission (precise). Without it the level stays
 * [SafetyLevel.NOT_READY]; it changes by itself once the permission is granted. To keep working with
 * the screen off, the app needs a running foreground service of type "location", as tracking apps
 * usually have one.
 */
class AcciDetectMonitor private constructor(
    context: Context,
    discipline: Discipline,
    params: ParameterSet,
    private val simulate: Boolean,
    private val onResult: (SafetyResult) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("accidetect").also { it.start() }
    private val handler = Handler(thread.looper)

    /** The latest result; null until the first sensor values have arrived. */
    @Volatile var result: SafetyResult? = null
        private set

    @Volatile private var stopped = false

    // The detector is only used on [thread], because the core is not thread-safe.
    private val detector = SimpleDetector(discipline, params) { r ->
        result = r
        main.post { if (!stopped) onResult(r) }
    }
    private val sensors = PhoneSensors(context, handler) { if (!stopped) detector.onSample(it) }

    // Without a wake lock the phone stops delivering motion data soon after the screen goes off.
    private val wakeLock = (context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "accidetect:monitor")
        .apply { setReferenceCounted(false) }

    /** The pilot says that everything is fine: ends the current suspicion, monitoring goes on. */
    fun imOk() = onCore { detector.imOk() }

    /** The pilot has ended the flight in the app: ends the current suspicion, monitoring goes on. */
    fun endFlight() = onCore { detector.endFlight() }

    /** Ends monitoring. No more callbacks. For a new start, call [start] again. */
    fun stop() {
        if (stopped) return
        stopped = true
        handler.removeCallbacksAndMessages(null)
        handler.post { sensors.stop() }
        thread.quitSafely()
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun begin() {
        @Suppress("WakelockTimeout") // released in stop(); a timeout would end monitoring unnoticed
        wakeLock.acquire()
        if (simulate) {
            onCore { playSimulation() }
        } else {
            onCore {
                sensors.start()
                tick()
            }
        }
    }

    private fun onCore(block: () -> Unit) {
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
        val samples: List<Sample> = SyntheticFlight(startMs = start, baro = true, doppler = false)
            .still(10.0).fly(150.0).impact(8.0).still(900.0).samples()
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

    companion object {
        /**
         * Starts monitoring. Call [stop] on the returned object to end it.
         *
         * @param simulate plays a synthetic flight with an impact instead of reading the sensors, to
         * try out the integration on the ground
         */
        @JvmStatic
        @JvmOverloads
        fun start(
            context: Context,
            discipline: Discipline = Discipline.GLEITSCHIRM,
            params: ParameterSet = ParameterSet(),
            simulate: Boolean = false,
            onResult: (SafetyResult) -> Unit,
        ): AcciDetectMonitor =
            AcciDetectMonitor(context, discipline, params, simulate, onResult).also { it.begin() }
    }
}
