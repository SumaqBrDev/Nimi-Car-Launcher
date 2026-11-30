package com.antigravity.nimilauncher.ui.screens.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.radio.RadioStation
import com.antigravity.nimilauncher.ui.MusicViewModel
import com.antigravity.nimilauncher.ui.RadioHomeSort
import com.antigravity.nimilauncher.ui.RadioPage
import com.antigravity.nimilauncher.ui.RadioSearchTab
import com.antigravity.nimilauncher.ui.RadioState
import com.antigravity.nimilauncher.ui.RadioViewModel
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.SegmentedChoice
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.theme.Auto

private val LikedGradient = listOf(Color(0xFF6C4DFF), Color(0xFF4A3AE0))
private val RecentGradient = listOf(Color(0xFF0F8F9E), Color(0xFF1B5E8F))

/** Radio pane: liked/recent shortcuts and the country list on Home, or search and browse by country/genre. */
@Composable
internal fun RadioPane(radio: RadioViewModel, music: MusicViewModel, columns: Int, modifier: Modifier = Modifier) {
    val state by radio.state.collectAsStateWithLifecycle()
    val favorites by radio.favorites.collectAsStateWithLifecycle()
    val recents by radio.recents.collectAsStateWithLifecycle()
    val play = { station: RadioStation, list: List<RadioStation> -> radio.play(station, list, music) }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (state.page) {
            RadioPage.HOME -> HomeView(state, favorites, recents, radio, columns, play)
            RadioPage.LIKED -> StationListView(
                title = stringResource(R.string.radio_liked),
                stations = favorites,
                emptyText = stringResource(R.string.radio_no_liked),
                onBack = { radio.openPage(RadioPage.HOME) },
                columns = columns,
                play = play,
            )
            RadioPage.RECENTS -> StationListView(
                title = stringResource(R.string.radio_recent),
                stations = recents,
                emptyText = stringResource(R.string.radio_no_recent),
                onBack = { radio.openPage(RadioPage.HOME) },
                columns = columns,
                play = play,
            )
            RadioPage.SEARCH -> SearchView(state, recents, radio, columns, play)
            RadioPage.RESULTS -> StationListView(
                title = state.resultsTitle,
                stations = state.results,
                emptyText = stringResource(if (state.error) R.string.radio_error else R.string.radio_no_results),
                loading = state.loading,
                onBack = { radio.openPage(RadioPage.SEARCH) },
                columns = columns,
                play = play,
            )
        }
    }
}

@Composable
private fun HomeView(
    state: RadioState,
    favorites: List<RadioStation>,
    recents: List<RadioStation>,
    radio: RadioViewModel,
    columns: Int,
    play: (RadioStation, List<RadioStation>) -> Unit,
) {
    PaneHeader(
        title = null,
        onBack = null,
        trailing = { SortMenu(state, radio::setSort) },
    )
    when {
        state.loading && state.home.isEmpty() -> LoadingBox()
        state.error && state.home.isEmpty() -> MessageBox(
            message = stringResource(R.string.radio_error),
            actionLabel = stringResource(R.string.radio_retry),
            onAction = radio::loadHome,
        )
        else -> TileGrid(columns) {
            item(key = "liked") {
                GradientTile(
                    label = stringResource(R.string.radio_liked),
                    gradient = LikedGradient,
                    icon = Icons.Rounded.Star,
                    onClick = { radio.openPage(RadioPage.LIKED) },
                )
            }
            if (recents.isNotEmpty()) {
                item(key = "recent") {
                    GradientTile(
                        label = stringResource(R.string.radio_recent),
                        gradient = RecentGradient,
                        icon = Icons.Rounded.History,
                        onClick = { radio.openPage(RadioPage.RECENTS) },
                    )
                }
            }
            stationItems(state.home, favorites, play)
        }
    }
}

