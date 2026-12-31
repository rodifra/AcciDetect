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
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings as AndroidSettings
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.accidetect.core.model.Discipline
import org.accidetect.core.model.EscalationState

/**
 * The screens of the test app, built in code (no layout files): Tracking, Flights and Settings,
 * with a navigation bar at the bottom. All texts come from [Texts] in the pilot's language.
 */
class MainActivity : Activity() {

    private lateinit var settings: Settings
    private val handler = Handler(Looper.getMainLooper())
    private val smsSender by lazy { SmsSender(this) }
    private val lang get() = settings.pilotLang
    private fun t(key: String, vararg args: Pair<String, Any>) = Texts.get(lang, key, *args)

    // Tracking page
    private lateinit var titleView: TextView
    private lateinit var checkCard: LinearLayout
    private lateinit var checkLocation: TextView
    private lateinit var checkContacts: TextView
    private lateinit var checkSms: TextView
    private lateinit var startButton: Button
    private lateinit var startHint: TextView
    private lateinit var runCard: LinearLayout
    private lateinit var durationView: TextView
    private lateinit var altitudeView: TextView
    private lateinit var liveView: TextView
    private lateinit var recView: TextView
    private lateinit var mapRow: LinearLayout
    private lateinit var stopButton: Button
    private lateinit var stopHint: TextView
    private lateinit var alertCard: LinearLayout
    private lateinit var alertTitle: TextView
    private lateinit var alertText: TextView
    private lateinit var countdownView: TextView

    // Flights page
    private lateinit var flightList: LinearLayout

    // Settings page
    private lateinit var nameEdit: EditText
    private lateinit var displayEdit: EditText
    private lateinit var langSpinner: Spinner
    private lateinit var contactEdits: List<EditText>
    private lateinit var contactLangSpinners: List<Spinner>
    private lateinit var disciplineSpinner: Spinner
    private lateinit var gpsOnlyBox: CheckBox
    private lateinit var urlEdit: EditText
    private lateinit var toolsBox: LinearLayout
    private lateinit var infoView: TextView
    private lateinit var logView: TextView

