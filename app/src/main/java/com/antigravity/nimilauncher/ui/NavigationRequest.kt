package com.antigravity.nimilauncher.ui

import androidx.annotation.StringRes
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.navigation.Destination
import com.antigravity.nimilauncher.navigation.PlaceResult

/** Nearby-place categories offered as quick chips on the dashboard. */
enum class PlaceCategory(@param:StringRes val label: Int) {
    RESTAURANTS(R.string.chip_restaurants),
    GAS_STATIONS(R.string.chip_gas_stations),
    ATMS(R.string.chip_atms),
    HOTELS(R.string.chip_hotels),
    PARKING(R.string.chip_parking),
    HOSPITALS(R.string.chip_hospitals),
}

/**
 * A request to navigate somewhere, raised by the dashboard and consumed by the navigation screen.
 * Raise it with [LauncherViewModel.requestNavigation]; the navigation content observes
 * [LauncherViewModel.navigationRequest] and calls [LauncherViewModel.consumeNavigationRequest].
 */
sealed interface NavigationRequest {
    /** Free-text destination typed by the user. */
    data class Search(val query: String) : NavigationRequest

    /** A suggestion the user already picked; routing starts without showing the result list. */
    data class Place(val place: PlaceResult, val typedQuery: String) : NavigationRequest

    /** Guidance through the stored stops of a travel plan. */
    data class Route(val destinations: List<Destination>) : NavigationRequest

    /** Nearby places of a [PlaceCategory]. */
    data class Category(val category: PlaceCategory) : NavigationRequest

    /** Route to the saved home address. */
    data object Home : NavigationRequest

    /** Route to the saved work address. */
    data object Work : NavigationRequest
}
