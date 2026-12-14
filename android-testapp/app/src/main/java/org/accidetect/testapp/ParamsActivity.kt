/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.accidetect.core.params.ParameterSet
import org.accidetect.core.params.Params
import java.util.Locale

/**
 * Alle Parameter des Kerns mit Beschreibung, Einheit und Standardwert. Leere Felder = Standardwert.
 * Die Liste kommt direkt aus dem Kern ([Params.all]); neue Parameter erscheinen automatisch.
 */
class ParamsActivity : Activity() {

    private lateinit var settings: Settings
    private val edits = mutableMapOf<String, EditText>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        val current = settings.parameterSet()
        val overridden = overriddenKeys()

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }
        root.addView(TextView(this).apply {
            text = "Änderungen gelten ab dem nächsten Start der Überwachung. Leeres Feld = Standardwert."
            setTextColor(Color.DKGRAY)
        })
        for (p in Params.all) {
            root.addView(TextView(this).apply {
                text = p.key + if (p.unit.isNotEmpty()) "  [${p.unit}]" else ""
                setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
                setPadding(0, dp(14), 0, 0)
            })
            root.addView(TextView(this).apply {
                text = "${p.description} (Standard ${fmt(p.default)})"
                textSize = 12f
                setTextColor(Color.DKGRAY)
            })
            val edit = EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
                hint = fmt(p.default)
                if (p.key in overridden) setText(fmt(current[p]))
            }
            edits[p.key] = edit
            root.addView(edit)
        }
        root.addView(Button(this).apply { text = "Speichern"; setOnClickListener { save() } })
        root.addView(Button(this).apply {
            text = "Alle auf Standard zurücksetzen"
            setOnClickListener { edits.values.forEach { it.setText("") } }
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun save() {
        val text = edits.mapNotNull { (key, edit) ->
            edit.text.toString().trim().replace(',', '.').takeIf { it.isNotEmpty() }?.let { "$key = $it" }
        }.joinToString("\n")
        try {
            ParameterSet.parse(text)
            settings.paramsText = text
            Toast.makeText(this, "Gespeichert", Toast.LENGTH_SHORT).show()
            finish()
        } catch (e: IllegalArgumentException) {
            Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun overriddenKeys(): Set<String> = settings.paramsText.lineSequence()
        .map { it.substringBefore('#').substringBefore('=').trim() }.filter { it.isNotEmpty() }.toSet()

    private fun fmt(v: Double) = if (v == Math.floor(v)) String.format(Locale.ROOT, "%.0f", v) else v.toString()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
