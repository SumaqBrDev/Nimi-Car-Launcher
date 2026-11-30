package com.antigravity.nimilauncher.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.antigravity.nimilauncher.App
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Wakes the launcher when the device finishes booting so [AutoStart] can run while an activity is in front.
 * The receiver itself only does a short, time-bounded check; the long launch sequence never runs here.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as App
        val pending = goAsync()
        app.appScope.launch {
            try {
                withTimeoutOrNull(WAKE_TIMEOUT_MS) { AutoStart.wakeLauncher(app) }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val WAKE_TIMEOUT_MS = 5_000L
    }
}
