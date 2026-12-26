package com.antigravity.nimilauncher.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import com.antigravity.nimilauncher.R
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.data.Accent
import com.antigravity.nimilauncher.data.AppLanguage
import com.antigravity.nimilauncher.data.AppInfo
import com.antigravity.nimilauncher.data.AppTheme
import com.antigravity.nimilauncher.data.CardStyle
import com.antigravity.nimilauncher.data.FloatingButtonMode
import com.antigravity.nimilauncher.data.MaintenanceItem
import com.antigravity.nimilauncher.data.MaintenanceKind
import com.antigravity.nimilauncher.data.MaintenanceState
import com.antigravity.nimilauncher.data.MusicSource
import com.antigravity.nimilauncher.data.TripCardMode
import com.antigravity.nimilauncher.data.AppsRepository
import com.antigravity.nimilauncher.data.LauncherSettings
import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.data.HomeLayout
import com.antigravity.nimilauncher.data.NavEngine
import com.antigravity.nimilauncher.data.OrientationMode
import com.antigravity.nimilauncher.data.PanelPosition
import com.antigravity.nimilauncher.data.SpeedUnit
import com.antigravity.nimilauncher.data.TemperatureUnit
import com.antigravity.nimilauncher.data.TimeFormat
import com.antigravity.nimilauncher.data.ThemeMode
import com.antigravity.nimilauncher.data.obd.ObdAdapter
import com.antigravity.nimilauncher.data.obd.ObdDevice
import com.antigravity.nimilauncher.data.obd.ObdRepository
import com.antigravity.nimilauncher.data.obd.ObdScanState
import com.antigravity.nimilauncher.data.obd.ObdState
import com.antigravity.nimilauncher.navigation.NavController
import com.antigravity.nimilauncher.navigation.NavUiState
import com.antigravity.nimilauncher.service.OverlayService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Top-level destinations, in main-bar order. */
enum class Screen { HOME, PHONE, APPS, MUSIC, NAVIGATION, WEB, SETTINGS }

/** Maximum number of apps pinned on the home dashboard. */
const val MAX_PINNED_APPS = 12

