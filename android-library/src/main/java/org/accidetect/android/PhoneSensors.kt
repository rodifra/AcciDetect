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

/**
 * Reads the phone's sensors and converts them into samples for the core: accelerometer and gyroscope
 * at 50 Hz, barometer at 10 Hz, GNSS once per second. Missing sensors are simply left out.
 *
 * Used by [AcciDetectMonitor]; also useful on its own for apps that use the full core. [onSample] is
 * called on the thread of [handler]. Call [start], [retryLocation] and [stop] from any one thread.
 */
class PhoneSensors(
    context: Context,
    private val handler: Handler,
    private val onSample: (Sample) -> Unit,
) {
    private val app = context.applicationContext
    private val sensorManager = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val locationManager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    // Sensor time (elapsedRealtimeNanos) → wall-clock time in ms
    private val clockOffsetMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()
    private fun wallMs(elapsedNanos: Long) = clockOffsetMs + elapsedNanos / 1_000_000

    private var gyro: FloatArray? = null
    private var gyroMs = 0L
    private var lastLocation: Location? = null

    /** False as long as there is no location permission or no GNSS receiver. */
    @Volatile var locationActive = false
        private set

    fun start() {
        register(Sensor.TYPE_ACCELEROMETER, 20_000)
        register(Sensor.TYPE_GYROSCOPE, 20_000)
        register(Sensor.TYPE_PRESSURE, 100_000)
        retryLocation()
    }

    /** Starts GNSS if that was not possible before, e.g. because the permission came later. */
    @SuppressLint("MissingPermission")
    fun retryLocation(): Boolean {
        if (locationActive) return true
        if (app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return false
        locationActive = runCatching {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, handler.looper)
        }.isSuccess
        return locationActive
    }

    fun stop() {
        sensorManager.unregisterListener(sensorListener)
        locationManager.removeUpdates(locationListener)
        locationActive = false
    }

    private fun register(type: Int, periodUs: Int) {
        sensorManager.getDefaultSensor(type)?.let { sensorManager.registerListener(sensorListener, it, periodUs, handler) }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val t = wallMs(e.timestamp)
            when (e.sensor.type) {
                Sensor.TYPE_GYROSCOPE -> { gyro = e.values.copyOf(); gyroMs = t }
                Sensor.TYPE_ACCELEROMETER -> {
                    val g = gyro?.takeIf { t - gyroMs < 200 }
                    onSample(ImuSample(t, e.values[0].toDouble(), e.values[1].toDouble(), e.values[2].toDouble(),
                        g?.get(0)?.toDouble(), g?.get(1)?.toDouble(), g?.get(2)?.toDouble()))
                }
                Sensor.TYPE_PRESSURE -> onSample(BaroSample(t, e.values[0].toDouble()))
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    // Not a lambda: before Android 11 the other methods have no default implementation, and
    // switching GNSS off or on would crash the app.
    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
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
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
        @Deprecated("Never called on Android 10 and newer")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }
}
