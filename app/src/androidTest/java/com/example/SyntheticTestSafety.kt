package com.example

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry

internal fun requireDisposableTestDevice() {
    val explicitlyAllowed = InstrumentationRegistry.getArguments()
        .getString("syntheticData") == "true"
    val emulator = Build.MODEL.contains("sdk_gphone") || Build.FINGERPRINT.contains("generic")
    check(explicitlyAllowed && emulator) {
        "Synthetic inbox tests replace local data. Run only on a disposable emulator with -e syntheticData true."
    }
}
