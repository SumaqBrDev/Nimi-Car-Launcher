package com.antigravity.nimilauncher.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.plans.NavLinks
import com.antigravity.nimilauncher.data.plans.TravelStop
import com.antigravity.nimilauncher.data.notificationRuntimePermission

private const val GOOGLE_MAPS = "com.google.android.apps.maps"
private const val WAZE = "com.waze"
private const val ORGANIC_MAPS_SITE = "https://organicmaps.app/"

/** Permission name for reading device audio on the running Android version. */
fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

/** True when the runtime permission is granted. */
fun Context.isGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** Notifications need a runtime grant only from Android 13. */
fun Context.notificationsGranted(): Boolean =
    notificationRuntimePermission()?.let { isGranted(it) } ?: true

private fun Context.toast(resId: Int) = Toast.makeText(this, resId, Toast.LENGTH_SHORT).show()

private fun Context.startSafely(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** Launches an installed app by package name; shows a toast when it cannot be opened. */
fun Context.launchPackage(packageName: String): Boolean {
    val intent = packageManager.getLaunchIntentForPackage(packageName)
    val opened = intent != null && startSafely(intent)
    if (!opened) toast(R.string.error_app_unavailable)
    return opened
}

/** Starts a phone call. The caller must hold CALL_PHONE. */
fun Context.placeCall(number: String) {
    val intent = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null))
    if (!startSafely(intent)) toast(R.string.error_no_dialer)
}

/**
 * Starts turn-by-turn navigation to [address] in [navPackage] (Google Maps when blank).
 * Falls back to any app that handles a geo: URI.
 */
fun Context.navigateTo(address: String, navPackage: String) {
    val query = address.trim()
    if (query.isEmpty()) {
        toast(R.string.nav_error_empty_address)
        return
    }
    val encoded = Uri.encode(query)
    val target = navPackage.ifBlank { GOOGLE_MAPS }
    val uri = when (target) {
        GOOGLE_MAPS -> "google.navigation:q=$encoded"
        WAZE -> "waze://?q=$encoded&navigate=yes"
        else -> "geo:0,0?q=$encoded"
    }
    val direct = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(target)
    val generic = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded"))
    if (!startSafely(direct) && !startSafely(generic)) toast(R.string.nav_error_no_app)
}

/** The installed Organic Maps package (Play Store build first), or null. */
fun Context.organicMapsPackage(): String? =
    NavLinks.ORGANIC_MAPS_PACKAGES.firstOrNull { packageManager.getLaunchIntentForPackage(it) != null }

/** Sends an Organic Maps deep link to [packageName]. */
fun Context.openOrganicMaps(link: String, packageName: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(packageName)
    if (!startSafely(intent)) toast(R.string.error_app_unavailable)
}

/** Opens the Organic Maps store page, or its website on devices without a store app. */
fun Context.openOrganicMapsStore() {
    val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${NavLinks.ORGANIC_MAPS_PACKAGES.first()}"))
    val web = Intent(Intent.ACTION_VIEW, Uri.parse(ORGANIC_MAPS_SITE))
    if (!startSafely(store) && !startSafely(web)) toast(R.string.error_app_unavailable)
}

/** Starts Google Maps turn-by-turn to the exact coordinates of [stop], or any app that shows a geo: URI. */
fun Context.navigateWithGoogleMaps(stop: TravelStop) {
    val direct = Intent(Intent.ACTION_VIEW, Uri.parse(NavLinks.googleNavigation(stop))).setPackage(GOOGLE_MAPS)
    val point = NavLinks.coordinates(stop.lat, stop.lon)
    val generic = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$point"))
    if (!startSafely(direct) && !startSafely(generic)) toast(R.string.nav_error_no_app)
}

/** Opens a system settings screen, ignoring devices that lack it. */
fun Context.openSystemScreen(action: String, withPackage: Boolean = false) {
    val intent = Intent(action)
    if (withPackage) intent.data = Uri.parse("package:$packageName")
    if (!startSafely(intent)) toast(R.string.error_settings_unavailable)
}

/**
 * Opens the system location settings. Head units often hide the page, so when the standard action
 * does not resolve the AOSP activity is tried explicitly; a toast reports total failure.
 */
fun Context.openLocationSettings() {
    val standard = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    val aosp = Intent().setClassName("com.android.settings", "com.android.settings.Settings\$LocationSettingsActivity")
    val opened = try {
        startSafely(standard) || startSafely(aosp)
    } catch (_: RuntimeException) {
        false
    }
    if (!opened) toast(R.string.error_settings_unavailable)
}

/** Opens this app's details page, where runtime permissions can be re-enabled. */
fun Context.openAppDetails(packageName: String = this.packageName) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
    if (!startSafely(intent)) toast(R.string.error_settings_unavailable)
}

/** Opens the notification-access list so the user can enable media detection. */
fun Context.openNotificationAccess() =
    openSystemScreen(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

/** Opens the system chooser for the default home app. */
fun Context.openHomeChooser() = openSystemScreen(Settings.ACTION_HOME_SETTINGS)
