/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.core.util

import kotlin.math.abs
import kotlin.math.roundToLong

/** Number with a fixed number of decimals (platform-independent, without String.format). */
internal fun fmt(value: Double, decimals: Int = 1): String {
    var factor = 1L
    repeat(decimals) { factor *= 10 }
    val scaled = (value * factor).roundToLong()
    val sign = if (scaled < 0) "-" else ""
    val absolute = abs(scaled)
    val integerPart = absolute / factor
    if (decimals == 0) return "$sign$integerPart"
    val fraction = (absolute % factor).toString().padStart(decimals, '0')
    return "$sign$integerPart.$fraction"
}

internal const val STANDARD_GRAVITY = 9.80665
