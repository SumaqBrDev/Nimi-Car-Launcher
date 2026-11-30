package com.antigravity.nimilauncher

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.antigravity.nimilauncher.data.AppLocale
import com.antigravity.nimilauncher.data.MusicSource
import com.antigravity.nimilauncher.data.OrientationMode
import com.antigravity.nimilauncher.service.AutoStart
import com.antigravity.nimilauncher.service.OverlayService
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.LauncherApp
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.Screen
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Single activity hosting the whole launcher UI; registered as MAIN/HOME/DEFAULT. */
class MainActivity : ComponentActivity() {

    private val launcherViewModel: LauncherViewModel by viewModels()
    private val dashboardViewModel: DashboardViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        setContent { LauncherApp(launcherViewModel, dashboardViewModel) }
        handleSpotifyCallback(intent)

        lifecycleScope.launch {
            launcherViewModel.languageChanges.collect { language ->
                AppLocale.syncSystem(this@MainActivity, language)
                // Android 13+ restarts the activity itself when the app locale changes.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) recreate()
            }
        }

        lifecycleScope.launch {
            launcherViewModel.settings
                .map { it.orientation }
                .distinctUntilChanged()
                .collect { mode ->
                    requestedOrientation = when (mode) {
                        OrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                        OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    }
                }
        }

        lifecycleScope.launch {
            launcherViewModel.settings
                .map { it.keepScreenOn }
                .distinctUntilChanged()
                .collect { keepOn ->
                    if (keepOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
        }
    }

    override fun onStart() {
        super.onStart()
        OverlayService.launcherVisible.value = true
    }

    override fun onStop() {
        OverlayService.launcherVisible.value = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        launcherViewModel.onResume()
        dashboardViewModel.refresh()
        val app = application as App
        lifecycleScope.launch {
            OverlayService.sync(this@MainActivity, app.settings.current().floatingButton)
        }
        if (AutoStart.isRecentBoot()) AutoStart.run(app)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSpotifyCallback(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) launcherViewModel.navigate(Screen.HOME)
    }

    /**
     * Completes the Spotify sign-in when the consent page redirects back to nimilauncher://spotify-callback.
     * The redirect data is removed from the activity intent so a recreation does not replay it; the Music tab
     * opens only when the token exchange succeeds, otherwise a short message is shown.
     */
    private fun handleSpotifyCallback(intent: Intent) {
        val uri = intent.data
        val app = application as App
        if (!app.spotifyAuth.isCallback(uri) || uri == null) return
        setIntent(Intent(intent).setData(null))
        app.appScope.launch {
            val signedIn = uri.getQueryParameter("error") == null && app.spotifyAuth.handleCallback(uri)
            if (signedIn) {
                launcherViewModel.setMusicSource(MusicSource.SPOTIFY)
                launcherViewModel.navigate(Screen.MUSIC)
            } else {
                Toast.makeText(app, R.string.spotify_auth_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
