/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.Manifest
import android.provider.Telephony
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.telephony.SmsManager
import android.util.Log
import org.accidetect.core.AcciDetect
import org.accidetect.core.CoreStatus
import org.accidetect.core.model.ActionResult
import org.accidetect.core.model.BaroSample
import org.accidetect.core.model.DetectionEvent
import org.accidetect.core.model.Effect
import org.accidetect.core.model.EscalationState
import org.accidetect.core.model.GnssSample
import org.accidetect.core.model.ImuSample
import org.accidetect.core.model.PilotProfile
import org.accidetect.core.model.Reason
import org.accidetect.core.model.Sample
import org.accidetect.core.model.Tick
import org.accidetect.core.model.UserAction
import org.accidetect.core.report.TrackingJson
import org.accidetect.core.report.describe
import org.accidetect.core.sim.SyntheticFlight
import java.io.BufferedWriter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Foreground service: reads sensors, feeds the core on its own thread and executes what the core
 * reports (check-back, siren, SMS, tracking). All calls into the core go through [coreHandler]
 * because the core is not thread-safe.
 */
class MonitorService : Service() {

    companion object {
        const val ACTION_START = "start"
        const val ACTION_SIM_IMPACT = "sim_aufprall"
        const val ACTION_SIM_WALK = "sim_gehen"
        const val ACTION_STOP = "stop"
        const val ACTION_OK = "ok"
        const val ACTION_HELP = "hilfe"
        const val ACTION_END_FLIGHT = "flug_beenden"
        const val ACTION_ACK = "kontakt_bestaetigt"
        private val ACK_WORDS = setOf("OK", "OKAY", "JA", "YES", "OUI", "SI", "SÌ", "1")
        private const val ACTION_SMS_SENT = "org.accidetect.testapp.SMS_SENT"

        private const val CH_MONITOR = "monitor"
        private const val CH_ALERT = "alert"
        private const val NOTIF_MONITOR = 1
        private const val NOTIF_ALERT = 2

        /** State for the display (written by the core thread). */
        @Volatile var running = false
        @Volatile var status: CoreStatus? = null
        @Volatile var capabilitySummary: String = ""
        @Volatile var trackingInfo: String = ""
        @Volatile var logFile: String = ""
        @Volatile var lastAlarmContact: Int? = null
        val eventLog = ArrayDeque<String>()
        var onChange: (() -> Unit)? = null

        fun send(context: Context, action: String) {
            val intent = Intent(context, MonitorService::class.java).setAction(action)
            if (action == ACTION_START || action == ACTION_SIM_IMPACT || action == ACTION_SIM_WALK) {
                context.startForegroundService(intent)
            } else if (running) {
                context.startService(intent)
            }
        }
    }

    private lateinit var settings: Settings
    private lateinit var coreThread: HandlerThread
    private lateinit var coreHandler: Handler
    private val mainHandler = Handler(Looper.getMainLooper())
    private var core: AcciDetect? = null
    private var uploader: TrackingUploader? = null
    private var raw: BufferedWriter? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var player: MediaPlayer? = null
    private var contacts: List<String> = emptyList()
    private val alarmedContacts = mutableSetOf<Int>()
    private var simulation = false

    // Conversion of sensor time (elapsedRealtimeNanos) → wall-clock time in ms
    private val clockOffsetMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()
    private fun wallMs(elapsedNanos: Long) = clockOffsetMs + elapsedNanos / 1_000_000

