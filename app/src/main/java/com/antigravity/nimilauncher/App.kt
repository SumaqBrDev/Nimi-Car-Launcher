package com.antigravity.nimilauncher

import android.app.Application
import android.content.Context
import android.util.Log
import com.antigravity.nimilauncher.data.AppLocale
import com.antigravity.nimilauncher.data.AuthRepository
import com.antigravity.nimilauncher.data.NavUsageRepository
import com.antigravity.nimilauncher.data.SettingsRepository
import com.antigravity.nimilauncher.data.plans.PlanRepository
import com.antigravity.nimilauncher.data.plans.PlanStore
import com.antigravity.nimilauncher.data.plans.setVisited
import com.antigravity.nimilauncher.data.plans.update
import com.antigravity.nimilauncher.data.obd.ObdRepository
import com.antigravity.nimilauncher.data.demo.DemoObdFeed
import com.antigravity.nimilauncher.data.demo.DemoSpotifySource
import com.antigravity.nimilauncher.data.spotify.SpotifyApi
import com.antigravity.nimilauncher.data.spotify.SpotifyDataSource
import com.antigravity.nimilauncher.data.spotify.SpotifyAuth
import com.antigravity.nimilauncher.navigation.NavController
import com.antigravity.nimilauncher.navigation.PlacesRepository
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Application entry point: owns shared singletons and optional analytics. */
class App : Application() {

    /** Logs uncaught exceptions from [appScope] children so background work cannot crash the process. */
    private val uncaughtHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("App", "Uncaught exception in appScope", throwable)
    }

    /** Process-wide scope for work that must outlive any single screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + uncaughtHandler)

    val settings: SettingsRepository by lazy { SettingsRepository(this) }

    /** Offline travel plans, stored in a local file and never sent anywhere. */
    val travelPlans: PlanRepository by lazy { PlanRepository(PlanStore(File(filesDir, "travel_plans.json")), appScope) }

    /** Owner of the optional OBD-II link; idle (and Bluetooth untouched) until the user enables it. */
    val obd: ObdRepository by lazy { ObdRepository(this, settings, appScope, DemoObdFeed.readings().takeIf { BuildConfig.DEMO_MODE }) }

    /** Owner of the Google Navigator; keeps guidance alive across launcher tabs. */
    val navigation: NavController by lazy {
        NavController(this, appScope, navUsage) { reached ->
            travelPlans.update { all -> all.update(reached.planId) { it.setVisited(reached.stopId, true) } }
        }
    }

    /** Google sign-in via Credential Manager and Firebase; inert without google-services.json. */
    val auth: AuthRepository by lazy { AuthRepository(this) }

    /** Beta counter of billable navigation destinations per user and month. */
    val navUsage: NavUsageRepository by lazy { NavUsageRepository(auth, appScope) }

    /** Places API (New) client wrapper; unusable (and never initialised) without a Maps key. */
    val places: PlacesRepository by lazy { PlacesRepository(this) }

    /** Spotify PKCE sign-in and token storage; inert when no client id was configured. */
    val spotifyAuth: SpotifyAuth by lazy { SpotifyAuth(this) }

    /** Spotify Web API client for library browsing and playback requests. */
    val spotifyApi: SpotifyApi by lazy { SpotifyApi(spotifyAuth, this) }

    /** Music backend for the Spotify pane: the Web API, or an offline fake in demo builds. */
    val spotify: SpotifyDataSource by lazy { if (BuildConfig.DEMO_MODE) DemoSpotifySource(this) else spotifyApi }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        initAnalytics()
        auth.start()
    }

    /** Starts PostHog only when an API key was provided at build time. */
    private fun initAnalytics() {
        if (BuildConfig.POSTHOG_API_KEY.isEmpty()) return
        val config = PostHogAndroidConfig(
            projectToken = BuildConfig.POSTHOG_API_KEY,
            host = BuildConfig.POSTHOG_HOST,
        )
        // The Spotify redirect URL carries the authorization code; never send it to analytics.
        config.captureDeepLinks = false
        PostHogAndroid.setup(this, config)
    }
}
