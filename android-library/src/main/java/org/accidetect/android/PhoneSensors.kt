/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import org.accidetect.core.model.BaroSample
import org.accidetect.core.model.GnssSample
import org.accidetect.core.model.ImuSample
import org.accidetect.core.model.Sample
import kotlin.math.abs

/**
 * Reads the phone's sensors and converts them into samples for the core: accelerometer and gyroscope
 * at 50 Hz, barometer at 10 Hz, GNSS once per second. Missing sensors are simply left out.
 *
 * **Battery:** where the phone offers wake-up variants of the motion sensors with a large enough
 * buffer, the values are delivered in batches of [BATCH_LATENCY_US] and the processor may sleep in
 * between ([batching], [needsWakeLock] false). Otherwise every value comes at once and the caller
 * has to keep the processor awake. The gyroscope can be switched off with [setGyroscope] when the
 * core does not need it (outside the flight). Locations that the app already has can be passed in
 * with [addLocation]; the own GNSS then pauses and starts again by itself when they stop.
 *
 * **Base version:** with `motionSensors = false` only GNSS (and the barometer) is read. The core
 * then runs its base version: flight, landing, strong sink and walking away from the landing point,
 * but no impacts, steps or rotation. Uses the least battery; no wake lock is needed, because the
 * locations themselves wake the processor.
 *
 * Used by [AcciDetectMonitor]; also useful on its own for apps that use the full core. [onSample] is
 * called on the thread of [handler]. Call all methods on that thread.
 */
