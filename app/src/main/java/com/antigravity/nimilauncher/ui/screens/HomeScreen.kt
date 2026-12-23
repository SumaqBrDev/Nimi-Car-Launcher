package com.antigravity.nimilauncher.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.data.CardStyle
import com.antigravity.nimilauncher.data.HomeLayout
import com.antigravity.nimilauncher.data.NavEngine
import com.antigravity.nimilauncher.data.TripCardMode
import com.antigravity.nimilauncher.navigation.GuidanceStatus
import com.antigravity.nimilauncher.navigation.MapsConfig
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.Screen
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.PanelRadius
import com.antigravity.nimilauncher.ui.screens.home.CalendarCard
import com.antigravity.nimilauncher.ui.screens.home.ClockCard
import com.antigravity.nimilauncher.ui.screens.home.DestinationPanel
import com.antigravity.nimilauncher.ui.screens.home.DockBar
import com.antigravity.nimilauncher.ui.screens.home.EngineCard
import com.antigravity.nimilauncher.ui.screens.home.HomeRail
import com.antigravity.nimilauncher.ui.screens.home.HomeRailWidth
import com.antigravity.nimilauncher.ui.screens.home.MaintenanceCard
import com.antigravity.nimilauncher.ui.screens.home.RoadViewCard
import com.google.android.gms.maps.model.LatLng
import com.antigravity.nimilauncher.ui.screens.home.HomeMediaCard
import com.antigravity.nimilauncher.ui.screens.home.PinnedAppsGrid
import com.antigravity.nimilauncher.ui.screens.home.TripCard
import com.antigravity.nimilauncher.ui.screens.home.WeatherCard
import com.antigravity.nimilauncher.ui.screens.nav.MapNavigationContent
import com.antigravity.nimilauncher.ui.screens.nav.NavActivePill
import com.antigravity.nimilauncher.ui.theme.Auto
import kotlinx.coroutines.launch

private const val PAGE_DASHBOARD = 0
private const val PAGE_MAP = 1
private val DockBarHeight = 84.dp

/** Layouts that put the map inside the dashboard (instead of on the second pager page) with the built-in engine. */
private val HomeLayout.showsMap: Boolean
    get() = this == HomeLayout.MAP_FIRST || this == HomeLayout.RAIL

/**
 * Home: a horizontal pager. Page 0 is the dashboard (destination search, pinned apps, clock, trip
 * computer, calendar, weather, media); page 1 is the map page ([MapPage]). While guidance runs in
 * landscape the big left panel of the dashboard becomes the map and the pager collapses to a single
 * page, so only one NavigationView is ever composed.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    launcher: LauncherViewModel,
    dashboard: DashboardViewModel,
    modifier: Modifier = Modifier,
) {
    val settings by launcher.settings.collectAsStateWithLifecycle()
    val nav by launcher.navState.collectAsStateWithLifecycle()
    val builtIn = settings.navEngine == NavEngine.BUILT_IN && MapsConfig.hasKey
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val mapInDashboard = builtIn && landscape &&
            (nav.status != GuidanceStatus.IDLE || settings.homeLayout.showsMap)
        val pageCount = if (mapInDashboard) 1 else 2
        val pagerState = rememberPagerState(initialPage = PAGE_DASHBOARD) { pageCount }
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            if (page == PAGE_DASHBOARD) {
                DashboardPage(launcher, dashboard, mapInDashboard)
            } else {
                MapPage(launcher, dashboard)
            }
        }
        PageDots(pagerState, pageCount, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
        if (builtIn && nav.active && !mapInDashboard && pagerState.currentPage == PAGE_DASHBOARD) {
            NavActivePill(
                destination = nav.destinationName,
                onClick = { scope.launch { pagerState.animateScrollToPage(PAGE_MAP) } },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
            )
        }
    }
}

@Composable
private fun PageDots(state: PagerState, count: Int, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { index ->
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (state.currentPage == index) colors.text else colors.textMuted.copy(alpha = 0.45f)),
            )
        }
    }
}

/** The media card filling the whole right column; shared by Home and the map page. */
@Composable
fun HomeRightColumn(launcher: LauncherViewModel, dashboard: DashboardViewModel, modifier: Modifier = Modifier) {
    MediaSlot(launcher, dashboard, modifier)
}

@Composable
private fun WeatherSlot(launcher: LauncherViewModel, dashboard: DashboardViewModel, modifier: Modifier) {
    val settings by launcher.settings.collectAsStateWithLifecycle()
    val weather by dashboard.weather.collectAsStateWithLifecycle()
    val city by dashboard.city.collectAsStateWithLifecycle()
    WeatherCard(weather, city, settings.temperatureUnit, modifier)
}

