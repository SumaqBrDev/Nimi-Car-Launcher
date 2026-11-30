package com.antigravity.nimilauncher.navigation

import com.antigravity.nimilauncher.BuildConfig

/**
 * Build-time Google Maps Platform configuration. The key comes from `MAPS_API_KEY` in
 * `local.properties` (or the environment) and may be blank; every Google-backed feature must
 * check [hasKey] first and fall back to the external navigation app when it is false.
 */
object MapsConfig {
    /** Raw API key injected at build time; blank when none was configured. */
    val apiKey: String = BuildConfig.MAPS_API_KEY

    /** True when a Maps Platform key was configured for this build. */
    val hasKey: Boolean = apiKey.isNotBlank()
}