class PhoneSensors(
    context: Context,
    private val handler: Handler,
    /** False: base version, GNSS only, accelerometer and gyroscope stay off. */
    private val motionSensors: Boolean = true,
    private val onSample: (Sample) -> Unit,
) {
    private val app = context.applicationContext
    private val sensorManager = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val locationManager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    // Sensor time (elapsedRealtimeNanos) → wall-clock time in ms
    private val clockOffsetMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()
    private fun wallMs(elapsedNanos: Long) = clockOffsetMs + elapsedNanos / 1_000_000

    private val accelerometer = if (motionSensors) pick(Sensor.TYPE_ACCELEROMETER) else null
    private val gyroscope = if (motionSensors) pick(Sensor.TYPE_GYROSCOPE) else null
    private val barometer = pick(Sensor.TYPE_PRESSURE)

    /**
     * True if the motion data comes in batches from a wake-up sensor: the processor may sleep. False
     * on phones without such a sensor or with too small a buffer: then keep a wake lock.
     */
    val batching: Boolean = accelerometer != null && accelerometer.isWakeUpSensor &&
        accelerometer.fifoMaxEventCount >= MIN_FIFO_EVENTS

    /** Without batching the phone stops delivering motion data soon after the screen goes off. */
    val needsWakeLock: Boolean get() = motionSensors && !batching

    /** One line for logs: how the sensors are read. */
    val description: String
        get() = if (!motionSensors) {
            "Base version: GNSS only, motion sensors switched off"
        } else if (batching) {
            "Battery saving: motion data in batches of ${BATCH_LATENCY_US / 1_000_000} s from wake-up sensors" +
                if (gyroscope?.isWakeUpSensor == false) " (gyroscope without wake-up variant)" else ""
        } else {
            "No battery saving possible: " + when {
                accelerometer == null -> "no accelerometer"
                !accelerometer.isWakeUpSensor -> "no wake-up accelerometer"
                else -> "sensor buffer too small (${accelerometer.fifoMaxEventCount} values)"
            } + ", the processor stays awake"
        }

    private val latencyUs get() = if (batching) BATCH_LATENCY_US else 0

    private val accelQueue = ArrayDeque<Pair<Long, FloatArray>>()
    private val gyroQueue = ArrayDeque<Pair<Long, FloatArray>>()
    private var gyroOn = false
    private var started = false
    private var lastLocation: Location? = null
    private var lastExternalMs = 0L
    private var ownLocation = false

    /** True while GNSS data arrives, from the own receiver or from the app ([addLocation]). */
    val locationActive: Boolean
        get() = ownLocation || SystemClock.elapsedRealtime() - lastExternalMs < EXTERNAL_LOCATION_TIMEOUT_MS

    fun start() {
        started = true
        register(accelerometer, ACCEL_PERIOD_US)
        register(barometer, BARO_PERIOD_US)
        setGyroscope(true)
        retryLocation()
    }

    /** Switches the gyroscope on or off, e.g. as the core's `gyroscopeNeeded` says. */
    fun setGyroscope(on: Boolean) {
        if (!started || on == gyroOn || gyroscope == null) return
        gyroOn = on
        if (on) {
            register(gyroscope, ACCEL_PERIOD_US)
        } else {
            sensorManager.unregisterListener(sensorListener, gyroscope)
            gyroQueue.clear()
            emitImu()
        }
    }

    /**
     * Starts the own GNSS if that was not possible before (e.g. the permission came later) and if the
     * app does not deliver locations itself. Call it about once per second.
     */
    @SuppressLint("MissingPermission")
    fun retryLocation(): Boolean {
        if (!started) return false
        val external = SystemClock.elapsedRealtime() - lastExternalMs < EXTERNAL_LOCATION_TIMEOUT_MS
        if (external) {
            if (ownLocation) {
                locationManager.removeUpdates(locationListener)
                ownLocation = false
            }
            return true
        }
        if (ownLocation) return true
        if (app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return false
        ownLocation = runCatching {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, handler.looper)
        }.isSuccess
        return ownLocation
    }

    /**
     * A location the app already has, e.g. from its own tracking. As long as such locations arrive
     * (at least every [EXTERNAL_LOCATION_TIMEOUT_MS]), the own GNSS pauses and uses no battery.
     */
    fun addLocation(location: Location) {
        if (!started) return
        lastExternalMs = SystemClock.elapsedRealtime()
        if (ownLocation) retryLocation()
        deliver(location)
    }

    fun stop() {
        started = false
        sensorManager.unregisterListener(sensorListener)
        locationManager.removeUpdates(locationListener)
        ownLocation = false
        gyroOn = false
        accelQueue.clear()
        gyroQueue.clear()
    }

    private fun pick(type: Int): Sensor? = sensorManager.getDefaultSensor(type, true) ?: sensorManager.getDefaultSensor(type)

    private fun register(sensor: Sensor?, periodUs: Int) {
        sensor?.let { sensorManager.registerListener(sensorListener, it, periodUs, latencyUs, handler) }
    }

    /**
     * Pairs every accelerometer value with the gyroscope value closest in time. In a batch the two
     * sensors may arrive one after the other, so an accelerometer value waits until gyroscope values
     * up to its time are there (at most [MAX_PAIRING_WAIT_MS]).
     */
    private fun emitImu() {
        while (accelQueue.isNotEmpty()) {
            val (t, a) = accelQueue.first()
            var g: FloatArray? = null
            if (gyroOn) {
                while (gyroQueue.size > 1 && gyroQueue[1].first <= t) gyroQueue.removeFirst()
                val newest = gyroQueue.lastOrNull()
                if ((newest == null || newest.first < t) && accelQueue.last().first - t < MAX_PAIRING_WAIT_MS) return
                g = gyroQueue.take(2).minByOrNull { abs(it.first - t) }?.takeIf { abs(it.first - t) < 200 }?.second
            }
            accelQueue.removeFirst()
            onSample(ImuSample(t, a[0].toDouble(), a[1].toDouble(), a[2].toDouble(),
                g?.get(0)?.toDouble(), g?.get(1)?.toDouble(), g?.get(2)?.toDouble()))
        }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val t = wallMs(e.timestamp)
            when (e.sensor.type) {
                Sensor.TYPE_GYROSCOPE -> if (gyroOn) {
                    gyroQueue.addLast(t to e.values.copyOf())
                    emitImu()
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    accelQueue.addLast(t to e.values.copyOf())
                    emitImu()
                }
                Sensor.TYPE_PRESSURE -> onSample(BaroSample(t, e.values[0].toDouble()))
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun deliver(location: Location) {
        val previous = lastLocation
        val speed = when {
            location.hasSpeed() -> location.speed.toDouble()
            previous != null && location.time > previous.time ->
                location.distanceTo(previous) / ((location.time - previous.time) / 1000.0)
            else -> 0.0
        }
        lastLocation = location
        // Android provides no vertical speed: the core estimates it from the barometer or altitude.
        onSample(GnssSample(wallMs(location.elapsedRealtimeNanos), location.latitude, location.longitude,
            if (location.hasAltitude()) location.altitude else null, speed, null,
            if (location.hasAccuracy()) location.accuracy.toDouble() else 50.0))
    }

    // Not a lambda: before Android 11 the other methods have no default implementation, and
    // switching GNSS off or on would crash the app.
    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) = deliver(location)
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
        @Deprecated("Never called on Android 10 and newer")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    companion object {
        private const val ACCEL_PERIOD_US = 20_000
        private const val BARO_PERIOD_US = 100_000

        /** Motion data in batches of 2 s: the processor wakes every 2 s instead of 50 times a second. */
        const val BATCH_LATENCY_US = 2_000_000

        /** Buffer needed for batching: 3 s of accelerometer values at 50 Hz. */
        private const val MIN_FIFO_EVENTS = 150

        private const val MAX_PAIRING_WAIT_MS = 5_000L

        /** Without a location from the app for this long, the own GNSS starts again. */
        const val EXTERNAL_LOCATION_TIMEOUT_MS = 10_000L
    }
}
