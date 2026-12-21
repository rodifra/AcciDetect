/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.android.ask

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import android.graphics.drawable.GradientDrawable

/** The "Are you OK?" screen. Also appears on the lock screen; the buttons are large on purpose. */
internal class AskActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var title: TextView
    private lateinit var countdown: TextView
    private lateinit var text: TextView
    private lateinit var help: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val controller = AskController.current
        if (controller?.screen == null) return finish()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(buildUi(controller.style))
    }

    override fun onStart() {
        super.onStart()
        AskController.current?.onScreenChange = ::refresh
        tick()
    }

    override fun onStop() {
        handler.removeCallbacksAndMessages(null)
        AskController.current?.onScreenChange = null
        super.onStop()
    }

    private fun tick() {
        refresh()
        handler.postDelayed(::tick, 250)
    }

    private fun refresh() {
        if (isFinishing) return
        val controller = AskController.current
        val s = controller?.screen ?: return finish()
        val style = controller.style
        title.text = s.title
        title.setTextColor(if (s.alarm) style.alarm else style.text)
        text.text = s.text
        countdown.text = s.deadlineElapsedMs?.let {
            val left = ((it - SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0)
            style.texts.countdown.replace("{s}", left.toString())
        } ?: ""
        // Once the alarm has been raised, only "I'm OK" remains useful.
        help.visibility = if (s.deadlineElapsedMs != null) android.view.View.VISIBLE else android.view.View.GONE
    }

    private fun buildUi(style: AskStyle): ScrollView {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        title = label(34f, style.text, bold = true)
        countdown = label(28f, style.alarm, bold = true)
        text = label(20f, style.text)
        val ok = button(style.texts.ok, style.ok, style.buttonText, 120) { AskController.current?.imOk() }
        help = button(style.texts.help, style.help, style.buttonText, 80) { AskController.current?.needHelp() }
        listOf(title, countdown, text).forEach { column.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
        column.addView(Space(this), LinearLayout.LayoutParams(MATCH_PARENT, dp(24)))
        column.addView(ok)
        // Distance between the buttons, so that nobody hits the wrong one with gloves.
        column.addView(Space(this), LinearLayout.LayoutParams(MATCH_PARENT, dp(32)))
        column.addView(help)
        return ScrollView(this).apply {
            setBackgroundColor(style.background)
            fitsSystemWindows = true
            isFillViewport = true
            addView(column)
        }
    }

    private fun label(size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
        setPadding(0, dp(6), 0, dp(6))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun button(label: String, color: Int, textColor: Int, heightDp: Int, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 26f
        isAllCaps = false
        setTextColor(textColor)
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(16).toFloat() }
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(heightDp))
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
