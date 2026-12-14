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
 * Einfache Test-Oberfläche, im Code aufgebaut (keine Layout-Dateien), damit sie leicht anzupassen ist.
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
    private lateinit var smsCheck: CheckBox
    private lateinit var urlEdit: EditText
    private lateinit var tokenEdit: EditText
    private lateinit var deviceEdit: EditText
    private lateinit var disciplineSpinner: Spinner
    private lateinit var rawCheck: CheckBox

    private var sendingPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        setContentView(buildUi())
        loadSettings()
        requestPermissions()
    }

    override fun onResume() {
        super.onResume()
        MonitorService.onChange = { refresh() }
        tick()
        sendPendingTracking()
    }

    /** Tracking-Zeilen, die beim letzten Beenden nicht gesendet werden konnten, jetzt nachsenden. */
    private fun sendPendingTracking() {
        if (MonitorService.running || sendingPending || settings.trackerUrl.isBlank()) return
        val dir = java.io.File(filesDir, TrackingUploader.PENDING_DIR)
        val files = dir.listFiles { f -> f.name.endsWith(".ndjson") }?.toList().orEmpty()
        if (files.isEmpty()) return
        sendingPending = true
        val url = settings.trackerUrl
        val token = settings.trackerToken
        Thread {
            val msgs = files.map { f ->
                val device = java.net.URLDecoder.decode(f.name.removeSuffix(".ndjson"), "UTF-8")
                TrackingUploader(url, token, device, null, dir).sendPending()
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
        saveSettings()
    }

    private fun tick() {
        refresh()
        handler.postDelayed({ tick() }, 500)
    }

    // --- Oberfläche ---------------------------------------------------------------------------

    private fun buildUi(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }

        root += text("Test-App – ersetzt keine Notfallalarmierung. Werte nicht validiert.", 12f, Color.rgb(184, 50, 42))

        stateView = text("", 20f, Color.BLACK, bold = true)
        countdownView = text("", 28f, Color.rgb(184, 50, 42), bold = true)
        infoView = text("", 13f, Color.DKGRAY)
        root += stateView; root += countdownView; root += infoView

        alertButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        alertButtons += button("Alles OK", Color.rgb(47, 125, 79)) { MonitorService.send(this, MonitorService.ACTION_OK) }
        alertButtons += button("Hilfe!", Color.rgb(184, 50, 42)) { MonitorService.send(this, MonitorService.ACTION_HELP) }
        root += alertButtons

        startButton = button("Überwachung starten") { toggle() }
        root += startButton
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row += button("Flug beenden") { MonitorService.send(this, MonitorService.ACTION_END_FLIGHT) }
        row += button("Kontakt bestätigt (Test)") { MonitorService.send(this, MonitorService.ACTION_ACK) }
        root += row
        val sim = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sim += button("Simulation: Aufprall") { startSim(MonitorService.ACTION_SIM_IMPACT) }
        sim += button("Simulation: Gehen") { startSim(MonitorService.ACTION_SIM_WALK) }
        root += sim

        root += header("Verlauf")
        logView = text("", 12f, Color.BLACK).apply { typeface = Typeface.MONOSPACE }
        root += logView

        root += header("Pilot und Kontakte")
        nameEdit = edit("Name (erscheint in der SMS)")
        root += nameEdit
        contactEdits = (1..3).map { edit("Telefonnummer Kontakt $it", InputType.TYPE_CLASS_PHONE) }
        contactEdits.forEach { root += it }
        smsCheck = CheckBox(this).apply {
            text = "Alarm-SMS wirklich senden (sonst nur Tracking)"
            setOnCheckedChangeListener { _, on -> if (on) ensureSmsPermission() }
        }
        root += smsCheck
        disciplineSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, Discipline.entries.map { it.name })
        }
        root += disciplineSpinner

        root += header("Test-Tracking")
        urlEdit = edit("Tracker-Adresse, z. B. http://192.168.1.20:8080", InputType.TYPE_TEXT_VARIATION_URI)
        tokenEdit = edit("Token", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        deviceEdit = edit("Gerätename")
        root += urlEdit; root += tokenEdit; root += deviceEdit
        rawCheck = CheckBox(this).apply { text = "Rohdaten aufzeichnen (CSV für tools-replay)" }
        root += rawCheck

        root += button("Parameter bearbeiten") { saveSettings(); startActivity(Intent(this, ParamsActivity::class.java)) }
        root += button("Einstellungen speichern") { saveSettings(); toast("Gespeichert – gilt ab dem nächsten Start") }

        return ScrollView(this).apply { addView(root) }
    }

    private fun refresh() {
        val running = MonitorService.running
        val s = MonitorService.status
        startButton.text = if (running) "Überwachung beenden" else "Überwachung starten"

        val stage = s?.escalation ?: EscalationState.INAKTIV
        stateView.text = if (!running) "Gestoppt" else "${s?.phase ?: "Start…"} · ${stageLabel(stage)}"
        val alerting = stage == EscalationState.RUECKFRAGE || stage == EscalationState.SIRENE
        alertButtons.visibility = if (running && (alerting || stage == EscalationState.WARTEN || stage == EscalationState.ALARM)) View.VISIBLE else View.GONE

        val target = s?.deadlineMs ?: s?.askAtMs
        countdownView.text = if (running && target != null && s != null) {
            val left = ((target - s.tMs) / 1000).coerceAtLeast(0)
            (if (s.deadlineMs != null) "Alarm in " else "Rückfrage in ") + "$left s"
        } else ""

        infoView.text = buildString {
            if (running) {
                append("Sensoren: ").append(s?.sensors?.joinToString { it.name.lowercase() } ?: "–")
                append("\nVario: ").append(s?.varioSource ?: "–")
                s?.position?.let { append(String.format(java.util.Locale.ROOT, "\nPosition: %.5f, %.5f ±%.0f m", it.lat, it.lon, it.accuracyM)) }
                if (MonitorService.capabilitySummary.isNotEmpty()) append("\n").append(MonitorService.capabilitySummary)
                if (MonitorService.trackingInfo.isNotEmpty()) append("\n").append(MonitorService.trackingInfo)
                if (MonitorService.logFile.isNotEmpty()) append("\nRohdaten: ").append(MonitorService.logFile)
            }
        }
        logView.text = synchronized(MonitorService.eventLog) { MonitorService.eventLog.joinToString("\n") }
    }

    private fun stageLabel(s: EscalationState) = when (s) {
        EscalationState.INAKTIV -> "beobachtet"
        EscalationState.WARTEN -> "wartet auf Bewegung"
        EscalationState.RUECKFRAGE -> "RÜCKFRAGE"
        EscalationState.SIRENE -> "SIRENE"
        EscalationState.ALARM -> "ALARM läuft"
        EscalationState.ALLE_KONTAKTE -> "alle Kontakte alarmiert"
        EscalationState.BESTAETIGT -> "Kontakt hat bestätigt"
        EscalationState.ERLEDIGT -> "entwarnt"
    }

    private fun toggle() {
        saveSettings()
        if (MonitorService.running) {
            MonitorService.send(this, MonitorService.ACTION_STOP)
        } else {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                toast("Standortberechtigung fehlt")
                requestPermissions()
                return
            }
            MonitorService.send(this, MonitorService.ACTION_START)
        }
    }

    private fun startSim(action: String) {
        saveSettings()
        if (MonitorService.running) { toast("Zuerst die laufende Überwachung beenden"); return }
        MonitorService.send(this, action)
    }

    // --- Einstellungen ------------------------------------------------------------------------

    private fun loadSettings() {
        nameEdit.setText(settings.pilotName)
        settings.contacts.forEachIndexed { i, c -> contactEdits[i].setText(c) }
        smsCheck.isChecked = settings.smsEnabled
        urlEdit.setText(settings.trackerUrl)
        tokenEdit.setText(settings.trackerToken)
        deviceEdit.setText(settings.deviceName)
        disciplineSpinner.setSelection(settings.discipline.ordinal)
        rawCheck.isChecked = settings.recordRaw
    }

    private fun saveSettings() {
        settings.pilotName = nameEdit.text.toString()
        settings.contacts = contactEdits.map { it.text.toString() }
        settings.smsEnabled = smsCheck.isChecked
        settings.trackerUrl = urlEdit.text.toString()
        settings.trackerToken = tokenEdit.text.toString()
        settings.deviceName = deviceEdit.text.toString().ifBlank { settings.deviceName }
        settings.discipline = Discipline.entries[disciplineSpinner.selectedItemPosition]
        settings.recordRaw = rawCheck.isChecked
        if (settings.smsEnabled) ensureSmsPermission()
    }

    private fun ensureSmsPermission() {
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.SEND_SMS), REQ_SMS)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_SMS) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) { toast("SMS-Berechtigung erteilt"); return }
        // Android 13+ blockiert SEND_SMS bei Apps ausserhalb des Play Stores ohne sichtbaren Dialog.
        AlertDialog.Builder(this)
            .setTitle("SMS-Berechtigung blockiert")
            .setMessage(
                "Android sperrt SMS bei Apps, die nicht aus dem Play Store installiert wurden.\n\n" +
                    "1. Auf «App-Info öffnen» tippen.\n" +
                    "2. Oben rechts ⋮ → «Eingeschränkte Einstellungen zulassen» (bei Samsung ggf. unter «Berechtigungen»). " +
                    "Falls der Eintrag fehlt: einmal «Berechtigungen → SMS» antippen, dann erscheint er.\n" +
                    "3. Danach «Berechtigungen → SMS → Zulassen».\n\n" +
                    "Ohne SMS läuft die App weiter, Alarme erscheinen dann nur im Tracking."
            )
            .setPositiveButton("App-Info öffnen") { _, _ ->
                startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
            .setNegativeButton("Später", null)
            .show()
    }

    private fun requestPermissions() {
        val wanted = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    // --- Hilfsfunktionen ----------------------------------------------------------------------

    private companion object { const val REQ_SMS = 2 }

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
