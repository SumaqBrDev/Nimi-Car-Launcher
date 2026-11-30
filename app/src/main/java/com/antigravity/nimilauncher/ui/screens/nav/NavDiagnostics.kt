package com.antigravity.nimilauncher.ui.screens.nav

import android.Manifest
import android.app.Activity
import android.content.Context
import android.location.LocationManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.DeviceLocation
import com.antigravity.nimilauncher.navigation.NavController
import com.antigravity.nimilauncher.ui.isGranted
import kotlin.math.roundToInt

private const val MS_PER_SECOND = 1_000L
private val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused")

/**
 * Multi-line status text for screenshots from a head unit: Google Play services, location permission,
 * system location switch, enabled providers, the launcher's last fix, the last Navigator initialisation
 * and the Google terms state. [tick] re-evaluates the system state when the activity resumes.
 */
@Composable
fun navDiagnosticsText(controller: NavController, fix: DeviceLocation?, tick: Int): String {
    val context = LocalContext.current
    val lastInit by controller.lastInit.collectAsStateWithLifecycle()
    val services = remember(tick) { NavController.playServicesSummary(context) }
    val granted = remember(tick) { context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION) }
    val manager = remember { context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager }
    val systemOn = remember(tick) { manager?.isLocationEnabled == true }
    val providers = remember(tick) {
        PROVIDERS.joinToString(", ") { name -> "$name=${if (providerEnabled(manager, name)) "on" else "off"}" }
    }
    val terms = remember(tick) { controller.termsAccepted() }
    val fixText = if (fix == null) {
        stringResource(R.string.nav_diag_no_fix)
    } else {
        val ageSeconds = ((SystemClock.elapsedRealtime() - fix.elapsedMs) / MS_PER_SECOND).coerceAtLeast(0)
        stringResource(
            R.string.nav_diag_fix,
            fix.source.name,
            ageSeconds,
            fix.accuracyM?.roundToInt()?.toString() ?: "?",
        )
    }
    return stringResource(
        R.string.nav_diag_line,
        services,
        stringResource(if (granted) R.string.nav_diag_granted else R.string.nav_diag_denied),
        stringResource(if (systemOn) R.string.nav_diag_on else R.string.nav_diag_off),
        providers,
        fixText,
        lastInit,
        stringResource(if (terms) R.string.nav_diag_terms_accepted else R.string.nav_diag_terms_missing),
    )
}

/** Looks up a provider's switch, treating providers the device does not know as off. */
private fun providerEnabled(manager: LocationManager?, name: String): Boolean = try {
    manager?.isProviderEnabled(name) == true
} catch (_: IllegalArgumentException) {
    false
}

/** The activity hosting [context], needed to show the Google terms dialog; null when there is none. */
internal fun Context.asActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.asActivity()
    else -> null
}