@Composable
private fun MediaSlot(launcher: LauncherViewModel, dashboard: DashboardViewModel, modifier: Modifier) {
    val settings by launcher.settings.collectAsStateWithLifecycle()
    val apps by launcher.apps.collectAsStateWithLifecycle()
    val media by dashboard.media.collectAsStateWithLifecycle()
    val lastMusicApp = remember(apps, settings.lastMusicApp) {
        apps.firstOrNull { it.packageName == settings.lastMusicApp }
    }
    HomeMediaCard(
        media = media,
        apps = apps,
        lastMusicApp = lastMusicApp,
        onPlayPause = dashboard::togglePlayPause,
        onNext = dashboard::next,
        onPrevious = dashboard::previous,
        onSeek = dashboard::seekTo,
        modifier = modifier,
    )
}

@Composable
private fun DashboardPage(launcher: LauncherViewModel, dashboard: DashboardViewModel, mapInPanel: Boolean) {
    val colors = Auto.colors
    val settings by launcher.settings.collectAsStateWithLifecycle()
    val apps by launcher.apps.collectAsStateWithLifecycle()
    val favorites by launcher.favorites.collectAsStateWithLifecycle()
    val location by dashboard.location.collectAsStateWithLifecycle()
    val speedMps by dashboard.speedMps.collectAsStateWithLifecycle()
    val obd by dashboard.obd.collectAsStateWithLifecycle()
    val trip by dashboard.trip.collectAsStateWithLifecycle()
    val tripTotal by dashboard.tripTotal.collectAsStateWithLifecycle()
    val nav by launcher.navState.collectAsStateWithLifecycle()
    val maintenance by launcher.maintenance.collectAsStateWithLifecycle()
    val media by dashboard.media.collectAsStateWithLifecycle()
    var showMaintenance by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { dashboard.refresh() }
    val grantLocation = {
        locationLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }

    val destination: @Composable (Modifier) -> Unit = { m ->
        DestinationPanel(
            onRequest = launcher::requestNavigation,
            near = location.location?.let { LatLng(it.lat, it.lon) },
            modifier = m,
        )
    }
    val pinned: @Composable (Modifier) -> Unit = { m ->
        AutoCard(modifier = m, contentPadding = PaddingValues(10.dp)) {
            PinnedAppsGrid(
                pinned = favorites,
                allApps = apps,
                onOrderChange = launcher::setFavoritesOrder,
                onAdd = { launcher.toggleFavorite(it.packageName) },
                onRemove = launcher::toggleFavorite,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    // Classic 1 is the untouched original dashboard: standard cards, trip computer, no engine or maintenance card.
    // Classic 2 has its own fixed look: gauges, road view and the engine card, regardless of those settings.
    val original = settings.homeLayout == HomeLayout.ORIGINAL
    val classic2 = settings.homeLayout == HomeLayout.CLASSIC
    val cardStyle = when {
        original -> CardStyle.STANDARD
        classic2 -> CardStyle.GAUGE
        else -> settings.cardStyle
    }
    val roadView = classic2 || (!original && settings.tripCardMode == TripCardMode.ROAD_VIEW)
    val clock: @Composable (Modifier) -> Unit = { m -> ClockCard(settings.timeFormat, cardStyle, m) }
    val tripCard: @Composable (Modifier) -> Unit = { m ->
        if (roadView) {
            RoadViewCard(
                speedMps = speedMps,
                speedUnit = settings.speedUnit,
                distanceUnit = settings.distanceUnit,
                nav = nav,
                modifier = m,
            )
        } else {
            TripCard(
                location = location,
                speedMps = speedMps,
                trip = trip,
                total = tripTotal,
                speedUnit = settings.speedUnit,
                distanceUnit = settings.distanceUnit,
                cardStyle = cardStyle,
                onResetTrip = dashboard::resetTrip,
                onResetTotal = dashboard::resetTripTotal,
                onGrantLocation = grantLocation,
                modifier = m,
            )
        }
    }
    val maintenanceCard: @Composable (Modifier) -> Unit = { m ->
        MaintenanceCard(maintenance, onOpen = { showMaintenance = true }, modifier = m)
    }
    val engineCard: @Composable (Modifier) -> Unit = { m ->
        EngineCard(obd, settings.temperatureUnit, m)
    }
    val showEngine = classic2 || (settings.obdEnabled && !original)
    val dockLayout = settings.homeLayout == HomeLayout.DOCK || settings.homeLayout == HomeLayout.RAIL
    val calendar: @Composable (Modifier) -> Unit = { m -> CalendarCard(m) }
    val weatherCard: @Composable (Modifier) -> Unit = { m -> WeatherSlot(launcher, dashboard, m) }
    val mediaCard: @Composable (Modifier) -> Unit = { m -> MediaSlot(launcher, dashboard, m) }
    val panelShape = RoundedCornerShape(PanelRadius)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (settings.homeLayout == HomeLayout.RAIL && nav.status == GuidanceStatus.IDLE) {
                    HomeRail(
                        apps = favorites,
                        timeFormat = settings.timeFormat,
                        onAddApps = { launcher.navigate(Screen.APPS) },
                        modifier = Modifier.width(HomeRailWidth).fillMaxHeight().padding(bottom = 22.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight().padding(bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        clock(Modifier.weight(0.3f).fillMaxWidth())
                        if (showEngine) engineCard(Modifier.weight(0.55f).fillMaxWidth())
                        mediaCard(Modifier.weight(1f).fillMaxWidth())
                    }
                    if (mapInPanel) {
                        MapNavigationContent(
                            launcher = launcher,
                            dashboard = dashboard,
                            modifier = Modifier.weight(1.85f).fillMaxHeight(),
                            handleRequests = false,
                        )
                    } else {
                        tripCard(Modifier.weight(1.85f).fillMaxHeight().padding(bottom = 22.dp))
                    }
                } else if (mapInPanel) {
                    MapNavigationContent(
                        launcher = launcher,
                        dashboard = dashboard,
                        modifier = Modifier.weight(1.85f).fillMaxHeight(),
                        handleRequests = false,
                    )
                    if (settings.homeLayout == HomeLayout.MAP_FIRST && nav.status == GuidanceStatus.IDLE) {
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight().padding(bottom = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            clock(Modifier.weight(0.3f).fillMaxWidth())
                            tripCard(Modifier.weight(0.7f).fillMaxWidth())
                            if (showEngine) engineCard(Modifier.weight(0.5f).fillMaxWidth())
                            mediaCard(Modifier.weight(1f).fillMaxWidth())
                        }
                    } else {
                        HomeRightColumn(launcher, dashboard, Modifier.weight(1f).fillMaxHeight())
                    }
                } else if (settings.homeLayout == HomeLayout.MINIMAL) {
                    Column(
                        modifier = Modifier.weight(1.85f).fillMaxHeight().padding(bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        clock(Modifier.weight(0.45f).fillMaxWidth())
                        tripCard(Modifier.weight(1f).fillMaxWidth())
                    }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight().padding(bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pinned(Modifier.weight(1f).fillMaxWidth())
                        if (showEngine) engineCard(Modifier.weight(0.5f).fillMaxWidth())
                    }
                } else if (settings.homeLayout == HomeLayout.MEDIA) {
                    mediaCard(Modifier.weight(1.85f).fillMaxHeight().padding(bottom = 22.dp))
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight().padding(bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        clock(Modifier.weight(0.3f).fillMaxWidth())
                        pinned(Modifier.weight(1f).fillMaxWidth())
                        if (showEngine) engineCard(Modifier.weight(0.5f).fillMaxWidth())
                        weatherCard(Modifier.weight(0.45f).fillMaxWidth())
                    }
                } else if (settings.homeLayout == HomeLayout.DOCK) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight().padding(bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                clock(Modifier.weight(0.45f).fillMaxWidth())
                                if (showEngine) {
                                    engineCard(Modifier.weight(0.55f).fillMaxWidth())
                                } else {
                                    calendar(Modifier.weight(0.55f).fillMaxWidth())
                                }
                            }
                            tripCard(Modifier.weight(1.25f).fillMaxHeight())
                            Column(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                weatherCard(Modifier.weight(0.5f).fillMaxWidth())
                                maintenanceCard(Modifier.weight(0.5f).fillMaxWidth())
                            }
                        }
                        DockBar(
                            media = media,
                            apps = favorites,
                            onPlayPause = dashboard::togglePlayPause,
                            onNext = dashboard::next,
                            onPrevious = dashboard::previous,
                            modifier = Modifier.fillMaxWidth().height(DockBarHeight),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1.85f)
                            .fillMaxHeight()
                            .clip(panelShape)
                            .background(colors.surface)
                            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        destination(Modifier)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1.15f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                pinned(Modifier.weight(1f).fillMaxWidth())
                                Row(
                                    modifier = Modifier
                                        .weight(0.5f)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    calendar(Modifier.weight(1f).fillMaxHeight())
                                    weatherCard(Modifier.weight(1f).fillMaxHeight())
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                clock(Modifier.weight(0.34f).fillMaxWidth())
                                tripCard(Modifier.weight(1f).fillMaxWidth())
                                if (showEngine) engineCard(Modifier.weight(0.55f).fillMaxWidth())
                            }
                        }
                    }
                    HomeRightColumn(launcher, dashboard, Modifier.weight(1f).fillMaxHeight())
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(panelShape)
                        .background(colors.surface)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    destination(Modifier)
                    pinned(Modifier.fillMaxWidth().height(380.dp))
                }
                clock(Modifier.fillMaxWidth().height(110.dp))
                tripCard(Modifier.fillMaxWidth().height(360.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    calendar(Modifier.weight(1f).fillMaxHeight())
                    weatherCard(Modifier.weight(1f).fillMaxHeight())
                }
                if (showEngine) engineCard(Modifier.fillMaxWidth().height(170.dp))
                if (dockLayout) maintenanceCard(Modifier.fillMaxWidth().height(110.dp))
                mediaCard(Modifier.fillMaxWidth().height(420.dp))
            }
        }
    }
    if (showMaintenance) MaintenanceDialog(launcher) { showMaintenance = false }
}
