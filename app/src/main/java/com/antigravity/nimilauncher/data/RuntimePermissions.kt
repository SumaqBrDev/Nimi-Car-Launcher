package com.antigravity.nimilauncher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Runtime permission required to talk to paired Bluetooth devices, or null when none is needed.
 * Android 12 (API 31) introduced BLUETOOTH_CONNECT; on Android 10-11 the legacy BLUETOOTH
 * permission is granted at install time, so there is nothing to request.
 */
fun bluetoothRuntimePermission(): String? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else null

/** True when Bluetooth device access is available (runtime grant on 31+, install-time below). */
fun Context.bluetoothAccessGranted(): Boolean {
    val permission = bluetoothRuntimePermission() ?: return true
    return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}

/**
 * Runtime permission needed to scan for BLE devices: BLUETOOTH_SCAN on Android 12+ (declared with
 * neverForLocation) and the location permission on Android 10-11.
 */
fun bleScanRuntimePermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_SCAN else Manifest.permission.ACCESS_FINE_LOCATION

/** True when BLE scanning is permitted. */
fun Context.bleScanGranted(): Boolean =
    ContextCompat.checkSelfPermission(this, bleScanRuntimePermission()) == PackageManager.PERMISSION_GRANTED

/** Runtime permission for posting notifications, or null below Android 13 (API 33). */
fun notificationRuntimePermission(): String? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null
