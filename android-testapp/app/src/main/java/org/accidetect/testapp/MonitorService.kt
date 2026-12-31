/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorManager
import android.media.AudioAttributes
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
import org.accidetect.android.PhoneSensors
import org.accidetect.android.alert.AcciDetectAlert
import org.accidetect.android.alert.AlertContact
import org.accidetect.android.ask.AskStyle
import org.accidetect.android.ask.AskTexts
import org.accidetect.android.ask.Siren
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
import org.accidetect.core.report.IgcWriter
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
        const val ACTION_SIM_SPIRAL = "sim_spirale"
        const val ACTION_SIM_LAUNCH = "sim_start"
        const val ACTION_LIB_ALERT = "bibliothek_stufe3"
        val SIM_ACTIONS = setOf(ACTION_SIM_IMPACT, ACTION_SIM_WALK, ACTION_SIM_SPIRAL, ACTION_SIM_LAUNCH,
            ACTION_LIB_ALERT)
        const val ACTION_STOP = "stop"
        const val ACTION_RESET = "zuruecksetzen"
        const val ACTION_OK = "ok"
        const val ACTION_HELP = "hilfe"
        const val ACTION_END_FLIGHT = "flug_beenden"
        const val ACTION_ACK = "kontakt_bestaetigt"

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
        /** Start of the running tracking, for the duration on the screen. */
        @Volatile var startedAt: Long = 0
        @Volatile var isSimulation = false
        /** Last time the tracker accepted data; 0 = not yet. */
        @Volatile var trackingSentAt: Long = 0

        /** Name of the running library trial, otherwise null. */
        @Volatile var libraryTrial: String? = null
        val eventLog = ArrayDeque<String>()
        var onChange: (() -> Unit)? = null

        /** Empties history, status and countdown on the screen. */
        fun clearDisplay() {
            synchronized(eventLog) { eventLog.clear() }
            status = null
            capabilitySummary = ""
            trackingInfo = ""
            trackingSentAt = 0
            logFile = ""
            lastAlarmContact = null
        }

        fun send(context: Context, action: String) {
            val intent = Intent(context, MonitorService::class.java).setAction(action)
            if (action == ACTION_START || action in SIM_ACTIONS) {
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
    @Volatile private var uploader: TrackingUploader? = null
    private var xcTrack: XcTrackEvents? = null

    /** Counts the starts and stops; work of an older session recognises itself by it and ends. */
    @Volatile private var session = 0
    private var igcFile: BufferedWriter? = null
    private var igc: IgcWriter? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val siren by lazy { Siren(this) }

    /** A running trial of the library for stage 3 (instead of the test app's own chain). */
    private var libraryStop: (() -> Unit)? = null
    private var libraryConfirm: () -> Unit = {}
    private var contacts: List<String> = emptyList()
    private var contactLangs: List<String> = emptyList()
    private val smsSender by lazy { SmsSender(this) }
    private val smsExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private fun langOf(idx: Int) = contactLangs.getOrNull(idx) ?: settings.pilotLang
    private fun pilotName(lang: String) = settings.pilotName.ifBlank { Texts.get(lang, "pilot_default") }
    private fun tp(key: String, vararg args: Pair<String, Any>) = Texts.get(settings.pilotLang, key, *args)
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
        // Events XCTrack announces (take-off, landing, ...): only recorded for now, to learn what they carry.
        xcTrack = XcTrackEvents(this) { name, extras ->
            igcNote("XCTRACK,$name" + if (extras.isEmpty()) "" else ",$extras")
            note("XCTrack: $name" + if (extras.isEmpty()) " (no data)" else " {$extras}")
        }.also { it.start(coreHandler) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START, in SIM_ACTIONS -> if (!running) start(intent!!.action!!)
            ACTION_STOP -> stopByPilot()
            ACTION_RESET -> reset()
            ACTION_OK -> userAction(UserAction.ImOk, "IM_OK")
            ACTION_HELP -> userAction(UserAction.NeedHelp, "NEED_HELP")
            ACTION_END_FLIGHT -> userAction(UserAction.EndFlight, "END_FLIGHT")
            ACTION_ACK -> if (libraryStop != null) libraryConfirm() else coreHandler.post {
                val idx = lastAlarmContact ?: return@post
                igcNote("RESULT,CONTACT_ACK,$idx")
                core?.onActionResult(ActionResult.ContactAcknowledged(idx))
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        xcTrack?.stop()
        stopMonitoring()
        coreThread.quitSafely()
        super.onDestroy()
    }

    private fun start(mode: String) {
        // Tracking sends data; without the pilot's agreement it does not start (the app asks first).
        if (mode != ACTION_LIB_ALERT && !settings.consentGiven) {
            note("Not started: the explanation of tracking has not been agreed to yet")
            stopSelf()
            return
        }
        running = true
        simulation = mode != ACTION_START
        isSimulation = simulation
        startedAt = System.currentTimeMillis()
        val mySession = ++session
        startInForeground()
        clearDisplay()
        if (mode == ACTION_LIB_ALERT) {
            startLibraryTrial()
            changed()
            return
        }
        contacts = settings.activeContacts
        contactLangs = settings.activeContactLangs
        alarmedContacts.clear()

        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val dir = getExternalFilesDir("logs") ?: filesDir
        val prefix = if (simulation) "sim-$stamp" else stamp
        // Tracking always sends to the map and always records (the pilot agreed to both).
        uploader = TrackingUploader(settings.trackerUrl, settings.deviceName, File(dir, "$prefix-tracking.ndjson"),
            File(filesDir, TrackingUploader.PENDING_DIR)).also { it.start(); it.addRestart("Tracking started", settings.displayName) }
        acked.clear()
        alarmActive = false
        ackPoller = java.util.concurrent.Executors.newSingleThreadScheduledExecutor().also {
            it.scheduleWithFixedDelay({ runCatching { pollAcks() } }, 10, 10, java.util.concurrent.TimeUnit.SECONDS)
        }
        val target = File(dir, "$prefix.igc")
        logFile = target.absolutePath

        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "accidetect:monitor").also { it.acquire(12 * 3600 * 1000L) }

        coreHandler.post {
            if (session != mySession) return@post
            nextStatusMs = 0L
            openIgc(target)
            val profile = PilotProfile(settings.discipline, contactCount = contacts.size)
            core = AcciDetect(profile, settings.parameterSet()) { onCoreEvent(it) }
            val modeText = when (mode) {
                ACTION_SIM_IMPACT -> " (simulation impact: flight 10x speed, real time from the end of flight)"
                ACTION_SIM_WALK -> " (simulation walking: flight 10x speed, real time from the end of flight)"
                ACTION_SIM_SPIRAL -> " (simulation spiral not recovered: flight 10x speed, real time from the end of flight)"
                ACTION_SIM_LAUNCH -> " (simulation launch accident: take-off run, fall, lying still)"
                else -> ""
            }
            note("Tracking started$modeText, ${contacts.size} contact(s), SMS ${smsState()}")
            if (simulation) startSimulation(mode, mySession) else startSensors(mySession)
            scheduleTick(mySession)
        }
        changed()
    }

    /**
     * Ends monitoring completely. With [reset] the display and the tracking map also start empty.
     * Everything belonging to the old session is taken over into local variables first, so that a
     * new start right afterwards is not affected by the clean-up.
     */
    private fun stopMonitoring(reset: Boolean = false) {
        if (!running) return
        note("Tracking stopped")
        uploader?.let { it.add(TrackingJson.end(settings.deviceName, it.nextSeq(), System.currentTimeMillis(), "Tracking ended")) }
        running = false
        session++
        alarmActive = false
        stopSiren()
        libraryStop?.invoke()
        libraryStop = null
        libraryTrial = null
        ackPoller?.shutdownNow()
        ackPoller = null
        val oldUploader = uploader
        uploader = null
        val recordingPath = logFile
        coreHandler.post {
            sensors?.stop()
            sensors = null
            core = null
            igc = null
            igcFile?.close()
            igcFile = null
            // The finished recording goes to the server for research (the pilot agreed to it).
            val recording = File(recordingPath)
            val app = applicationContext
            val url = settings.trackerUrl
            val device = settings.deviceName
            if (recordingPath.isNotEmpty() && recording.isFile) Thread {
                runCatching { RecordingUploader.enqueue(app, recording) }
                val report = RecordingUploader.sendAll(app, url, device)
                if (report.isNotEmpty()) synchronized(eventLog) { eventLog.addFirst(SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date()) + "  App: " + report) }
                changed()
            }.start()
        }
        if (reset) oldUploader?.addRestart("App reset")
        // Sends what is left; can take several seconds without network.
        Thread { oldUploader?.stop() }.start()
        wakeLock?.let { if (it.isHeld) it.release() }
        notificationManager().cancel(NOTIF_ALERT)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        if (reset) clearDisplay()
        changed()
    }

    /**
     * The pilot ends monitoring. That always means "I'm OK": a running check-back or alarm is
     * ended first, so that contacts who have already been alerted receive the all-clear.
     */
    private fun stopByPilot() {
        if (libraryStop != null) { stopMonitoring(); return }
        stopSiren()
        coreHandler.post {
            igcNote("ACTION,STOP")
            core?.onUserAction(UserAction.ImOk)
            mainHandler.post { stopMonitoring() }
        }
    }

    /**
     * Back to the state before the first start. A running suspicion or alarm is ended with "I'm OK",
     * so that contacts who have already been alerted receive the all-clear.
     */
    private fun reset() {
        stopSiren()
        coreHandler.post {
            igcNote("ACTION,RESET")
            core?.onUserAction(UserAction.ImOk)
            // After the all-clear, which is also handled on the main thread.
            mainHandler.post { stopMonitoring(reset = true) }
        }
    }

    // --- Sensors ------------------------------------------------------------------------------

    private var sensors: PhoneSensors? = null

    /** The sensor code comes from the library in android-library/. */
    private fun startSensors(mySession: Int) {
        val s = PhoneSensors(this, coreHandler, motionSensors = !settings.gpsOnly) { if (session == mySession) feed(it) }
        sensors = s
        s.start()
        note(s.description)
        // With batching the wake-up sensors wake the processor; it may sleep in between.
        if (!s.needsWakeLock) wakeLock?.let { if (it.isHeld) it.release() }
        if (!s.locationActive) note("No location permission or no GNSS – position missing")
    }

    private var nextStatusMs = 0L

    /** Runs on the core thread. */
    private fun feed(sample: Sample) {
        val c = core ?: return
        igc?.add(sample)
        c.onSample(sample)
        // The gyroscope only runs in flight (spirals, SAT); outside the flight it is switched off.
        sensors?.setGyroscope(c.gyroscopeNeeded)
        if (sample.tMs >= nextStatusMs) {
            nextStatusMs = sample.tMs + 5_000
            // So that little is lost if the phone breaks in an accident.
            igcFile?.flush()
            val s = c.status()
            status = s
            uploader?.let { it.add(TrackingJson.status(settings.deviceName, it.nextSeq(), s)) }
            trackingInfo = uploader?.let { "Tracking: ${it.lastResult}" } ?: ""
            trackingSentAt = uploader?.lastSentMs ?: 0
            changed()
        }
    }

    private fun scheduleTick(mySession: Int) {
        coreHandler.postDelayed({
            if (session != mySession) return@postDelayed
            if (!simulation) feed(Tick(System.currentTimeMillis()))
            scheduleTick(mySession)
        }, 1000)
    }

    // --- Simulation ---------------------------------------------------------------------------

    /**
     * Plays an artificial flight through the same chain: the flight ten times faster, from the end of
     * flight in real time, so that check-back, siren and countdown run as in a real emergency.
     */
    private fun startSimulation(mode: String, mySession: Int) {
        val start = System.currentTimeMillis()
        val synthetic = SyntheticFlight(startMs = start, baro = true, doppler = false).still(10.0)
        val samples = when (mode) {
            ACTION_SIM_LAUNCH -> synthetic.run(6.0).impact(5.0).still(900.0).samples()
            ACTION_SIM_SPIRAL -> synthetic.fly(150.0).spiral(12.0).still(900.0).samples()
            ACTION_SIM_IMPACT -> synthetic.fly(150.0).impact(8.0).still(900.0).samples()
            else -> synthetic.fly(150.0).fly(15.0, verticalMs = -0.5).still(40.0).walk(60.0).still(60.0).samples()
        }
        var index = 0
        var simNow = start
        var lastReal = SystemClock.elapsedRealtime()
        fun step() {
            if (session != mySession) return
            val nowReal = SystemClock.elapsedRealtime()
            val afterFlight = core?.status()?.escalation?.let { it != EscalationState.INAKTIV } == true
            simNow += (nowReal - lastReal) * (if (afterFlight) 1 else 10)
            lastReal = nowReal
            while (session == mySession && index < samples.size && samples[index].tMs <= simNow) feed(samples[index++])
            if (index < samples.size) coreHandler.postDelayed({ step() }, 50)
            else note("Simulation finished")
        }
        step()
    }

    // --- Trial of the library for stage 3 -----------------------------------------------------

    /**
     * Runs a simulated impact exactly as an app would that integrates stage 3. Everything on the screen
     * comes from the library. The messages appear in the history and are sent to the contacts as SMS,
     * marked as TEST.
     */
    private fun startLibraryTrial() {
        libraryTrial = "Library stage 3 (simulated impact)"
        note("$libraryTrial. You can lock the phone now. SMS ${smsState()}")
        val real = settings.activeContacts.isNotEmpty()
        val people = settings.activeContacts.mapIndexed { i, c -> AlertContact("Contact ${i + 1}", c, settings.activeContactLangs[i]) }
            .ifEmpty { listOf(AlertContact("Example 1", "-", settings.pilotLang), AlertContact("Example 2", "-", "en")) }
        var last = 0
        val safety = AcciDetectAlert.start(this, settings.pilotName, people,
            style = AskStyle(AskTexts.forLanguage(settings.pilotLang)), simulate = true,
            onStatus = { r -> note("Stage 1: ${r.level}${if (r.flying) ", flying" else ""} ${r.reasons.joinToString("; ")}") }) { m ->
            last = m.contactIndex
            note("Stage 3 ${m.kind} to ${m.contact.name}${if (real) "" else " (no contact entered, not sent)"}: ${m.text}")
            if (real) sendSms(m.contactIndex, m.contact.address, "AcciDetect TEST: ${m.text}") { m.delivered() }
            else mainHandler.postDelayed({ m.delivered() }, 5000)
        }
        libraryStop = { safety.stop() }
        libraryConfirm = { safety.contactConfirmed(last) }
    }

    // --- Core events ------------------------------------------------------------------------

    /** Runs on the core thread (synchronously from the core). Calls back into the core only via post. */
    private fun onCoreEvent(e: DetectionEvent) {
        uploader?.let { it.add(TrackingJson.event(settings.deviceName, it.nextSeq(), e)) }
        igc?.note(e.tMs, "EVENT,${e.describe()}")
        log(e)
        when (e) {
            is DetectionEvent.SensorsChanged -> capabilitySummary = e.report.summary()
            is DetectionEvent.AskPilot -> mainHandler.post { showAlert(tp("ask_title"), tp("ask_text"), e.reasons) }
            is DetectionEvent.Siren -> mainHandler.post { startSiren() }
            is DetectionEvent.Alarm -> {
                alarmActive = true
                lastAlarmContact = e.contactIndex
                e.contactIndex?.let { alarmedContacts += it }
                mainHandler.post {
                    showAlert(tp("alarm_title"), e.contactIndex?.let { tp("alarm_text", "n" to it + 1) } ?: tp("alarm_text_none"), e.reasons)
                    sendAlarmSms(e)
                }
            }
            is DetectionEvent.AlarmDelivered -> mainHandler.post {
                stopSiren()
                showAlert(tp("delivered_title"), tp("delivered_text"), emptyList(), silent = true)
            }
            is DetectionEvent.ContactAcknowledged -> alarmActive = false
            is DetectionEvent.AllClear -> mainHandler.post {
                alarmActive = false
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
            igcNote("ACTION,$code")
            note("Input: $code")
            core?.onUserAction(action)
        }
    }

    private fun changed() = mainHandler.post { onChange?.invoke() }

    // --- Recording as IGC file (docs/IGC_Format.md) ---------------------------------------------

    private fun openIgc(target: File) {
        val manager = getSystemService(SENSOR_SERVICE) as SensorManager
        fun has(type: Int) = simulation || manager.getDefaultSensor(type) != null
        val out = target.bufferedWriter(Charsets.US_ASCII)
        igcFile = out
        igc = IgcWriter(System.currentTimeMillis(), settings.pilotName, if (simulation) "SIMULATION" else "",
            "${Build.MANUFACTURER} ${Build.MODEL}", packageManager.getPackageInfo(packageName, 0).versionName ?: "",
            gyro = has(Sensor.TYPE_GYROSCOPE), baro = has(Sensor.TYPE_PRESSURE)) { out.write(it + "\r\n") }
    }

    private fun igcNote(text: String) {
        // In a simulation the time in the file is that of the simulated flight.
        igc?.note(if (simulation) core?.status()?.tMs ?: return else System.currentTimeMillis(), text)
    }

    // --- Alerting (test) ---------------------------------------------------------------------

    /**
     * Alarm SMS in the contact's language: position as coordinates and what3words,
     * and the personal link to the live map where the contact confirms. The reasons are on the map.
     * Runs on [smsExecutor] because the what3words address may be fetched from the tracker.
     */
    private fun sendAlarmSms(e: DetectionEvent.Alarm) = smsExecutor.execute { sendAlarmSmsNow(e) }

    private fun sendAlarmSmsNow(e: DetectionEvent.Alarm) {
        if (!alarmActive) return // ended or reset in the meantime
        val idx = e.contactIndex ?: return note("No contacts entered – nobody is alerted")
        val number = contacts.getOrNull(idx) ?: return
        val lang = langOf(idx)
        val pos = e.position
        val where = if (pos != null) {
            val lat = String.format(Locale.ROOT, "%.5f", pos.lat)
            val lon = String.format(Locale.ROOT, "%.5f", pos.lon)
            val words = uploader?.fetchW3w(pos.lat, pos.lon, lang)
            Texts.get(lang, "sms_pos", "lat" to lat, "lon" to lon, "acc" to pos.accuracyM.toInt(),
                "w3w" to (words?.let { "///$it" } ?: "https://what3words.com/$lat,$lon"))
        } else Texts.get(lang, "sms_pos_unknown")
        val name = pilotName(lang)
        // The contact can only confirm on the map if this phone sends its data there.
        val text = if (uploader == null) Texts.get(lang, "sms_alarm_no_map", "name" to name, "pos" to where)
            else Texts.get(lang, "sms_alarm", "name" to name, "pos" to where, "link" to "${settings.mapUrl(lang)}&kontakt=${idx + 1}")
        val mySession = session
        sendSms(idx, number, text, stillNeeded = { session == mySession && alarmActive }) {
            coreHandler.post {
                if (session != mySession) return@post
                igcNote("RESULT,ALARM_DELIVERED,$idx")
                core?.onActionResult(ActionResult.AlarmDelivered(idx))
            }
        }
    }

    private fun sendAllClearSms() {
        alarmedContacts.forEach { idx ->
            val number = contacts.getOrNull(idx) ?: return@forEach
            val lang = langOf(idx)
            sendSms(idx, number, Texts.get(lang, "sms_allclear", "name" to pilotName(lang)))
        }
    }

    /**
     * Confirmation of an alerted contact. The alarm SMS contains a link to the tracking map; there
     * the contact confirms that they try to reach the pilot and send help if that fails. The app
     * asks the tracker for such confirmations every 10 s while an alarm is running. (Receiving SMS
     * replies would need RECEIVE_SMS, which Play Protect blocks for apps from outside the Play Store.)
     */
    @Volatile private var alarmActive = false
    private val acked = mutableSetOf<Int>()
    private var ackPoller: java.util.concurrent.ScheduledExecutorService? = null

    private fun pollAcks() {
        if (!alarmActive) return
        val up = uploader ?: return
        for (idx in up.fetchAcks()) {
            if (!acked.add(idx)) continue
            coreHandler.post {
                igcNote("RESULT,CONTACT_ACK,$idx")
                core?.onActionResult(ActionResult.ContactAcknowledged(idx))
            }
            note("Contact ${idx + 1} confirmed on the map: tries to reach the pilot and sends help otherwise")
            val lang = langOf(idx)
            contacts.getOrNull(idx)?.let { sendSms(idx, it, Texts.get(lang, "sms_thanks", "name" to pilotName(lang))) }
            mainHandler.post {
                showAlert(tp("acked_title", "n" to idx + 1), tp("acked_text"), emptyList(), silent = true)
            }
        }
    }

    private fun smsState(): String =
        (if (settings.activeContacts.isEmpty()) "no contact entered" else smsSender.obstacle())?.let { "NOT possible: $it" } ?: "ready"

    /**
     * The history shows whether the SMS has really gone out. Without network it is tried again every
     * 30 s as long as it is [stillNeeded], at most [tries] times.
     */
    private fun sendSms(idx: Int, number: String, text: String, tries: Int = 6, stillNeeded: () -> Boolean = { false }, onSent: () -> Unit = {}) {
        val mySession = session
        smsSender.send(number, text) { problem ->
            if (problem == null) onSent()
            val again = problem != null && problem != SmsSender.NO_ANSWER && smsSender.obstacle() == null && tries > 1 && stillNeeded()
            if (again) mainHandler.postDelayed({ if (stillNeeded()) sendSms(idx, number, text, tries - 1, stillNeeded, onSent) }, 30_000)
            // After a reset the history stays empty.
            if (session == mySession) note(if (problem == null) "SMS to contact ${idx + 1} sent"
                else "SMS to contact ${idx + 1} NOT sent: $problem" + if (again) " – next try in 30 s" else "")
        }
    }

    // --- Sound, vibration, notifications -----------------------------------------------------

    private fun startSiren() {
        if (running) siren.start()
    }

    private fun stopSiren() = siren.stop()

    @Suppress("DEPRECATION")
    private fun vibrator() = getSystemService(VIBRATOR_SERVICE) as Vibrator

    private fun vibrate(pattern: LongArray, repeat: Int = -1) {
        vibrator().vibrate(VibrationEffect.createWaveform(pattern, repeat))
    }

    private fun createChannels() {
        val nm = notificationManager()
        nm.createNotificationChannel(NotificationChannel(CH_MONITOR, "Tracking", NotificationManager.IMPORTANCE_LOW))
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
            .setContentTitle(Texts.get(settings.pilotLang, if (simulation) "notif_sim" else "notif_title"))
            .setContentText(Texts.get(settings.pilotLang, "notif_text"))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_MONITOR, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(NOTIF_MONITOR, n)
    }

    private fun showAlert(title: String, text: String, reasons: List<Reason>, silent: Boolean = false) {
        if (!running) return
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
            .addAction(Notification.Action.Builder(null, Texts.get(settings.pilotLang, "btn_ok"), actionIntent(ACTION_OK, 11)).build())
            .addAction(Notification.Action.Builder(null, Texts.get(settings.pilotLang, "btn_help"), actionIntent(ACTION_HELP, 12)).build())
            .build()
        notificationManager().notify(NOTIF_ALERT, n)
        if (!silent) vibrate(longArrayOf(0, 400, 200, 400))
    }
}