/** App-wide state: settings, installed apps, current screen and a permission refresh tick. */
class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as App).settings
    private val appsRepo = AppsRepository(application)

    /** Owner of the Google Navigator; guidance survives tab changes. */
    val navigation: NavController = (application as App).navigation

    private val obdRepo: ObdRepository = (application as App).obd

    /** OBD-II link status and latest readings. */
    val obd: StateFlow<ObdState> = obdRepo.state

    /** Result of the BLE scan used to pick an OBD-II adapter. */
    val obdScan: StateFlow<ObdScanState> = obdRepo.scan

    /** Live trip state (idle, routing, guiding, arrived). */
    val navState: StateFlow<NavUiState> = navigation.state

    val settings: StateFlow<LauncherSettings> =
        repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettings())

    /** Maintenance records and the estimated odometer. */
    val maintenance: StateFlow<MaintenanceState> =
        repo.maintenance.stateIn(viewModelScope, SharingStarted.Eagerly, MaintenanceState())

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _screen = MutableStateFlow(Screen.HOME)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _travelPlansOpen = MutableStateFlow(false)

    /** True while the Navigation screen shows the travel plans instead of the map or shortcuts. */
    val travelPlansOpen: StateFlow<Boolean> = _travelPlansOpen.asStateFlow()

    /** Shows or hides the travel plans inside the Navigation screen. */
    fun setTravelPlansOpen(open: Boolean) {
        _travelPlansOpen.value = open
    }

    private val _navigationRequest = MutableStateFlow<NavigationRequest?>(null)

    /** Pending destination raised from the dashboard; null once consumed. */
    val navigationRequest: StateFlow<NavigationRequest?> = _navigationRequest.asStateFlow()

    private val _languageChanges = MutableSharedFlow<AppLanguage>(extraBufferCapacity = 1)

    /** Emits the new language after the user changes it; the activity applies it and recreates itself. */
    val languageChanges: SharedFlow<AppLanguage> = _languageChanges.asSharedFlow()

    private val _tick = MutableStateFlow(0)

    /** Increments whenever the activity resumes so permission-dependent UI re-evaluates. */
    val tick: StateFlow<Int> = _tick.asStateFlow()

    /** Favorite apps in the user's chosen order, skipping uninstalled packages. */
    val favorites: StateFlow<List<AppInfo>> =
        combine(_apps, settings) { apps, s -> resolve(apps, s.favorites) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Auto-start apps in launch order, skipping uninstalled packages. */
    val autoStartApps: StateFlow<List<AppInfo>> =
        combine(_apps, settings) { apps, s -> resolve(apps, s.autoStartApps) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refreshApps()
    }

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(application, packageReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        refreshApps()
    }

    override fun onCleared() {
        getApplication<Application>().unregisterReceiver(packageReceiver)
    }

    private fun resolve(apps: List<AppInfo>, packages: List<String>): List<AppInfo> {
        val byPackage = apps.associateBy { it.packageName }
        return packages.mapNotNull { byPackage[it] }
    }

    fun refreshApps() {
        viewModelScope.launch { _apps.value = appsRepo.loadApps() }
    }

    fun navigate(target: Screen) {
        // Choosing Navigation on the main bar always leads back to the map or shortcuts.
        if (target == Screen.NAVIGATION) _travelPlansOpen.value = false
        _screen.value = target
    }

    /** Stores [request] and switches to the navigation screen, which must consume it. */
    fun requestNavigation(request: NavigationRequest) {
        _navigationRequest.value = request
        _travelPlansOpen.value = false
        _screen.value = Screen.NAVIGATION
    }

    private val _workaroundsRequested = MutableStateFlow(false)

    /** True while a jump to Settings > Workarounds is pending; the settings screen consumes it. */
    val workaroundsRequested: StateFlow<Boolean> = _workaroundsRequested.asStateFlow()

    /** Opens Settings on its Workarounds page. */
    fun showWorkarounds() {
        _workaroundsRequested.value = true
        _screen.value = Screen.SETTINGS
    }

    /** Marks the Workarounds jump as handled. */
    fun consumeWorkaroundsRequest() {
        _workaroundsRequested.value = false
    }

    /** Marks the pending navigation request as handled. */
    fun consumeNavigationRequest() {
        _navigationRequest.value = null
    }

    fun onResume() {
        _tick.update { it + 1 }
    }

    fun setSpeedUnit(value: SpeedUnit) = launch { repo.setSpeedUnit(value) }
    fun setDistanceUnit(value: DistanceUnit) = launch { repo.setDistanceUnit(value) }
    fun setTemperatureUnit(value: TemperatureUnit) = launch { repo.setTemperatureUnit(value) }
    fun setTimeFormat(value: TimeFormat) = launch { repo.setTimeFormat(value) }
    fun setPanelPosition(value: PanelPosition) = launch { repo.setPanelPosition(value) }
    fun setOrientation(value: OrientationMode) = launch { repo.setOrientation(value) }
    fun setThemeMode(value: ThemeMode) = launch { repo.setThemeMode(value) }
    fun setAccent(value: Accent) = launch { repo.setAccent(value) }
    fun setKeepScreenOn(value: Boolean) = launch { repo.setKeepScreenOn(value) }
    fun setNavApp(value: String) = launch { repo.setNavApp(value) }
    fun setHomeAddress(value: String) = launch { repo.setHomeAddress(value) }
    fun setWorkAddress(value: String) = launch { repo.setWorkAddress(value) }
    fun setNavEngine(value: NavEngine) = launch { repo.setNavEngine(value) }
    fun setHomeLayout(value: HomeLayout) = launch { repo.setHomeLayout(value) }
    fun setCardStyle(value: CardStyle) = launch { repo.setCardStyle(value) }
    fun setStarfield(value: Boolean) = launch { repo.setStarfield(value) }
    fun setAvoidTolls(value: Boolean) = launch { repo.setAvoidTolls(value) }
    fun setAvoidHighways(value: Boolean) = launch { repo.setAvoidHighways(value) }
    fun setShowTraffic(value: Boolean) = launch { repo.setShowTraffic(value) }
    fun setShowSpeedLimit(value: Boolean) = launch { repo.setShowSpeedLimit(value) }
    fun setTripCardMode(value: TripCardMode) = launch { repo.setTripCardMode(value) }

    /** Resets layout, card style, trip card, starfield, palettes and accent to the original design. */
    fun restoreOriginalDesign() = launch { repo.restoreOriginalDesign() }

    /** Saves the UI language, then tells the activity to apply it. */
    fun setAppLanguage(value: AppLanguage) = launch {
        if (value == settings.value.appLanguage) return@launch
        repo.setAppLanguage(value)
        _languageChanges.emit(value)
    }

    /** Sets the odometer reading (km); trip distance keeps advancing it from there. */
    fun setOdometer(km: Double) = launch { repo.setOdometer(km) }

    /** Saves the interval and last-service reading of one maintenance item. */
    fun updateMaintenanceItem(item: MaintenanceItem) = launch {
        repo.saveMaintenanceItems(maintenance.value.items.map { if (it.kind == item.kind) item else it })
    }

    /** Records that [kind] was serviced now, at the current odometer reading when it is known. */
    fun markServiceDone(kind: MaintenanceKind) = launch {
        val state = maintenance.value
        val updated = state.items.map {
            if (it.kind == kind) it.copy(lastServiceKm = state.odometerKm ?: it.lastServiceKm, lastServiceDateMs = System.currentTimeMillis()) else it
        }
        repo.saveMaintenanceItems(updated)
    }

    fun setObdEnabled(value: Boolean) = launch {
        repo.setObdEnabled(value)
        if (!value) obdRepo.stopScan()
    }

    /** Switches the adapter preset; the saved device is cleared because it belongs to the other transport. */
    fun setObdAdapter(value: ObdAdapter) = launch {
        if (value == settings.value.obdAdapter) return@launch
        obdRepo.stopScan()
        repo.setObdAdapter(value)
        repo.setObdDeviceAddress("")
    }

    fun setObdDevice(address: String) = launch { repo.setObdDeviceAddress(address) }

    fun startObdScan() = obdRepo.startScan()

    fun stopObdScan() = obdRepo.stopScan()

    /** Retries the OBD-II connection right away instead of waiting for the backoff timer. */
    fun reconnectObd() = obdRepo.reconnectNow()

    /** Bonded Bluetooth devices offered for Classic adapters. */
    fun bondedObdDevices(): List<ObdDevice> = obdRepo.bondedDevices()

    fun setShowStatusStrip(value: Boolean) = launch { repo.setShowStatusStrip(value) }
    fun setMusicSource(value: MusicSource) = launch { repo.setMusicSource(value) }

    /**
     * Picks [theme] for its tone (light or dark slot). A fixed light/dark mode that contradicts the
     * tone follows the pick, so the choice is visible immediately; the auto modes keep both slots.
     */
    fun selectTheme(theme: AppTheme) = launch {
        if (theme.isDark) repo.setDarkTheme(theme) else repo.setLightTheme(theme)
        val mode = settings.value.themeMode
        if (mode == ThemeMode.LIGHT && theme.isDark) repo.setThemeMode(ThemeMode.DARK)
        if (mode == ThemeMode.DARK && !theme.isDark) repo.setThemeMode(ThemeMode.LIGHT)
    }

    /** Persists the floating-button mode and starts or stops the overlay service accordingly. */
    fun setFloatingButton(value: FloatingButtonMode) = launch {
        repo.setFloatingButton(value)
        OverlayService.sync(getApplication(), value)
    }

    /** Pins the package to the home grid if absent (up to [MAX_PINNED_APPS]), otherwise unpins it. */
    fun toggleFavorite(packageName: String) = launch {
        val current = settings.value.favorites
        when {
            packageName in current -> repo.setFavorites(current - packageName)
            current.size >= MAX_PINNED_APPS ->
                Toast.makeText(getApplication(), R.string.pinned_full, Toast.LENGTH_SHORT).show()
            else -> repo.setFavorites(current + packageName)
        }
    }

    /** Persists a new pinned-apps order (package names, drag-and-drop result). */
    fun setFavoritesOrder(packages: List<String>) = launch { repo.setFavorites(packages.take(MAX_PINNED_APPS)) }

    /** Moves a favorite one slot up (negative [delta]) or down (positive). */
    fun moveFavorite(packageName: String, delta: Int) = launch {
        repo.setFavorites(moved(settings.value.favorites, packageName, delta))
    }

    /** Adds the package to the auto-start list if absent, otherwise removes it. */
    fun toggleAutoStart(packageName: String) = launch {
        val current = settings.value.autoStartApps
        repo.setAutoStartApps(if (packageName in current) current - packageName else current + packageName)
    }

    fun moveAutoStart(packageName: String, delta: Int) = launch {
        repo.setAutoStartApps(moved(settings.value.autoStartApps, packageName, delta))
    }

    private fun moved(list: List<String>, item: String, delta: Int): List<String> {
        val from = list.indexOf(item)
        val to = (from + delta).coerceIn(0, list.lastIndex)
        if (from < 0 || from == to) return list
        return list.toMutableList().apply {
            removeAt(from)
            add(to, item)
        }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
