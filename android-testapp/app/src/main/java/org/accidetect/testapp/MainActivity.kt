/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings as AndroidSettings
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.EscalationState

/**
 * Simple test UI, built in code (no layout files) so it is easy to adapt.
 */
class MainActivity : Activity() {

    private lateinit var settings: Settings
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var stateView: TextView
    private lateinit var countdownView: TextView
    private lateinit var infoView: TextView
    private lateinit var logView: TextView
    private lateinit var startButton: Button
    private lateinit var alertButtons: LinearLayout

    private lateinit var nameEdit: EditText
    private lateinit var contactEdits: List<EditText>
    private lateinit var contactLangSpinners: List<Spinner>
    private lateinit var langSpinner: Spinner
    private lateinit var okButton: Button
    private lateinit var helpButton: Button
    private lateinit var smsView: TextView
    private val smsSender by lazy { SmsSender(this) }
    private lateinit var urlEdit: EditText
    private lateinit var deviceView: TextView
    private lateinit var disciplineSpinner: Spinner
    private lateinit var igcCheck: CheckBox
    private lateinit var trackingCheck: CheckBox

    private var sendingPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        setContentView(buildUi())
        loadSettings()
        // Explain first, then ask for permissions.
        if (settings.introSeen) requestPermissions() else showIntro()
    }

    override fun onResume() {
        super.onResume()
        MonitorService.onChange = { refresh() }
        tick()
        sendPendingTracking()
    }

    /** Resend tracking lines that could not be sent when monitoring was last stopped. */
    private fun sendPendingTracking() {
        if (MonitorService.running || sendingPending) return
        val dir = java.io.File(filesDir, TrackingUploader.PENDING_DIR)
        // Switched off: what has not been sent yet is not sent later either.
        if (!settings.trackingEnabled) { dir.deleteRecursively(); return }
        val files = dir.listFiles { f -> f.name.endsWith(".ndjson") }?.toList().orEmpty()
        if (files.isEmpty()) return
        sendingPending = true
        val url = settings.trackerUrl
        Thread {
            val msgs = files.map { f ->
                val device = java.net.URLDecoder.decode(f.name.removeSuffix(".ndjson"), "UTF-8")
                TrackingUploader(url, device, null, dir).sendPending()
            }.filter { it.isNotEmpty() }
            runOnUiThread {
                sendingPending = false
                if (msgs.isNotEmpty()) Toast.makeText(this, msgs.joinToString("\n"), Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    override fun onPause() {
        super.onPause()
        MonitorService.onChange = null
        handler.removeCallbacksAndMessages(null)
        saveSettings(askSms = false)
    }

    private fun tick() {
        refresh()
        handler.postDelayed({ tick() }, 500)
    }

    // --- UI ---------------------------------------------------------------------------------

    private fun buildUi(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }

        root += text("Test app – does not replace emergency alerting. Values not validated. Version ${appVersion()}", 12f, Color.rgb(184, 50, 42))

        stateView = text("", 20f, Color.BLACK, bold = true)
        countdownView = text("", 28f, Color.rgb(184, 50, 42), bold = true)
        infoView = text("", 13f, Color.DKGRAY)
        smsView = text("", 13f, Color.DKGRAY)
        root += stateView; root += countdownView; root += infoView; root += smsView

        alertButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        okButton = button("I'm OK", Color.rgb(47, 125, 79)) { MonitorService.send(this, MonitorService.ACTION_OK) }
        helpButton = button("Help!", Color.rgb(184, 50, 42)) { MonitorService.send(this, MonitorService.ACTION_HELP) }
        alertButtons += okButton
        alertButtons += helpButton
        root += alertButtons

        startButton = button("Start monitoring") { toggle() }
        root += startButton
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row += button("End flight") { MonitorService.send(this, MonitorService.ACTION_END_FLIGHT) }
        row += button("Contact confirmed (test)") { MonitorService.send(this, MonitorService.ACTION_ACK) }
        root += row
        root += button("Reset – start over") { confirmReset() }
        val sim = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sim += button("Simulation: impact") { startSim(MonitorService.ACTION_SIM_IMPACT) }
        sim += button("Simulation: walking") { startSim(MonitorService.ACTION_SIM_WALK) }
        root += sim
        val sim2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sim2 += button("Simulation: spiral") { startSim(MonitorService.ACTION_SIM_SPIRAL) }
        sim2 += button("Simulation: launch accident") { startSim(MonitorService.ACTION_SIM_LAUNCH) }
        root += sim2
        root += button("Try library: stage 3 (alert)") { startSim(MonitorService.ACTION_LIB_ALERT) }

        root += header("History")
        logView = text("", 12f, Color.BLACK).apply { typeface = Typeface.MONOSPACE }
        root += logView

        root += header("Pilot and contacts")
        nameEdit = edit("Name (appears in the SMS)")
        root += nameEdit
        root += text("Your language (prompts on this phone, your map link)", 12f, Color.DKGRAY)
        langSpinner = langSpinner()
        root += langSpinner
        root += text("Contacts and their language (SMS and map link)", 12f, Color.DKGRAY)
        contactEdits = (1..3).map { edit("Phone number contact $it", InputType.TYPE_CLASS_PHONE) }
        contactLangSpinners = (1..3).map { langSpinner() }
        contactEdits.indices.forEach { i ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(contactEdits[i], LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f))
            row.addView(contactLangSpinners[i], LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            root += row
        }
        root += text("Every alarm is really sent as SMS to these contacts, also in a simulation. The SMS are marked as TEST.", 12f, Color.rgb(184, 50, 42))
        root += button("Send test SMS to contact 1") { sendTestSms() }
        disciplineSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, Discipline.entries.map { it.name })
        }
        root += disciplineSpinner

        root += header("Test tracking")
        trackingCheck = CheckBox(this).apply { text = "Live tracking: send position and events to the tracker" }
        root += trackingCheck
        root += text("Without tracking nothing is sent, and contacts cannot confirm on the map.", 12f, Color.DKGRAY)
        root += text("Tracker address (empty = project test tracking)", 12f, Color.DKGRAY)
        urlEdit = edit(Settings.DEFAULT_TRACKER, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        root += urlEdit
        deviceView = text("", 13f, Color.BLACK).apply { setTextIsSelectable(true); typeface = Typeface.MONOSPACE }
        root += deviceView
        root += text("Anyone who knows this ID can see the position of this phone on the map. Only share the link with people who should see it.", 12f, Color.DKGRAY)
        val trackRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        trackRow += button("Open tracking map") { if (trackingOn()) startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(settings.mapUrl()))) }
        trackRow += button("Share map link") {
            if (trackingOn()) startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "AcciDetect test tracking: " + settings.mapUrl())
            }, "Share map link"))
        }
        root += trackRow
        root += button("Test tracking connection") { testTracking() }
        igcCheck = CheckBox(this).apply { text = "Record flight as IGC file (with acceleration)" }
        root += igcCheck
        root += button("Save last IGC file…") { saveLastIgc() }
        root += text("Recordings stay on this phone until you share them yourself.", 12f, Color.DKGRAY)

        root += button("Edit parameters") { saveSettings(); startActivity(Intent(this, ParamsActivity::class.java)) }
        root += button("Save settings") { saveSettings(); toast("Saved – applies from the next start") }

        root += button("Data and privacy") { showIntro() }

        return scrollingScreen(root)
    }

    private fun refresh() {
        val running = MonitorService.running
        val s = MonitorService.status
        startButton.text = if (running) "Stop monitoring" else "Start monitoring"

        val stage = s?.escalation ?: EscalationState.INAKTIV
        stateView.text = if (!running) "Stopped" else MonitorService.libraryTrial ?: "${s?.phase ?: "Starting…"} · ${stageLabel(stage)}"
        alertButtons.visibility = if (running && (stage != EscalationState.INAKTIV && stage != EscalationState.ERLEDIGT)) View.VISIBLE else View.GONE

        val target = s?.deadlineMs ?: s?.askAtMs
        countdownView.text = if (running && target != null && s != null) {
            val left = ((target - s.tMs) / 1000).coerceAtLeast(0)
            Texts.get(settings.pilotLang, if (s.deadlineMs != null) "countdown_alarm" else "countdown_ask", "s" to left)
        } else ""

        infoView.text = buildString {
            if (running) {
                append("Sensors: ").append(s?.sensors?.joinToString { it.name.lowercase() } ?: "–")
                append("\nVario: ").append(s?.varioSource ?: "–")
                s?.position?.let { append(String.format(java.util.Locale.ROOT, "\nPosition: %.5f, %.5f ±%.0f m", it.lat, it.lon, it.accuracyM)) }
                if (MonitorService.capabilitySummary.isNotEmpty()) append("\n").append(MonitorService.capabilitySummary)
                if (MonitorService.trackingInfo.isNotEmpty()) append("\n").append(MonitorService.trackingInfo)
                if (MonitorService.logFile.isNotEmpty()) append("\nIGC file: ").append(MonitorService.logFile)
            }
        }
        val contacts = contactEdits.count { it.text.isNotBlank() }
        val problem = when {
            contacts == 0 -> "NOT possible, no contact entered (below under \"Pilot and contacts\")"
            else -> smsSender.obstacle()?.let { "NOT possible, $it" }
        }
        smsView.text = "Alarm SMS: " + (problem ?: "ready, $contacts contact(s)")
        smsView.setTextColor(if (problem != null) Color.rgb(184, 50, 42) else Color.DKGRAY)
        logView.text = synchronized(MonitorService.eventLog) { MonitorService.eventLog.joinToString("\n") }
    }

    private fun stageLabel(s: EscalationState) = when (s) {
        EscalationState.INAKTIV -> "observing"
        EscalationState.WARTEN -> "waiting for movement"
        EscalationState.RUECKFRAGE -> "CHECK-BACK"
        EscalationState.SIRENE -> "SIREN"
        EscalationState.ALARM -> "ALARM running"
        EscalationState.ALLE_KONTAKTE -> "all contacts alerted"
        EscalationState.BESTAETIGT -> "contact has confirmed"
        EscalationState.ERLEDIGT -> "all-clear"
    }

    private fun toggle() {
        saveSettings()
        if (MonitorService.running) {
            MonitorService.send(this, MonitorService.ACTION_STOP)
        } else {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                toast("Location permission missing")
                requestPermissions()
                return
            }
            MonitorService.send(this, MonitorService.ACTION_START)
        }
    }

    private fun trackingOn(): Boolean {
        saveSettings()
        if (!settings.trackingEnabled) toast("Switch on live tracking first")
        return settings.trackingEnabled
    }

    private fun showIntro() {
        val lang = settings.pilotLang
        AlertDialog.Builder(this)
            .setTitle(Texts.get(lang, "intro_title"))
            .setMessage(Texts.get(lang, "intro_text"))
            .setPositiveButton(Texts.get(lang, "intro_ok")) { _, _ -> settings.introSeen = true; requestPermissions() }
            .setNeutralButton(Texts.get(lang, "intro_more")) { _, _ ->
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Settings.PRIVACY_URL.format(if (lang == "de") "" else "$lang/")))) }
            }
            .setCancelable(settings.introSeen)
            .show()
    }

    private fun testTracking() {
        if (!trackingOn()) return
        urlEdit.setText(settings.trackerUrl)
        val uploader = TrackingUploader(settings.trackerUrl, settings.deviceName, null)
        toast("Testing connection…")
        Thread {
            val result = uploader.testConnection()
            runOnUiThread { AlertDialog.Builder(this).setTitle("Test tracking").setMessage(result).setPositiveButton("OK", null).show() }
        }.start()
    }

    private fun lastIgc() = (getExternalFilesDir("logs") ?: filesDir).listFiles { f -> f.name.endsWith(".igc") }?.maxByOrNull { it.lastModified() }

    /** Android hides the app's own folder from file managers, so the person chooses where to save a copy. */
    private fun saveLastIgc() {
        val file = lastIgc()
        if (file == null) { toast("No IGC file yet"); return }
        if (MonitorService.running && file.absolutePath == MonitorService.logFile) { toast("Stop monitoring first"); return }
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, file.name), REQ_SAVE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val target = data?.data
        val file = lastIgc()
        if (requestCode != REQ_SAVE || resultCode != RESULT_OK || target == null || file == null) return
        Thread {
            val ok = runCatching { contentResolver.openOutputStream(target)!!.use { out -> file.inputStream().use { it.copyTo(out) } } }.isSuccess
            runOnUiThread { toast(if (ok) "Saved" else "Saving failed") }
        }.start()
    }

    /** Checks number, permission, SIM and network without a simulation. */
    private fun sendTestSms() {
        val number = contactEdits[0].text.toString()
        if (number.isBlank()) { toast("Enter the phone number of contact 1 first"); return }
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) { ensureSmsPermission(); return }
        AlertDialog.Builder(this)
            .setMessage("Send a test SMS to $number?")
            .setPositiveButton("Send") { _, _ ->
                toast("Sending…")
                smsSender.send(number, "AcciDetect TEST: this is only a test message, no alarm.") { problem ->
                    if (!isFinishing && !isDestroyed) AlertDialog.Builder(this).setTitle("Test SMS")
                        .setMessage(if (problem == null) "The phone has sent the SMS." else "Not sent: $problem")
                        .setPositiveButton("OK", null).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Back to the state after installation, but with all settings kept. Asks first, because a real
     * alarm may be running.
     */
    private fun confirmReset() {
        val alarm = MonitorService.running && when (MonitorService.status?.escalation) {
            EscalationState.ALARM, EscalationState.ALLE_KONTAKTE, EscalationState.BESTAETIGT -> true
            else -> false
        }
        AlertDialog.Builder(this)
            .setTitle("Start over?")
            .setMessage(
                (if (alarm) "An alarm is running. Alerted contacts will be told that you are OK.\n\n" else "") +
                    "Ends monitoring or the simulation, stops siren and alarm and empties the history and the tracking map. " +
                    "Settings, contacts, device ID and recorded files are kept."
            )
            .setPositiveButton("Reset") { _, _ -> resetAll() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun resetAll() {
        saveSettings()
        if (MonitorService.running) {
            MonitorService.send(this, MonitorService.ACTION_RESET)
        } else {
            MonitorService.clearDisplay()
            refresh()
            val dir = java.io.File(filesDir, TrackingUploader.PENDING_DIR)
            val uploader = TrackingUploader(settings.activeTrackerUrl, settings.deviceName, null, dir)
            if (uploader.enabled) Thread { uploader.sendRestart() }.start()
        }
        toast("Reset – ready for a new start")
    }

    private fun startSim(action: String) {
        saveSettings()
        if (MonitorService.running) { toast("Monitoring is running – tap \"Reset – start over\" first"); return }
        MonitorService.send(this, action)
    }

    // --- Settings ---------------------------------------------------------------------------

    private fun loadSettings() {
        nameEdit.setText(settings.pilotName)
        settings.contacts.forEachIndexed { i, c -> contactEdits[i].setText(c) }
        settings.contactLangs.forEachIndexed { i, l -> contactLangSpinners[i].setSelection(Texts.LANGS.indexOf(l)) }
        langSpinner.setSelection(Texts.LANGS.indexOf(settings.pilotLang))
        applyPilotLang()
        urlEdit.setText(settings.trackerUrl)
        deviceView.text = "Device ID: ${settings.deviceName}"
        disciplineSpinner.setSelection(settings.discipline.ordinal)
        igcCheck.isChecked = settings.recordIgc
        trackingCheck.isChecked = settings.trackingEnabled
    }

    private fun saveSettings(askSms: Boolean = true) {
        settings.pilotName = nameEdit.text.toString()
        settings.contacts = contactEdits.map { it.text.toString() }
        settings.pilotLang = Texts.LANGS[langSpinner.selectedItemPosition]
        settings.contactLangs = contactLangSpinners.map { Texts.LANGS[it.selectedItemPosition] }
        applyPilotLang()
        settings.trackerUrl = urlEdit.text.toString()
        settings.discipline = Discipline.entries[disciplineSpinner.selectedItemPosition]
        settings.recordIgc = igcCheck.isChecked
        settings.trackingEnabled = trackingCheck.isChecked
        if (askSms && settings.activeContacts.isNotEmpty()) ensureSmsPermission()
    }

    private fun langSpinner() = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, Texts.LANG_NAMES)
    }

    private fun applyPilotLang() {
        okButton.text = Texts.get(settings.pilotLang, "btn_ok")
        helpButton.text = Texts.get(settings.pilotLang, "btn_help")
    }

    private fun ensureSmsPermission() {
        val missing = listOf(Manifest.permission.SEND_SMS)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), REQ_SMS)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // An empty result only means that another permission question was already open.
        if (requestCode != REQ_SMS || grantResults.isEmpty()) return
        if (grantResults.all { it == PackageManager.PERMISSION_GRANTED }) { toast("SMS permission granted"); return }
        // Android 13+ blocks SEND_SMS for apps from outside the Play Store without a visible dialog.
        AlertDialog.Builder(this)
            .setTitle("SMS permission blocked")
            .setMessage(
                "Android blocks SMS for apps that were not installed from the Play Store.\n\n" +
                    "1. Tap \"Open app info\".\n" +
                    "2. Top right ⋮ → \"Allow restricted settings\" (on Samsung possibly under \"Permissions\"). " +
                    "If the entry is missing: tap \"Permissions → SMS\" once, then it appears.\n" +
                    "3. Then \"Permissions → SMS → Allow\".\n\n" +
                    "Without this permission no alarm SMS can be sent."
            )
            .setPositiveButton("Open app info") { _, _ ->
                startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun requestPermissions() {
        val wanted = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    // --- Helpers ----------------------------------------------------------------------------

    private companion object { const val REQ_SMS = 2; const val REQ_SAVE = 3 }

    private fun appVersion() = packageManager.getPackageInfo(packageName, 0).versionName
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private operator fun LinearLayout.plusAssign(v: View) {
        val lp = if (orientation == LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        else LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(4)
        addView(v, lp)
    }

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun header(t: String) = text(t, 15f, Color.BLACK, bold = true).apply { setPadding(0, dp(18), 0, dp(2)) }

    private fun edit(hint: String, type: Int = InputType.TYPE_CLASS_TEXT) = EditText(this).apply {
        this.hint = hint; inputType = type; isSingleLine = true
    }

    private fun button(label: String, color: Int? = null, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        gravity = Gravity.CENTER
        color?.let { setBackgroundColor(it); setTextColor(Color.WHITE); textSize = 20f }
        setOnClickListener { onClick() }
    }
}
