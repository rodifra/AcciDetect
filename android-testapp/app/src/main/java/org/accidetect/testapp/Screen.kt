/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.widget.ScrollView

/**
 * Wraps a screen in a ScrollView that keeps clear of the status bar, the navigation bar and the
 * keyboard. From Android 15 apps are drawn edge to edge and the window no longer shrinks for the
 * keyboard, so the keyboard height is applied as padding here. The content gets extra space at
 * the bottom so that the lowest input fields can be scrolled above the keyboard.
 */
fun Activity.scrollingScreen(content: View): ScrollView {
    content.setPadding(content.paddingLeft, content.paddingTop, content.paddingRight, content.paddingBottom + dp(240))
    val scroll = ScrollView(this).apply {
        addView(content)
        clipToPadding = false
        isFillViewport = true
    }
    scroll.setOnApplyWindowInsetsListener { v, insets ->
        if (Build.VERSION.SDK_INT >= 30) {
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
        } else {
            @Suppress("DEPRECATION")
            v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
        }
        // Keep the field being edited visible once the keyboard has changed the space.
        v.post { v.findFocus()?.let { f -> (v as ScrollView).requestChildRectangleOnScreen(f, android.graphics.Rect(0, 0, f.width, f.height), false) } }
        insets
    }
    return scroll
}

private fun Activity.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
