package com.antigravity.nimilauncher.service

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.MainActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Launches the user's "open at start" apps in order and then brings the launcher back.
 * Runs at most once per boot (the marker is persisted, so a process restart does not repeat it)
 * and only shortly after device boot.
 */
object AutoStart {

    private const val BOOT_WINDOW_MS = 10 * 60 * 1000L
    private const val LAUNCH_GAP_MS = 2500L
    private const val BOOT_TOLERANCE_MS = 2 * 60 * 1000L

    private val started = AtomicBoolean(false)

    /** True when the system lets the launcher start activities from the background. */
    fun canRun(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** True when the device booted recently enough for a launcher start to count as "after boot". */
    fun isRecentBoot(): Boolean = SystemClock.elapsedRealtime() < BOOT_WINDOW_MS

    /** Approximate wall-clock boot time, used to tell one boot from the next. */
    private fun bootTimeMs(): Long = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    /** True when auto-start already ran during the current boot (clock drift within [BOOT_TOLERANCE_MS] is ignored). */
    private suspend fun ranThisBoot(app: App): Boolean {
        val stored = app.settings.autoStartBootId()
        return stored != 0L && abs(stored - bootTimeMs()) < BOOT_TOLERANCE_MS
    }

    /**
     * Brings the launcher to the front after boot when there is something to auto-start, so the sequence runs
     * while an activity keeps the process alive. Used by the boot receiver.
     */
    suspend fun wakeLauncher(app: App) {
        if (!canRun(app) || app.settings.current().autoStartApps.isEmpty() || ranThisBoot(app)) return
        startSafely(app, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Starts the sequence once per boot. Does nothing without apps or the overlay grant. */
    fun run(app: App) {
        if (!started.compareAndSet(false, true)) return
        app.appScope.launch {
            val packages = app.settings.current().autoStartApps
            if (packages.isEmpty() || !canRun(app) || ranThisBoot(app)) return@launch
            app.settings.setAutoStartBootId(bootTimeMs())
            for (pkg in packages) {
                val intent = app.packageManager.getLaunchIntentForPackage(pkg) ?: continue
                startSafely(app, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                delay(LAUNCH_GAP_MS)
            }
            startSafely(
                app,
                Intent(app, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
        }
    }

    /** Starts [intent], ignoring apps that were removed or whose launch the system refuses. */
    private fun startSafely(app: App, intent: Intent) {
        try {
            app.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            return
        } catch (_: SecurityException) {
            return
        }
    }
}