    private lateinit var pages: List<View>
    private lateinit var navItems: List<TextView>
    private var page = 0
    private var sendingPending = false
    private var saveTarget: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        build()
        // Explain first, then ask for permissions.
        if (settings.consentGiven) requestPermissions() else showConsent { requestPermissions() }
    }

    override fun onResume() {
        super.onResume()
        MonitorService.onChange = { refresh() }
        tick()
        sendPending()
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

    /** Builds the whole screen again, e.g. after the language has changed. */
    private fun build() {
        val content = FrameLayout(this)
        pages = listOf(trackingPage(), flightsPage(), settingsPage())
        pages.forEach { content.addView(it) }
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
        }
        navItems = listOf("nav_tracking", "nav_flights", "nav_settings").mapIndexed { i, key ->
            TextView(this).apply {
                text = t(key); gravity = Gravity.CENTER; textSize = 14f
                setPadding(0, dp(14), 0, dp(14))
                setOnClickListener { show(i) }
            }.also { nav.addView(it, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)) }
        }
        val line = View(this).apply { setBackgroundColor(LINE) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
            addView(nav, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        // From Android 15 apps are drawn edge to edge: keep clear of the system bars and the keyboard.
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(root)
        loadSettings()
        show(page)
        refresh()
    }

    private fun show(index: Int) {
        if (page == 2 && index != 2) saveSettings()
        page = index
        pages.forEachIndexed { i, v -> v.visibility = if (i == index) View.VISIBLE else View.GONE }
        navItems.forEachIndexed { i, v ->
            v.setTextColor(if (i == index) CORAL else MUTED)
            v.setTypeface(null, if (i == index) Typeface.BOLD else Typeface.NORMAL)
        }
        if (index == 1) showFlights()
    }

    // --- Tracking -------------------------------------------------------------------------------

    private fun trackingPage(): View {
        val root = column()
        titleView = text("", 22f, NAVY, bold = true)
        root += titleView

        alertCard = card().apply { gravity = Gravity.CENTER_HORIZONTAL }
        alertTitle = text("", 24f, NAVY, bold = true).apply { gravity = Gravity.CENTER }
        alertText = text("", 15f, MUTED).apply { gravity = Gravity.CENTER }
        countdownView = text("", 48f, RED, bold = true).apply { gravity = Gravity.CENTER }
        alertCard += alertTitle; alertCard += alertText; alertCard += countdownView
        alertCard += bigButton(t("btn_ok"), GREEN, 26f, 28) { MonitorService.send(this, MonitorService.ACTION_OK) }
        alertCard += bigButton(t("btn_help"), RED, 18f, 14) { MonitorService.send(this, MonitorService.ACTION_HELP) }
        root += alertCard

        checkCard = card()
        checkLocation = text("", 16f, NAVY).apply { setOnClickListener { requestPermissions() } }
        checkContacts = text("", 16f, NAVY).apply { setOnClickListener { show(2) } }
        checkSms = text("", 16f, NAVY).apply { setOnClickListener { show(2) } }
        listOf(checkLocation, checkContacts, checkSms).forEach { it.setPadding(0, dp(6), 0, dp(6)); checkCard += it }
        root += checkCard
        startButton = bigButton(t("btn_start"), NAVY, 20f, 26) { startTracking(MonitorService.ACTION_START) }
        root += startButton
        startHint = text(t("start_hint"), 14f, MUTED).apply { gravity = Gravity.CENTER }
        root += startHint

        runCard = card()
        val numbers = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        durationView = text("", 26f, NAVY, bold = true)
        altitudeView = text("", 26f, NAVY, bold = true)
        numbers += labelled(t("lbl_duration"), durationView)
        numbers += labelled(t("lbl_alt"), altitudeView)
        runCard += numbers
        liveView = text("", 15f, NAVY).apply { setPadding(0, dp(12), 0, 0) }
        recView = text("", 15f, NAVY).apply { setPadding(0, dp(6), 0, 0) }
        runCard += liveView; runCard += recView
        root += runCard
        mapRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        mapRow += outlineButton(t("btn_map")) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(settings.sharedMapUrl()))) }
        mapRow += outlineButton(t("btn_share")) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, t("share_text", "url" to settings.sharedMapUrl()))
            }, t("btn_share")))
        }
        root += mapRow
        stopButton = outlineButton(t("btn_stop_hold")) { toast(t("stop_tap")) }.apply {
            setOnLongClickListener { MonitorService.send(this@MainActivity, MonitorService.ACTION_STOP); true }
            setPadding(0, dp(16), 0, dp(16))
        }
        root += stopButton
        stopHint = text(t("stop_hint"), 14f, MUTED).apply { gravity = Gravity.CENTER }
        root += stopHint
        return scroll(root)
    }

    private fun refresh() {
        val running = MonitorService.running
        val s = MonitorService.status
        val stage = s?.escalation ?: EscalationState.INAKTIV
        val alert = running && stage != EscalationState.INAKTIV && stage != EscalationState.ERLEDIGT

        titleView.text = when {
            !running -> t("ready_title")
            MonitorService.libraryTrial != null -> MonitorService.libraryTrial
            MonitorService.isSimulation -> t("running_sim")
            else -> t("running_title")
        }
        titleView.setTextColor(if (running) GREEN else NAVY)
        checkCard.visible(!running); startButton.visible(!running); startHint.visible(!running)
        runCard.visible(running); mapRow.visible(running); stopButton.visible(running); stopHint.visible(running)
        alertCard.visible(alert)

        // Checklist before the start
        val located = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        checkLocation.check(located, t(if (located) "chk_location_ok" else "chk_location_no"))
        val contacts = settings.activeContacts.size
        checkContacts.check(contacts > 0, if (contacts > 0) t("chk_contacts", "n" to contacts) else t("chk_contacts_none"))
        val obstacle = if (contacts == 0) null else smsSender.obstacle()
        checkSms.visible(contacts > 0)
        checkSms.check(obstacle == null, if (obstacle == null) t("chk_sms_ok") else t("chk_sms_no", "why" to obstacle))

        // While tracking
        if (running) {
            val secs = ((System.currentTimeMillis() - MonitorService.startedAt) / 1000).coerceAtLeast(0)
            durationView.text = String.format(Locale.ROOT, "%d:%02d", secs / 3600, secs / 60 % 60)
            altitudeView.text = s?.position?.altM?.let { "${it.toInt()} m" } ?: "–"
            val sent = MonitorService.trackingSentAt
            liveView.text = "● " + t("live_ok") + "\n   " +
                if (sent > 0) t("live_sent", "s" to ago(sent)) else t("live_wait")
            liveView.setTextColor(if (sent > 0) GREEN else MUTED)
            recView.text = "● " + t("rec_running")
            recView.setTextColor(GREEN)
        }

        // Check-back and alarm
        if (alert) {
            alertTitle.text = when (stage) {
                EscalationState.ALARM, EscalationState.ALLE_KONTAKTE -> t("alarm_title")
                EscalationState.BESTAETIGT -> t("acked_title", "n" to ((MonitorService.lastAlarmContact ?: 0) + 1))
                else -> t("ask_title")
            }
            alertText.text = when (stage) {
                EscalationState.ALARM -> MonitorService.lastAlarmContact?.let { t("alarm_text", "n" to it + 1) } ?: t("alarm_text_none")
                EscalationState.BESTAETIGT -> t("acked_text")
                EscalationState.WARTEN -> stageLabel(stage)
                else -> t("ask_text")
            }
            val target = s?.deadlineMs ?: s?.askAtMs
            countdownView.text = if (target != null && s != null) {
                val left = ((target - s.tMs) / 1000).coerceAtLeast(0)
                String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60)
            } else ""
        }

        if (::infoView.isInitialized) {
            infoView.text = buildString {
                append(t("device_id", "id" to settings.deviceName))
                if (running) {
                    append("\n").append(s?.phase ?: "…").append(" · ").append(stageLabel(stage))
                    append("\nSensors: ").append(s?.sensors?.joinToString { it.name.lowercase() } ?: "–")
                    if (MonitorService.capabilitySummary.isNotEmpty()) append("\n").append(MonitorService.capabilitySummary)
                    if (MonitorService.trackingInfo.isNotEmpty()) append("\n").append(MonitorService.trackingInfo)
                    if (MonitorService.logFile.isNotEmpty()) append("\nIGC: ").append(MonitorService.logFile)
                }
            }
            logView.text = synchronized(MonitorService.eventLog) { MonitorService.eventLog.joinToString("\n") }
        }
    }

    private fun stageLabel(s: EscalationState) = t(when (s) {
        EscalationState.INAKTIV -> "state_watch"
        EscalationState.WARTEN -> "state_wait"
        EscalationState.RUECKFRAGE -> "state_ask"
        EscalationState.SIRENE -> "state_siren"
        EscalationState.ALARM -> "state_alarm"
        EscalationState.ALLE_KONTAKTE -> "state_all"
        EscalationState.BESTAETIGT -> "state_acked"
        EscalationState.ERLEDIGT -> "state_clear"
    })

    /** Starts tracking or a simulation; asks for agreement and location first if needed. */
    private fun startTracking(action: String) {
        saveSettings()
        if (MonitorService.running) { toast(t("running_block")); return }
        if (!settings.consentGiven) { showConsent { startTracking(action) }; return }
        if (action == MonitorService.ACTION_START &&
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions()
            return
        }
        MonitorService.send(this, action)
    }

    /**
     * What tracking does, before the first start and again when it changes. Agreeing is needed for
     * tracking; "Not now" leaves the app usable for reading and settings.
     */
    private fun showConsent(onAgree: () -> Unit) {
        val text = SpannableStringBuilder()
        fun section(head: String, body: String) {
            val start = text.length
            text.append(head)
            text.setSpan(StyleSpan(Typeface.BOLD), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.append("\n").append(body).append("\n\n")
        }
        section(t("consent_live_h"), t("consent_live"))
        section(t("consent_rec_h"), t("consent_rec"))
        section(t("consent_sms_h"), t("consent_sms"))
        text.append(t("consent_test"))
        AlertDialog.Builder(this)
            .setTitle(t("consent_title"))
            .setMessage(text)
            .setPositiveButton(t("consent_ok")) { _, _ -> settings.consentGiven = true; onAgree() }
            .setNegativeButton(t("consent_later")) { _, _ -> if (!settings.consentGiven) toast(t("consent_needed")) }
            .setNeutralButton(t("consent_privacy")) { _, _ ->
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Settings.PRIVACY_URL.format(if (lang == "de") "" else "$lang/")))) }
            }
            .setCancelable(false)
            .show()
    }

    // --- Flights --------------------------------------------------------------------------------

    private fun flightsPage(): View {
        val root = column()
        root += text(t("flights_title"), 22f, NAVY, bold = true)
        root += text(t("flights_hint"), 14f, MUTED)
        root += outlineButton(t("btn_upload_now")) { sendPending(force = true) }
        flightList = column().apply { setPadding(0, 0, 0, 0) }
        root += flightList
        return scroll(root)
    }

    private fun recordings() = (getExternalFilesDir("logs") ?: filesDir)
        .listFiles { f -> f.name.endsWith(".igc") }.orEmpty().sortedByDescending { it.lastModified() }

    private fun showFlights() {
        flightList.removeAllViews()
        val files = recordings()
        if (files.isEmpty()) { flightList += text(t("flights_none"), 15f, MUTED); return }
        val waiting = RecordingUploader.waiting(this).toSet()
        val done = RecordingUploader.uploaded(this)
        val date = SimpleDateFormat("d.M.yyyy HH:mm", Locale.ROOT)
        for (f in files.take(50)) {
            val name = f.nameWithoutExtension
            val runningNow = MonitorService.running && f.absolutePath == MonitorService.logFile
            val state = when {
                runningNow -> t("fl_running")
                name in done -> t("fl_uploaded")
                name in waiting -> t("fl_waiting")
                else -> t("fl_local")
            }
            val c = card()
            c += text(date.format(Date(f.lastModified())) + if (name.startsWith("sim-")) " · " + t("fl_sim") else "", 16f, NAVY, bold = true)
            c += text(String.format(Locale.ROOT, "%.1f MB · %s", f.length() / 1e6, state), 14f, if (name in done) GREEN else MUTED)
            if (!runningNow) c += outlineButton(t("btn_save")) { saveCopy(f) }
            flightList += c
        }
    }

    /** Android hides the app's own folder from file managers, so the person chooses where to save a copy. */
    private fun saveCopy(file: File) {
        saveTarget = file
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, file.name), REQ_SAVE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val target = data?.data
        val file = saveTarget
        if (requestCode != REQ_SAVE || resultCode != RESULT_OK || target == null || file == null) return
        Thread {
            val ok = runCatching { contentResolver.openOutputStream(target)!!.use { out -> file.inputStream().use { it.copyTo(out) } } }.isSuccess
            runOnUiThread { toast(t(if (ok) "saved" else "save_failed")) }
        }.start()
    }

    /** Sends tracking lines and recordings that are still waiting, in the background. */
    private fun sendPending(force: Boolean = false) {
        if (MonitorService.running || sendingPending) return
        sendingPending = true
        if (force) toast(t("uploading"))
        val url = settings.trackerUrl
        val device = settings.deviceName
        val dir = File(filesDir, TrackingUploader.PENDING_DIR)
        Thread {
            val msgs = dir.listFiles { f -> f.name.endsWith(".ndjson") }.orEmpty().map { f ->
                val d = java.net.URLDecoder.decode(f.name.removeSuffix(".ndjson"), "UTF-8")
                TrackingUploader(url, d, null, dir).sendPending()
            }.toMutableList()
            msgs += RecordingUploader.sendAll(this, url, device)
            runOnUiThread {
                sendingPending = false
                val shown = msgs.filter { it.isNotEmpty() }
                if (shown.isNotEmpty() && (force || shown.any { "uploaded" in it })) Toast.makeText(this, shown.joinToString("\n"), Toast.LENGTH_LONG).show()
                if (page == 1) showFlights()
            }
        }.start()
    }

    // --- Settings -------------------------------------------------------------------------------

    private fun settingsPage(): View {
        val root = column()
        root += text(t("nav_settings"), 22f, NAVY, bold = true)

        val pilot = card()
        pilot += header(t("set_pilot"))
        nameEdit = edit(t("set_name")); pilot += nameEdit
        displayEdit = edit(t("set_display")); pilot += displayEdit
        pilot += text(t("set_lang"), 13f, MUTED)
        langSpinner = langSpinner(); pilot += langSpinner
        pilot += text(t("set_discipline"), 13f, MUTED)
        disciplineSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, Discipline.entries.map { it.name })
        }
        pilot += disciplineSpinner
        gpsOnlyBox = CheckBox(this).apply { text = t("set_gps_only"); textSize = 15f; minHeight = dp(48) }
        pilot += gpsOnlyBox
        pilot += text(t("set_gps_only_note"), 13f, MUTED)
        root += pilot

        val contacts = card()
        contacts += header(t("set_contacts"))
        contactEdits = (1..3).map { edit(t("set_contact_hint", "n" to it), InputType.TYPE_CLASS_PHONE) }
        contactLangSpinners = (1..3).map { langSpinner() }
        contactEdits.indices.forEach { i ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(contactEdits[i], LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f))
            row.addView(contactLangSpinners[i], LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            contacts += row
        }
        contacts += text(t("set_contacts_note"), 13f, RED)
        contacts += outlineButton(t("btn_test_sms")) { sendTestSms() }
        root += contacts

        root += outlineButton(t("btn_privacy")) { showConsent {} }

        val tools = card()
        val toolsHead = header("▸ " + t("set_tools"))
        tools += toolsHead
        toolsBox = column().apply { setPadding(0, 0, 0, 0); visibility = View.GONE }
        toolsHead.setOnClickListener {
            val open = toolsBox.visibility != View.VISIBLE
            toolsBox.visibility = if (open) View.VISIBLE else View.GONE
            toolsHead.text = (if (open) "▾ " else "▸ ") + t("set_tools")
        }
        toolsBox += text(t("set_tools_hint"), 13f, RED)
        toolsBox += outlineButton(t("sim_impact")) { startTracking(MonitorService.ACTION_SIM_IMPACT) }
        toolsBox += outlineButton(t("sim_walk")) { startTracking(MonitorService.ACTION_SIM_WALK) }
        toolsBox += outlineButton(t("sim_spiral")) { startTracking(MonitorService.ACTION_SIM_SPIRAL) }
        toolsBox += outlineButton(t("sim_launch")) { startTracking(MonitorService.ACTION_SIM_LAUNCH) }
        toolsBox += outlineButton(t("lib_trial")) { saveSettings(); if (MonitorService.running) toast(t("running_block")) else MonitorService.send(this, MonitorService.ACTION_LIB_ALERT) }
        toolsBox += outlineButton(t("btn_end_flight")) { MonitorService.send(this, MonitorService.ACTION_END_FLIGHT) }
        toolsBox += outlineButton(t("btn_ack_test")) { MonitorService.send(this, MonitorService.ACTION_ACK) }
        toolsBox += outlineButton(t("btn_reset")) { confirmReset() }
        toolsBox += text(t("tracker_addr"), 13f, MUTED)
        urlEdit = edit(Settings.DEFAULT_TRACKER, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        toolsBox += urlEdit
        toolsBox += outlineButton(t("btn_test_conn")) { testTracking() }
        toolsBox += text(t("device_id_hint"), 13f, MUTED)
        infoView = text("", 13f, NAVY).apply { setTextIsSelectable(true); typeface = Typeface.MONOSPACE }
        toolsBox += infoView
        toolsBox += outlineButton(t("btn_params")) { saveSettings(); startActivity(Intent(this, ParamsActivity::class.java)) }
        toolsBox += header(t("history"))
        logView = text("", 12f, NAVY).apply { typeface = Typeface.MONOSPACE }
        toolsBox += logView
        tools += toolsBox
        root += tools

        root += text(t("version", "v" to (appVersion() ?: "")), 12f, MUTED).apply { gravity = Gravity.CENTER }
        return scroll(root)
    }

    private fun loadSettings() {
        nameEdit.setText(settings.pilotName)
        displayEdit.setText(settings.displayName)
        settings.contacts.forEachIndexed { i, c -> contactEdits[i].setText(c) }
        settings.contactLangs.forEachIndexed { i, l -> contactLangSpinners[i].setSelection(Texts.LANGS.indexOf(l)) }
        langSpinner.setSelection(Texts.LANGS.indexOf(settings.pilotLang))
        urlEdit.setText(settings.trackerUrl)
        disciplineSpinner.setSelection(settings.discipline.ordinal)
        gpsOnlyBox.isChecked = settings.gpsOnly
    }

    private fun saveSettings(askSms: Boolean = true) {
        val oldLang = settings.pilotLang
        settings.pilotName = nameEdit.text.toString()
        settings.displayName = displayEdit.text.toString()
        settings.contacts = contactEdits.map { it.text.toString() }
        settings.pilotLang = Texts.LANGS[langSpinner.selectedItemPosition]
        settings.contactLangs = contactLangSpinners.map { Texts.LANGS[it.selectedItemPosition] }
        settings.trackerUrl = urlEdit.text.toString()
        settings.discipline = Discipline.entries[disciplineSpinner.selectedItemPosition]
        settings.gpsOnly = gpsOnlyBox.isChecked
        if (askSms && settings.activeContacts.isNotEmpty()) ensureSmsPermission()
        if (settings.pilotLang != oldLang) handler.post { build() }
    }

    private fun testTracking() {
        saveSettings()
        urlEdit.setText(settings.trackerUrl)
        val uploader = TrackingUploader(settings.trackerUrl, settings.deviceName, null)
        toast("…")
        Thread {
            val result = uploader.testConnection()
            runOnUiThread { AlertDialog.Builder(this).setTitle(t("btn_test_conn")).setMessage(result).setPositiveButton("OK", null).show() }
        }.start()
    }

    /** Checks number, permission, SIM and network without a simulation. */
    private fun sendTestSms() {
        saveSettings(askSms = false)
        val number = contactEdits[0].text.toString()
        if (number.isBlank()) { toast(t("set_contact_hint", "n" to 1)); return }
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) { ensureSmsPermission(); return }
        AlertDialog.Builder(this)
            .setMessage("${t("btn_test_sms")}: $number?")
            .setPositiveButton("OK") { _, _ ->
                smsSender.send(number, "AcciDetect TEST: this is only a test message, no alarm.") { problem ->
                    if (!isFinishing && !isDestroyed) AlertDialog.Builder(this).setTitle(t("btn_test_sms"))
                        .setMessage(if (problem == null) "The phone has sent the SMS." else "Not sent: $problem")
                        .setPositiveButton("OK", null).show()
                }
            }
            .setNegativeButton(t("consent_later"), null)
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
            .setTitle(t("btn_reset"))
            .setMessage(
                (if (alarm) "An alarm is running. Alerted contacts will be told that you are OK.\n\n" else "") +
                    "Ends tracking or the simulation, stops siren and alarm and empties the history and the map. " +
                    "Settings, contacts, device ID and recordings are kept."
            )
            .setPositiveButton("OK") { _, _ -> resetAll() }
            .setNegativeButton(t("consent_later"), null)
            .show()
    }

    private fun resetAll() {
        saveSettings()
        if (MonitorService.running) {
            MonitorService.send(this, MonitorService.ACTION_RESET)
        } else {
            MonitorService.clearDisplay()
            refresh()
            val dir = File(filesDir, TrackingUploader.PENDING_DIR)
            val uploader = TrackingUploader(settings.trackerUrl, settings.deviceName, null, dir)
            if (uploader.enabled) Thread { uploader.sendRestart() }.start()
        }
    }

    private fun langSpinner() = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, Texts.LANG_NAMES)
    }

    // --- Permissions ----------------------------------------------------------------------------

    private fun ensureSmsPermission() {
        val missing = listOf(Manifest.permission.SEND_SMS)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQ_SMS)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // An empty result only means that another permission question was already open.
        if (requestCode != REQ_SMS || grantResults.isEmpty()) return
        if (grantResults.all { it == PackageManager.PERMISSION_GRANTED }) return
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
            .setNegativeButton(t("consent_later"), null)
            .show()
    }

    private fun requestPermissions() {
        val wanted = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    // --- Building blocks ------------------------------------------------------------------------

    private companion object {
        const val REQ_SMS = 2
        const val REQ_SAVE = 3
        val NAVY = Color.rgb(0x13, 0x21, 0x3a)
        val CORAL = Color.rgb(0xa8, 0x43, 0x2c)
        val GREEN = Color.rgb(0x1d, 0x7a, 0x46)
        val RED = Color.rgb(0xa8, 0x32, 0x2a)
        val BG = Color.rgb(0xf3, 0xf5, 0xf7)
        val MUTED = Color.rgb(0x5a, 0x65, 0x77)
        val LINE = Color.rgb(0xd9, 0xde, 0xe5)
    }

    private fun appVersion() = packageManager.getPackageInfo(packageName, 0).versionName
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    private fun View.visible(on: Boolean) { visibility = if (on) View.VISIBLE else View.GONE }

    private fun ago(tMs: Long): String {
        val s = ((System.currentTimeMillis() - tMs) / 1000).coerceAtLeast(0)
        return if (s < 90) "$s s" else "${s / 60} min"
    }

    private fun TextView.check(ok: Boolean, label: String) {
        text = (if (ok) "✓  " else "✗  ") + label
        setTextColor(if (ok) NAVY else RED)
    }

    private operator fun LinearLayout.plusAssign(v: View) {
        val lp = if (orientation == LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        else LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(if (orientation == LinearLayout.HORIZONTAL) dp(4) else 0, dp(6), if (orientation == LinearLayout.HORIZONTAL) dp(4) else 0, dp(6))
        addView(v, lp)
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(24)) }

    private fun scroll(content: View) = ScrollView(this).apply { addView(content); isFillViewport = true }

    private fun rounded(fill: Int, stroke: Int? = null) = GradientDrawable().apply {
        cornerRadius = dp(12).toFloat()
        setColor(fill)
        stroke?.let { setStroke(dp(1), it) }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(Color.WHITE)
        setPadding(dp(16), dp(12), dp(16), dp(12))
    }

    private fun labelled(label: String, value: TextView) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(text(label, 13f, MUTED))
        addView(value)
    }

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun header(t: String) = text(t, 16f, NAVY, bold = true).apply { setPadding(0, dp(4), 0, dp(4)) }

    private fun edit(hint: String, type: Int = InputType.TYPE_CLASS_TEXT) = EditText(this).apply {
        this.hint = hint; inputType = type; isSingleLine = true
    }

    private fun bigButton(label: String, color: Int, size: Float, padDp: Int, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = size; setTextColor(Color.WHITE)
        setTypeface(typeface, Typeface.BOLD)
        background = rounded(color)
        setPadding(dp(12), dp(padDp), dp(12), dp(padDp))
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

    private fun outlineButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 15f; setTextColor(NAVY)
        background = rounded(Color.WHITE, NAVY)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }
}
