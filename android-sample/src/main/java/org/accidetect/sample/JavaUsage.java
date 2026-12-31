/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.sample;

import android.content.Context;
import android.util.Log;

import org.accidetect.android.AcciDetectMonitor;
import org.accidetect.core.simple.SafetyLevel;

import kotlin.Unit;

/** Stage 1 from Java, as shown in docs/Integration.md. Compiled with the example so it stays correct. */
public final class JavaUsage {
    private JavaUsage() {}

    public static AcciDetectMonitor startStage1(Context context) {
        return AcciDetectMonitor.start(context, result -> {
            if (result.getLevel() == SafetyLevel.CRITICAL_SUSPECT) {
                Log.w("AcciDetectSample", "Suspected accident: " + result.getReasons());
            }
            return Unit.INSTANCE;
        });
    }
}