@Composable
private fun StationListView(
    title: String,
    stations: List<RadioStation>,
    emptyText: String,
    onBack: () -> Unit,
    columns: Int,
    play: (RadioStation, List<RadioStation>) -> Unit,
    loading: Boolean = false,
) {
    PaneHeader(title = title, onBack = onBack)
    when {
        loading -> LoadingBox()
        stations.isEmpty() -> MessageBox(emptyText)
        else -> TileGrid(columns) { stationItems(stations, emptyList(), play) }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.stationItems(
    stations: List<RadioStation>,
    favorites: List<RadioStation>,
    play: (RadioStation, List<RadioStation>) -> Unit,
) {
    val liked = favorites.mapTo(HashSet()) { it.uuid }
    items(stations.size, key = { stations[it].uuid }) { index ->
        val station = stations[index]
        LogoTile(
            label = station.name,
            model = station.favicon.takeIf { it.startsWith("http") },
            selected = station.uuid in liked,
            onClick = { play(station, stations) },
        )
    }
}

@Composable
private fun SortMenu(state: RadioState, onSelect: (RadioHomeSort) -> Unit) {
    val colors = Auto.colors
    var open by remember { mutableStateOf(false) }
    val options = RadioHomeSort.entries.filter { !it.nearby || state.canUseNearby }
    Box {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .tappable { open = true }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(stringResource(sortLabel(state.sort)), color = colors.text, fontSize = 17.sp)
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = colors.text)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = colors.surfaceHigh) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(sortLabel(option)),
                            color = if (option == state.sort) colors.accent else colors.text,
                            fontSize = 16.sp,
                        )
                    },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                    modifier = Modifier.heightIn(min = 52.dp),
                )
            }
        }
    }
}

private fun sortLabel(sort: RadioHomeSort): Int = when (sort) {
    RadioHomeSort.POPULARITY -> R.string.radio_sort_popularity
    RadioHomeSort.VOTES -> R.string.radio_sort_votes
    RadioHomeSort.NAME -> R.string.radio_sort_name
    RadioHomeSort.RECENT -> R.string.radio_sort_recent
    RadioHomeSort.NEARBY -> R.string.radio_sort_nearby
}

@Composable
private fun SearchView(
    state: RadioState,
    recents: List<RadioStation>,
    radio: RadioViewModel,
    columns: Int,
    play: (RadioStation, List<RadioStation>) -> Unit,
) {
    AutoTextField(
        value = state.query,
        onValueChange = radio::setQuery,
        placeholder = stringResource(R.string.radio_search_hint),
        leadingIcon = Icons.Rounded.Search,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { radio.searchByName() }),
    )
    SegmentedChoice(
        options = RadioSearchTab.entries,
        selected = state.searchTab,
        label = {
            stringResource(
                when (it) {
                    RadioSearchTab.NAME -> R.string.radio_tab_name
                    RadioSearchTab.COUNTRY -> R.string.radio_tab_country
                    RadioSearchTab.GENRE -> R.string.radio_tab_genre
                },
            )
        },
        onSelect = radio::setSearchTab,
        modifier = Modifier.fillMaxWidth(),
    )
    when (state.searchTab) {
        RadioSearchTab.NAME -> if (recents.isEmpty()) {
            MessageBox(stringResource(R.string.radio_search_prompt))
        } else {
            Text(stringResource(R.string.radio_recent), color = Auto.colors.textMuted, fontSize = 14.sp)
            TileGrid(columns) { stationItems(recents, emptyList(), play) }
        }
        RadioSearchTab.COUNTRY -> if (state.countries.isEmpty()) {
            LoadingBox()
        } else {
            TileGrid((columns - 1).coerceAtLeast(2)) {
                items(state.countries.size, key = { state.countries[it].key }) { index ->
                    val facet = state.countries[index]
                    FacetTile(facet.label, facet.count, onClick = { radio.openCountry(facet) })
                }
            }
        }
        RadioSearchTab.GENRE -> if (state.genres.isEmpty()) {
            LoadingBox()
        } else {
            TileGrid((columns - 1).coerceAtLeast(2)) {
                items(state.genres.size, key = { state.genres[it].key }) { index ->
                    val facet = state.genres[index]
                    FacetTile(facet.label, facet.count, onClick = { radio.openGenre(facet) })
                }
            }
        }
    }
}