    // --- Life cycle ---------------------------------------------------------------------------

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        coreThread = HandlerThread("accidetect-core").also { it.start() }
        coreHandler = Handler(coreThread.looper)
        createChannels()
        val filter = IntentFilter(ACTION_SMS_SENT)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(smsReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(smsReceiver, filter)
        // Incoming SMS come from the system; only senders with BROADCAST_SMS may deliver them.
        val incoming = IntentFilter(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(replyReceiver, incoming, Manifest.permission.BROADCAST_SMS, null, Context.RECEIVER_EXPORTED)
        else registerReceiver(replyReceiver, incoming, Manifest.permission.BROADCAST_SMS, null)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START, ACTION_SIM_IMPACT, ACTION_SIM_WALK -> if (!running) start(intent.action!!)
            ACTION_STOP -> stopMonitoring()
            ACTION_OK -> userAction(UserAction.ImOk, "IM_OK")
            ACTION_HELP -> userAction(UserAction.NeedHelp, "NEED_HELP")
            ACTION_END_FLIGHT -> userAction(UserAction.EndFlight, "END_FLIGHT")
            ACTION_ACK -> coreHandler.post {
                val idx = lastAlarmContact ?: return@post
                rawLine("RESULT,CONTACT_ACK,$idx")
                core?.onActionResult(ActionResult.ContactAcknowledged(idx))
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopMonitoring()
        unregisterReceiver(smsReceiver)
        unregisterReceiver(replyReceiver)
        coreThread.quitSafely()
        super.onDestroy()
    }

    private fun start(mode: String) {
        running = true
        simulation = mode != ACTION_START
        startInForeground()
        eventLog.clear()
        status = null
        contacts = settings.activeContacts
        alarmedContacts.clear()
        lastAlarmContact = null
        nextStatusMs = 0L
        gyro = null
        lastLocation = null

        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val dir = getExternalFilesDir("logs") ?: filesDir
        val prefix = if (simulation) "sim-$stamp" else stamp
        uploader = TrackingUploader(settings.trackerUrl,
            settings.deviceName, File(dir, "$prefix-tracking.ndjson"),
            File(filesDir, TrackingUploader.PENDING_DIR)).also { it.start() }
        if (settings.recordRaw && !simulation) {
            val file = File(dir, "$prefix-raw.csv")
            raw = file.bufferedWriter().also { it.write("# AcciDetect log: t_ms,TYPE,values…\n") }
            logFile = file.absolutePath
        } else {
            logFile = ""
        }

        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "accidetect:monitor").also { it.acquire(12 * 3600 * 1000L) }

        coreHandler.post {
            val profile = PilotProfile(settings.discipline, contactCount = contacts.size)
            core = AcciDetect(profile, settings.parameterSet()) { onCoreEvent(it) }
            val modeText = when (mode) {
                ACTION_SIM_IMPACT -> " (simulation impact: flight 10x speed, real time from the end of flight)"
                ACTION_SIM_WALK -> " (simulation walking: flight 10x speed, real time from the end of flight)"
                else -> ""
            }
            note("Monitoring started$modeText, ${contacts.size} contact(s), SMS ${if (settings.smsEnabled) "on" else "off"}")
            if (simulation) startSimulation(mode == ACTION_SIM_IMPACT) else startSensors()
            scheduleTick()
        }
        changed()
    }

    private fun stopMonitoring() {
        if (!running) return
        running = false
        stopSiren()
        sensorManager().unregisterListener(sensorListener)
        locationManager().removeUpdates(locationListener)
        coreHandler.removeCallbacksAndMessages(null)
        coreHandler.post {
            note("Monitoring stopped")
            core = null
            raw?.close()
            raw = null
            uploader?.stop()
            uploader = null
        }
        wakeLock?.let { if (it.isHeld) it.release() }
        notificationManager().cancel(NOTIF_ALERT)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        changed()
    }

    // --- Sensors ------------------------------------------------------------------------------

    private fun sensorManager() = getSystemService(SENSOR_SERVICE) as SensorManager
    private fun locationManager() = getSystemService(LOCATION_SERVICE) as LocationManager

    private var gyro: FloatArray? = null
    private var gyroMs = 0L
    private var lastLocation: Location? = null

    @SuppressLint("MissingPermission")
    private fun startSensors() {
        val sm = sensorManager()
        val periodUs = 20_000 // 50 Hz
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(sensorListener, it, periodUs, coreHandler) }
        sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { sm.registerListener(sensorListener, it, periodUs, coreHandler) }
        sm.getDefaultSensor(Sensor.TYPE_PRESSURE)?.let { sm.registerListener(sensorListener, it, 100_000, coreHandler) }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            locationManager().requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, coreThread.looper)
        } else {
            note("No location permission – GNSS missing")
        }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val t = wallMs(e.timestamp)
            when (e.sensor.type) {
                Sensor.TYPE_GYROSCOPE -> { gyro = e.values.copyOf(); gyroMs = t }
                Sensor.TYPE_ACCELEROMETER -> {
                    val g = gyro?.takeIf { t - gyroMs < 200 }
                    feed(ImuSample(t, e.values[0].toDouble(), e.values[1].toDouble(), e.values[2].toDouble(),
                        g?.get(0)?.toDouble(), g?.get(1)?.toDouble(), g?.get(2)?.toDouble()))
                }
                Sensor.TYPE_PRESSURE -> feed(BaroSample(t, e.values[0].toDouble()))
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val locationListener = LocationListener { loc ->
        val t = wallMs(loc.elapsedRealtimeNanos)
        val previous = lastLocation
        val speed = when {
            loc.hasSpeed() -> loc.speed.toDouble()
            previous != null && loc.time > previous.time -> loc.distanceTo(previous) / ((loc.time - previous.time) / 1000.0)
            else -> 0.0
        }
        lastLocation = loc
        // Android provides no vertical speed: the core estimates it from the barometer or altitude.
        feed(GnssSample(t, loc.latitude, loc.longitude, if (loc.hasAltitude()) loc.altitude else null,
            speed, null, if (loc.hasAccuracy()) loc.accuracy.toDouble() else 50.0))
    }

    private var nextStatusMs = 0L

    /** Runs on the core thread. */
    private fun feed(sample: Sample) {
        val c = core ?: return
        rawSample(sample)
        c.onSample(sample)
        if (sample.tMs >= nextStatusMs) {
            nextStatusMs = sample.tMs + 5_000
            val s = c.status()
            status = s
            uploader?.let { it.add(TrackingJson.status(settings.deviceName, it.nextSeq(), s)) }
            trackingInfo = uploader?.let { if (it.enabled) "Tracking: ${it.lastResult}" else "Tracking off" } ?: ""
            changed()
        }
    }

    private fun scheduleTick() {
        coreHandler.postDelayed({
            if (!running) return@postDelayed
            if (!simulation) feed(Tick(System.currentTimeMillis()))
            scheduleTick()
        }, 1000)
    }

    // --- Simulation ---------------------------------------------------------------------------

    /**
     * Plays an artificial flight through the same chain: the flight ten times faster, from the end of
     * flight in real time, so that check-back, siren and countdown run as in a real emergency.
     */
    private fun startSimulation(impact: Boolean) {
        val start = System.currentTimeMillis()
        val flight = SyntheticFlight(startMs = start, baro = true, doppler = false)
            .still(10.0).fly(150.0)
        val samples = if (impact) flight.impact(8.0).still(900.0).samples()
        else flight.fly(15.0, verticalMs = -0.5).still(40.0).walk(60.0).still(60.0).samples()
        var index = 0
        var simNow = start
        var lastReal = SystemClock.elapsedRealtime()
        fun step() {
            if (!running) return
            val nowReal = SystemClock.elapsedRealtime()
            val afterFlight = core?.status()?.escalation?.let { it != EscalationState.INAKTIV } == true
            simNow += (nowReal - lastReal) * (if (afterFlight) 1 else 10)
            lastReal = nowReal
            while (index < samples.size && samples[index].tMs <= simNow) feed(samples[index++])
            if (index < samples.size) coreHandler.postDelayed({ step() }, 50)
            else note("Simulation finished")
        }
        step()
    }

    // --- Core events ------------------------------------------------------------------------

    /** Runs on the core thread (synchronously from the core). Calls back into the core only via post. */
    private fun onCoreEvent(e: DetectionEvent) {
        uploader?.let { it.add(TrackingJson.event(settings.deviceName, it.nextSeq(), e)) }
        log(e)
        when (e) {
            is DetectionEvent.SensorsChanged -> capabilitySummary = e.report.summary()
            is DetectionEvent.AskPilot -> mainHandler.post { showAlert("Are you OK?", "Please confirm, otherwise the alarm is raised.", e.reasons) }
            is DetectionEvent.Siren -> mainHandler.post { startSiren() }
            is DetectionEvent.Alarm -> {
                lastAlarmContact = e.contactIndex
                e.contactIndex?.let { alarmedContacts += it }
                mainHandler.post {
                    showAlert("ALARM being raised", "Contact ${(e.contactIndex ?: -1) + 1} is being alerted.", e.reasons)
                    sendAlarmSms(e)
                }
            }
            is DetectionEvent.AlarmDelivered -> mainHandler.post {
                stopSiren()
                showAlert("Alarm raised", "Help has been informed. Stay calm and move as little as possible.", emptyList(), silent = true)
            }
            is DetectionEvent.AllClear -> mainHandler.post {
                stopSiren()
                notificationManager().cancel(NOTIF_ALERT)
                if (e.revokeAlarm) sendAllClearSms()
            }
            else -> Unit
        }
        changed()
    }

    private fun log(e: DetectionEvent) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date(e.tMs))
        val reasons = when (e) {
            is DetectionEvent.FlightEnded -> e.reasons
            is DetectionEvent.AskPilot -> e.reasons
            else -> emptyList()
        }
        val text = buildString {
            append(time).append("  ").append(e.describe())
            reasons.forEach { append("\n      ").append(symbol(it)).append(" [").append(it.scenarioId).append("] ").append(it.text) }
        }
        synchronized(eventLog) {
            eventLog.addFirst(text)
            while (eventLog.size > 60) eventLog.removeLast()
        }
    }

    private fun symbol(r: Reason) = when (r.effect) {
        Effect.BEGRUENDET -> "●"
        Effect.VERSTAERKT -> "▲"
        Effect.ABGESCHWAECHT -> "▼"
        Effect.HINWEIS -> "i"
    }

    private fun note(text: String) {
        uploader?.let { it.add(TrackingJson.note(settings.deviceName, it.nextSeq(), System.currentTimeMillis(), text)) }
        synchronized(eventLog) { eventLog.addFirst(SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date()) + "  App: " + text) }
        changed()
    }

    private fun userAction(action: UserAction, code: String) {
        mainHandler.post { stopSiren() }
        coreHandler.post {
            rawLine("ACTION,$code")
            note("Input: $code")
            core?.onUserAction(action)
        }
    }

    private fun changed() = mainHandler.post { onChange?.invoke() }

    // --- Raw data (tools-replay format) ------------------------------------------------------

    private fun rawSample(s: Sample) {
        val w = raw ?: return
        when (s) {
            is ImuSample -> w.write("${s.tMs},IMU,${f(s.ax)},${f(s.ay)},${f(s.az)},${s.gx?.let(::f) ?: ""},${s.gy?.let(::f) ?: ""},${s.gz?.let(::f) ?: ""}\n")
            is GnssSample -> w.write("${s.tMs},GNSS,${s.lat},${s.lon},${s.altM ?: ""},${f(s.groundSpeedMs)},${s.verticalSpeedMs ?: ""},${f(s.horizontalAccuracyM)}\n")
            is BaroSample -> w.write("${s.tMs},BARO,${String.format(Locale.ROOT, "%.3f", s.pressureHpa)}\n")
            else -> Unit
        }
    }

    private fun rawLine(rest: String) {
        raw?.write("${System.currentTimeMillis()},$rest\n")
    }

    private fun f(v: Double) = String.format(Locale.ROOT, "%.4f", v)

    // --- Alerting (test) ---------------------------------------------------------------------

    private fun sendAlarmSms(e: DetectionEvent.Alarm) {
        val idx = e.contactIndex ?: return note("No contacts entered – tracking only")
        val number = contacts.getOrNull(idx) ?: return
        val pos = e.position
        val where = if (pos != null) String.format(Locale.ROOT,
            "Position: https://www.openstreetmap.org/?mlat=%.5f&mlon=%.5f#map=16/%.5f/%.5f (±%.0f m)",
            pos.lat, pos.lon, pos.lat, pos.lon, pos.accuracyM) else "Position unknown"
        val name = settings.pilotName.ifBlank { "Pilot" }
        val reasons = e.reasons.filter { it.effect != Effect.HINWEIS }.joinToString("; ") { "[${it.scenarioId}] ${it.text}" }
        val map = if (settings.trackerUrl.isNotBlank()) " Live map: ${settings.mapUrl()}" else ""
        val text = "AcciDetect TEST: possible accident of $name. $where.$map Reasons: $reasons. " +
            "Reply OK if you will try to reach $name and send help if you cannot reach them."
        if (!settings.smsEnabled) {
            note("SMS off – alarm to contact ${idx + 1} in tracking only")
            return
        }
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            note("SMS permission missing")
            return
        }
        try {
            val sms = if (Build.VERSION.SDK_INT >= 31) getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
            val parts = sms.divideMessage(text)
            val sent = ArrayList(parts.indices.map {
                PendingIntent.getBroadcast(this, idx * 100 + it,
                    Intent(ACTION_SMS_SENT).setPackage(packageName).putExtra("kontakt", idx).putExtra("letzter", it == parts.lastIndex),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            })
            sms.sendMultipartTextMessage(number, null, parts, sent, null)
            note("SMS to contact ${idx + 1} sent (${parts.size} part(s))")
        } catch (ex: Exception) {
            Log.e("AcciDetect", "SMS", ex)
            note("SMS failed: ${ex.message}")
        }
    }

    private fun sendAllClearSms() {
        if (!settings.smsEnabled || checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return
        val sms = if (Build.VERSION.SDK_INT >= 31) getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
        val name = settings.pilotName.ifBlank { "Pilot" }
        alarmedContacts.mapNotNull { contacts.getOrNull(it) }.forEach {
            runCatching { sms.sendTextMessage(it, null, "AcciDetect TEST: all-clear, $name is OK.", null, null) }
        }
        note("All-clear SMS to ${alarmedContacts.size} contact(s)")
    }

    /**
     * Reply of an alerted contact. "OK" (also JA, YES, OUI, SI, 1) from the number of a contact who
     * received an alarm confirms that this person tries to reach the pilot and sends help if that
     * fails. The core then stops alerting further contacts.
     */
    private val replyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!running) return
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
            messages.groupBy { it.originatingAddress.orEmpty() }.forEach { (from, parts) ->
                val body = parts.joinToString("") { it.messageBody.orEmpty() }
                val idx = alarmedContacts.firstOrNull { samePhone(contacts.getOrNull(it), from) } ?: return@forEach
                val word = body.trim().split(Regex("\\s+")).firstOrNull().orEmpty().trimEnd('.', '!', ',').uppercase()
                if (word !in ACK_WORDS) {
                    note("SMS from contact ${idx + 1} without OK: \"${body.take(80)}\"")
                    return@forEach
                }
                coreHandler.post {
                    rawLine("RESULT,CONTACT_ACK,$idx")
                    core?.onActionResult(ActionResult.ContactAcknowledged(idx))
                }
                note("Contact ${idx + 1} replied OK by SMS: tries to reach the pilot and sends help otherwise")
                val name = settings.pilotName.ifBlank { "the pilot" }
                sendSms(contacts[idx], "AcciDetect TEST: Thank you, your confirmation has been received. " +
                    "No further contacts will be alerted. Please try to reach $name now. If you cannot reach them, " +
                    "call the rescue service (Switzerland: Rega 1414, Europe: 112) and give the position from the first SMS.")
                mainHandler.post {
                    showAlert("Contact ${idx + 1} has confirmed", "$name: help is on the way. The contact is trying to reach you.", emptyList(), silent = true)
                }
            }
        }
    }

    private fun sendSms(number: String, text: String) {
        if (!settings.smsEnabled || checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return
        val sms = if (Build.VERSION.SDK_INT >= 31) getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
        runCatching { sms.sendMultipartTextMessage(number, null, sms.divideMessage(text), null, null) }
            .onFailure { note("SMS failed: ${it.message}") }
    }

    /** Compares phone numbers by their last nine digits, so that +41 79 … and 079 … match. */
    private fun samePhone(a: String?, b: String?): Boolean {
        val da = a.orEmpty().filter { it.isDigit() }.takeLast(9)
        val db = b.orEmpty().filter { it.isDigit() }.takeLast(9)
        return da.length >= 6 && da == db
    }

    /** Feedback from sending the SMS: the last part has gone out → the alarm counts as delivered. */
    private val smsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val idx = intent.getIntExtra("kontakt", -1)
            if (idx < 0 || !intent.getBooleanExtra("letzter", false)) return
            if (resultCode == Activity.RESULT_OK) {
                coreHandler.post {
                    rawLine("RESULT,ALARM_DELIVERED,$idx")
                    core?.onActionResult(ActionResult.AlarmDelivered(idx))
                }
            } else {
                note("SMS to contact ${idx + 1} not sent (code $resultCode)")
            }
        }
    }

    // --- Sound, vibration, notifications -----------------------------------------------------

    private fun startSiren() {
        if (player != null) return
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@MonitorService, uri)
                isLooping = true
                prepare()
                start()
            }
        }.getOrNull()
        vibrate(longArrayOf(0, 800, 300, 800, 300, 800), repeat = 0)
    }

    private fun stopSiren() {
        player?.runCatching { stop(); release() }
        player = null
        vibrator().cancel()
    }

    @Suppress("DEPRECATION")
    private fun vibrator() = getSystemService(VIBRATOR_SERVICE) as Vibrator

    private fun vibrate(pattern: LongArray, repeat: Int = -1) {
        vibrator().vibrate(VibrationEffect.createWaveform(pattern, repeat))
    }

    private fun createChannels() {
        val nm = notificationManager()
        nm.createNotificationChannel(NotificationChannel(CH_MONITOR, "Monitoring", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_ALERT, "Check-back and alarm", NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            setBypassDnd(true)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        })
    }

    private fun notificationManager() = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

    private fun openAppIntent() = PendingIntent.getActivity(this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun actionIntent(action: String, code: Int) = PendingIntent.getService(this, code,
        Intent(this, MonitorService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)

    private fun startInForeground() {
        val n = Notification.Builder(this, CH_MONITOR)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(if (simulation) "AcciDetect Test – simulation" else "AcciDetect Test – monitoring active")
            .setContentText("Tap to open")
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Beenden", actionIntent(ACTION_STOP, 10)).build())
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_MONITOR, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(NOTIF_MONITOR, n)
    }

    private fun showAlert(title: String, text: String, reasons: List<Reason>, silent: Boolean = false) {
        val details = reasons.filter { it.effect != Effect.HINWEIS }.joinToString("\n") { "[${it.scenarioId}] ${it.text}" }
        val n = Notification.Builder(this, CH_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(if (details.isEmpty()) text else "$text\n$details"))
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(openAppIntent())
            .setFullScreenIntent(openAppIntent(), true)
            .setOnlyAlertOnce(silent)
            .addAction(Notification.Action.Builder(null, "Alles OK", actionIntent(ACTION_OK, 11)).build())
            .addAction(Notification.Action.Builder(null, "Hilfe!", actionIntent(ACTION_HELP, 12)).build())
            .build()
        notificationManager().notify(NOTIF_ALERT, n)
        if (!silent) vibrate(longArrayOf(0, 400, 200, 400))
    }
}
