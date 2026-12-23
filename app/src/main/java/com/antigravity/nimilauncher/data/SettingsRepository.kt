package com.antigravity.nimilauncher.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.antigravity.nimilauncher.data.obd.ObdAdapter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import org.json.JSONException
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore by preferencesDataStore(
    name = "launcher_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

enum class SpeedUnit { KMH, MPH }

enum class DistanceUnit { KM, MI }

enum class TemperatureUnit { CELSIUS, FAHRENHEIT }

/** Clock style: follow the system, or force 12-hour or 24-hour. */
enum class TimeFormat { SYSTEM, H12, H24 }

/** Where the main navigation bar sits. */
enum class PanelPosition { BOTTOM, LEFT, RIGHT }

/** Screen orientation policy applied to the activity. */
enum class OrientationMode { AUTO, LANDSCAPE, PORTRAIT }

enum class ThemeMode { AUTO_SYSTEM, AUTO_SUN, LIGHT, DARK }

/** Accent override; [THEME] keeps the accent defined by the active palette. */
enum class Accent { THEME, BLUE, CYAN, AMBER, LIME, VIOLET, CORAL }

/** The seven selectable palettes. [isDark] tells which half of the auto modes can pick it. */
enum class AppTheme(val isDark: Boolean) {
    LIGHT(false),
    DARK(true),
    FROST(false),
    SUNSET(true),
    POLAR(false),
    FOREST_NIGHT(true),
    DEEP_OCEAN(true),
    BLOSSOM(false),
    ESPRESSO(true),
    ONYX(true),
    FERN(true),
}

/** Visual style of the home dashboard cards: the classic look or analog/arc gauges. */
enum class CardStyle { STANDARD, GAUGE }

/** What the floating bubble layer shows while another app is in front. */
enum class FloatingButtonMode { OFF, HOME, SPEED_HOME }

/** Sources offered by the music hub. */
enum class MusicSource { RADIO, SPOTIFY, LOCAL, NOW_PLAYING }

/** Which navigation engine handles destinations: the in-app Google Navigation SDK or an external app. */
enum class NavEngine { BUILT_IN, EXTERNAL }

/** Landscape home-screen arrangement. MAP_FIRST needs the built-in map and falls back to CLASSIC otherwise. */
enum class HomeLayout { ORIGINAL, CLASSIC, MAP_FIRST, MINIMAL, MEDIA, DOCK, RAIL }

/** Which card the home dashboard shows in the trip slot: the trip computer or the decorative road view. */
enum class TripCardMode { TRIP_COMPUTER, ROAD_VIEW }

/**
 * Persisted trip computer state: start time, summed distance, time spent moving, top speed and the
 * wall-clock time of the last counted movement ([lastMovingMs], 0 when the trip has not moved yet).
 */
data class TripState(
    val startMs: Long,
    val distanceM: Double = 0.0,
    val movingMs: Long = 0L,
    val maxSpeedMps: Float = 0f,
    val lastMovingMs: Long = 0L,
) {
    /** Average speed while moving, in metres per second. */
    val averageSpeedMps: Double
        get() = if (movingMs > 0) distanceM / (movingMs / MS_PER_SECOND) else 0.0

    private companion object {
        const val MS_PER_SECOND = 1000.0
    }
}

/** The two independent trip counters: the current [trip] and the running [total]. */
data class TripCounters(val trip: TripState, val total: TripState)

/** Preference keys of one persisted [TripState], all starting with [prefix]. */
private class TripKeys(prefix: String) {
    val start = longPreferencesKey("${prefix}_start_ms")
    val distance = doublePreferencesKey("${prefix}_distance_m")
    val moving = longPreferencesKey("${prefix}_moving_ms")
    val maxSpeed = floatPreferencesKey("${prefix}_max_speed_mps")
    val lastMoving = longPreferencesKey("${prefix}_last_moving_ms")

    fun read(prefs: Preferences): TripState? = prefs[start]?.let {
        TripState(
            startMs = it,
            distanceM = prefs[distance] ?: 0.0,
            movingMs = prefs[moving] ?: 0L,
            maxSpeedMps = prefs[maxSpeed] ?: 0f,
            lastMovingMs = prefs[lastMoving] ?: 0L,
        )
    }

    fun write(prefs: MutablePreferences, state: TripState) {
        prefs[start] = state.startMs
        prefs[distance] = state.distanceM
        prefs[moving] = state.movingMs
        prefs[maxSpeed] = state.maxSpeedMps
        prefs[lastMoving] = state.lastMovingMs
    }
}

/** Immutable snapshot of every user preference. */
data class LauncherSettings(
    val speedUnit: SpeedUnit = SpeedUnit.KMH,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val timeFormat: TimeFormat = TimeFormat.SYSTEM,
    val panelPosition: PanelPosition = PanelPosition.BOTTOM,
    val orientation: OrientationMode = OrientationMode.AUTO,
    val themeMode: ThemeMode = ThemeMode.AUTO_SYSTEM,
    val accent: Accent = Accent.THEME,
    val lightTheme: AppTheme = AppTheme.LIGHT,
    val darkTheme: AppTheme = AppTheme.DARK,
    val showStatusStrip: Boolean = false,
    val keepScreenOn: Boolean = true,
    val favorites: List<String> = emptyList(),
    val favoriteContacts: List<String> = emptyList(),
    val autoStartApps: List<String> = emptyList(),
    val navApp: String = "",
    val homeAddress: String = "",
    val workAddress: String = "",
    val navEngine: NavEngine = NavEngine.BUILT_IN,
    val homeLayout: HomeLayout = HomeLayout.ORIGINAL,
    val cardStyle: CardStyle = CardStyle.STANDARD,
    val starfield: Boolean = false,
    val avoidTolls: Boolean = false,
    val avoidHighways: Boolean = false,
    val showTraffic: Boolean = true,
    val showSpeedLimit: Boolean = true,
    val tripCardMode: TripCardMode = TripCardMode.TRIP_COMPUTER,
    val floatingButton: FloatingButtonMode = FloatingButtonMode.OFF,
    val floatingX: Int = -1,
    val floatingY: Int = -1,
    val musicSource: MusicSource = MusicSource.RADIO,
    val lastMusicApp: String = "",
    val lastLat: Double? = null,
    val lastLon: Double? = null,
    val obdEnabled: Boolean = false,
    val obdAdapter: ObdAdapter = ObdAdapter.GENERIC_ELM327_CLASSIC,
    val obdDeviceAddress: String = "",
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
)

/** DataStore-backed settings store. All writes are atomic edits. */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val unit = stringPreferencesKey("speed_unit")
        val distanceUnit = stringPreferencesKey("distance_unit")
        val tempUnit = stringPreferencesKey("temperature_unit")
        val timeFormat = stringPreferencesKey("time_format")
        val panel = stringPreferencesKey("panel_position")
        val orientation = stringPreferencesKey("orientation_mode")
        val theme = stringPreferencesKey("theme_mode")
        val accent = stringPreferencesKey("accent")
        val keepOn = booleanPreferencesKey("keep_screen_on")
        val favorites = stringPreferencesKey("favorites")
        val favoriteContacts = stringPreferencesKey("favorite_contacts")
        val autoStart = stringPreferencesKey("auto_start_apps")
        val navApp = stringPreferencesKey("nav_app")
        val home = stringPreferencesKey("home_address")
        val work = stringPreferencesKey("work_address")
        val navEngine = stringPreferencesKey("nav_engine")
        val homeLayout = stringPreferencesKey("home_layout")
        val cardStyle = stringPreferencesKey("card_style")
        val starfield = booleanPreferencesKey("starfield_background")
        val avoidTolls = booleanPreferencesKey("nav_avoid_tolls")
        val avoidHighways = booleanPreferencesKey("nav_avoid_highways")
        val showTraffic = booleanPreferencesKey("nav_show_traffic")
        val showSpeedLimit = booleanPreferencesKey("nav_show_speed_limit")
        val tripCardMode = stringPreferencesKey("trip_card_mode")
        val odometerOffset = doublePreferencesKey("maint_odometer_offset_km")
        val odometerAccumulated = doublePreferencesKey("maint_accumulated_m")
        val maintenanceItems = stringPreferencesKey("maint_items")
        val overlay = booleanPreferencesKey("overlay_enabled")
        val floatingButton = stringPreferencesKey("floating_button")
        val floatingX = intPreferencesKey("floating_x")
        val floatingY = intPreferencesKey("floating_y")
        val lightTheme = stringPreferencesKey("theme_light")
        val darkTheme = stringPreferencesKey("theme_dark")
        val statusStrip = booleanPreferencesKey("show_status_strip")
        val musicSource = stringPreferencesKey("music_source")
        val musicApp = stringPreferencesKey("last_music_app")
        val lat = doublePreferencesKey("last_lat")
        val lon = doublePreferencesKey("last_lon")
        val trip = TripKeys("trip")
        val tripTotal = TripKeys("trip_total")
        val autoStartBoot = longPreferencesKey("auto_start_boot_id")
        val obdEnabled = booleanPreferencesKey("obd_enabled")
        val obdAdapter = stringPreferencesKey("obd_adapter")
        val obdDeviceAddress = stringPreferencesKey("obd_device_address")
        val appLanguage = stringPreferencesKey("app_language")
    }

    val settings: Flow<LauncherSettings> = context.dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }

    /** Maintenance records and the estimated odometer; emits only when they actually change. */
    val maintenance: Flow<MaintenanceState> = context.dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toMaintenance() }
        .distinctUntilChanged()

    /** One-shot read for components that do not need a live stream. */
    suspend fun current(): LauncherSettings = settings.first()

    suspend fun setSpeedUnit(value: SpeedUnit) = write { it[Keys.unit] = value.name }
    suspend fun setDistanceUnit(value: DistanceUnit) = write { it[Keys.distanceUnit] = value.name }
    suspend fun setTemperatureUnit(value: TemperatureUnit) = write { it[Keys.tempUnit] = value.name }
    suspend fun setTimeFormat(value: TimeFormat) = write { it[Keys.timeFormat] = value.name }
    suspend fun setPanelPosition(value: PanelPosition) = write { it[Keys.panel] = value.name }
    suspend fun setOrientation(value: OrientationMode) = write { it[Keys.orientation] = value.name }
    suspend fun setThemeMode(value: ThemeMode) = write { it[Keys.theme] = value.name }
    suspend fun setAccent(value: Accent) = write { it[Keys.accent] = value.name }
    suspend fun setKeepScreenOn(value: Boolean) = write { it[Keys.keepOn] = value }
    suspend fun setFavorites(value: List<String>) = write { it[Keys.favorites] = value.joinToString(SEP) }
    suspend fun setFavoriteContacts(value: List<String>) = write { it[Keys.favoriteContacts] = value.joinToString(SEP) }
    suspend fun setAutoStartApps(value: List<String>) = write { it[Keys.autoStart] = value.joinToString(SEP) }
    suspend fun setNavApp(value: String) = write { it[Keys.navApp] = value }
    suspend fun setHomeAddress(value: String) = write { it[Keys.home] = value }
    suspend fun setWorkAddress(value: String) = write { it[Keys.work] = value }
    suspend fun setNavEngine(value: NavEngine) = write { it[Keys.navEngine] = value.name }
    suspend fun setHomeLayout(value: HomeLayout) = write { it[Keys.homeLayout] = value.name }
    suspend fun setCardStyle(value: CardStyle) = write { it[Keys.cardStyle] = value.name }
    suspend fun setStarfield(value: Boolean) = write { it[Keys.starfield] = value }
    suspend fun setAvoidTolls(value: Boolean) = write { it[Keys.avoidTolls] = value }
    suspend fun setAvoidHighways(value: Boolean) = write { it[Keys.avoidHighways] = value }
    suspend fun setShowTraffic(value: Boolean) = write { it[Keys.showTraffic] = value }
    suspend fun setShowSpeedLimit(value: Boolean) = write { it[Keys.showSpeedLimit] = value }
    suspend fun setTripCardMode(value: TripCardMode) = write { it[Keys.tripCardMode] = value.name }
    suspend fun setLightTheme(value: AppTheme) = write { it[Keys.lightTheme] = value.name }
    suspend fun setDarkTheme(value: AppTheme) = write { it[Keys.darkTheme] = value.name }
    suspend fun setShowStatusStrip(value: Boolean) = write { it[Keys.statusStrip] = value }
    suspend fun setFloatingButton(value: FloatingButtonMode) = write { it[Keys.floatingButton] = value.name }
    suspend fun setMusicSource(value: MusicSource) = write { it[Keys.musicSource] = value.name }
    suspend fun setObdEnabled(value: Boolean) = write { it[Keys.obdEnabled] = value }
    suspend fun setObdAdapter(value: ObdAdapter) = write { it[Keys.obdAdapter] = value.name }
    suspend fun setObdDeviceAddress(value: String) = write { it[Keys.obdDeviceAddress] = value }

    /** Persists the UI language and mirrors it synchronously for the next `attachBaseContext`. */
    suspend fun setAppLanguage(value: AppLanguage) {
        AppLocale.write(context, value)
        write { it[Keys.appLanguage] = value.name }
    }

    /**
     * Resets the look to the original design: Classic 1 layout, standard cards, trip computer, no starfield,
     * the original light and dark palettes and the palette's own accent. Other settings are untouched.
     */
    suspend fun restoreOriginalDesign() = write {
        it[Keys.homeLayout] = HomeLayout.ORIGINAL.name
        it[Keys.cardStyle] = CardStyle.STANDARD.name
        it[Keys.tripCardMode] = TripCardMode.TRIP_COMPUTER.name
        it[Keys.starfield] = false
        it[Keys.lightTheme] = AppTheme.LIGHT.name
        it[Keys.darkTheme] = AppTheme.DARK.name
        it[Keys.accent] = Accent.THEME.name
    }

    suspend fun setFloatingPosition(x: Int, y: Int) = write {
        it[Keys.floatingX] = x
        it[Keys.floatingY] = y
    }
    suspend fun setLastMusicApp(value: String) = write { it[Keys.musicApp] = value }

    suspend fun setLastLocation(lat: Double, lon: Double) = write {
        it[Keys.lat] = lat
        it[Keys.lon] = lon
    }

    /**
     * Reads the saved trip and running total, starting fresh ones at [nowMs] when none exist.
     *
     * Versions without a total never ended a trip, so what they saved becomes the total. A trip saved
     * without its last movement comes from those versions and is started over.
     */
    suspend fun loadTrips(nowMs: Long): TripCounters {
        val prefs = context.dataStore.data.first()
        val saved = Keys.trip.read(prefs)
        val counters = TripCounters(
            trip = saved?.takeIf { prefs[Keys.trip.lastMoving] != null } ?: TripState(startMs = nowMs),
            total = Keys.tripTotal.read(prefs) ?: saved ?: TripState(startMs = nowMs),
        )
        saveTrips(counters)
        return counters
    }

    /** Persists both counters together so they survive process death. */
    suspend fun saveTrips(counters: TripCounters) = write {
        Keys.trip.write(it, counters.trip)
        Keys.tripTotal.write(it, counters.total)
    }

    /** Sets the odometer to [km] now; later trip distance keeps advancing it from this reading. */
    suspend fun setOdometer(km: Double) = write {
        it[Keys.odometerOffset] = km - (it[Keys.odometerAccumulated] ?: 0.0) / METERS_PER_KM
    }

    /** Adds [meters] driven to the odometer accumulator (independent of the resettable trip). */
    suspend fun addOdometerDistance(meters: Double) = write {
        it[Keys.odometerAccumulated] = (it[Keys.odometerAccumulated] ?: 0.0) + meters
    }

    /** Persists the maintenance items. */
    suspend fun saveMaintenanceItems(items: List<MaintenanceItem>) {
        val json = try {
            maintenanceItemsToJson(items)
        } catch (_: JSONException) {
            return
        }
        write { it[Keys.maintenanceItems] = json }
    }

    /** Boot identifier (rounded boot timestamp) of the last boot that ran auto-start, or 0 when never. */
    suspend fun autoStartBootId(): Long = context.dataStore.data.first()[Keys.autoStartBoot] ?: 0L

    /** Records that auto-start already ran for the boot identified by [bootId]. */
    suspend fun setAutoStartBootId(bootId: Long) = write { it[Keys.autoStartBoot] = bootId }

    private suspend fun write(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }

    private fun Preferences.toSettings() = LauncherSettings(
        speedUnit = enumOr(this[Keys.unit], SpeedUnit.KMH),
        distanceUnit = enumOr(this[Keys.distanceUnit], DistanceUnit.KM),
        temperatureUnit = enumOr(this[Keys.tempUnit], TemperatureUnit.CELSIUS),
        timeFormat = enumOr(this[Keys.timeFormat], TimeFormat.SYSTEM),
        panelPosition = enumOr(this[Keys.panel], PanelPosition.BOTTOM),
        orientation = enumOr(this[Keys.orientation], OrientationMode.AUTO),
        themeMode = enumOr(this[Keys.theme], ThemeMode.AUTO_SYSTEM),
        accent = enumOr(this[Keys.accent], Accent.THEME),
        lightTheme = enumOr(this[Keys.lightTheme], AppTheme.LIGHT),
        darkTheme = enumOr(this[Keys.darkTheme], AppTheme.DARK),
        showStatusStrip = this[Keys.statusStrip] ?: false,
        keepScreenOn = this[Keys.keepOn] ?: true,
        favorites = splitList(this[Keys.favorites]),
        favoriteContacts = splitList(this[Keys.favoriteContacts]),
        autoStartApps = splitList(this[Keys.autoStart]),
        navApp = this[Keys.navApp].orEmpty(),
        homeAddress = this[Keys.home].orEmpty(),
        workAddress = this[Keys.work].orEmpty(),
        navEngine = enumOr(this[Keys.navEngine], NavEngine.BUILT_IN),
        homeLayout = enumOr(this[Keys.homeLayout], HomeLayout.ORIGINAL),
        cardStyle = enumOr(this[Keys.cardStyle], CardStyle.STANDARD),
        starfield = this[Keys.starfield] ?: false,
        avoidTolls = this[Keys.avoidTolls] ?: false,
        avoidHighways = this[Keys.avoidHighways] ?: false,
        showTraffic = this[Keys.showTraffic] ?: true,
        showSpeedLimit = this[Keys.showSpeedLimit] ?: true,
        tripCardMode = enumOr(this[Keys.tripCardMode], TripCardMode.TRIP_COMPUTER),
        floatingButton = floatingModeOf(this),
        floatingX = this[Keys.floatingX] ?: -1,
        floatingY = this[Keys.floatingY] ?: -1,
        musicSource = enumOr(this[Keys.musicSource], MusicSource.RADIO),
        lastMusicApp = this[Keys.musicApp].orEmpty(),
        lastLat = this[Keys.lat],
        lastLon = this[Keys.lon],
        obdEnabled = this[Keys.obdEnabled] ?: false,
        obdAdapter = enumOr(this[Keys.obdAdapter], ObdAdapter.GENERIC_ELM327_CLASSIC),
        obdDeviceAddress = this[Keys.obdDeviceAddress].orEmpty(),
        appLanguage = enumOr(this[Keys.appLanguage], AppLanguage.SYSTEM),
    )

    private fun Preferences.toMaintenance() = MaintenanceState(
        odometerOffsetKm = this[Keys.odometerOffset],
        accumulatedM = this[Keys.odometerAccumulated] ?: 0.0,
        items = maintenanceItemsFromJson(this[Keys.maintenanceItems]),
    )

    /** Reads the bubble mode, migrating the legacy "speed overlay" switch to [FloatingButtonMode.SPEED_HOME]. */
    private fun floatingModeOf(prefs: Preferences): FloatingButtonMode {
        val stored = prefs[Keys.floatingButton]
        if (stored != null) return enumOr(stored, FloatingButtonMode.OFF)
        return if (prefs[Keys.overlay] == true) FloatingButtonMode.SPEED_HOME else FloatingButtonMode.OFF
    }

    private inline fun <reified T : Enum<T>> enumOr(raw: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == raw } ?: fallback

    private fun splitList(raw: String?): List<String> =
        raw?.split(SEP)?.filter { it.isNotBlank() }.orEmpty()

    private companion object {
        const val SEP = "\n"
        const val METERS_PER_KM = 1000.0
    }
}
