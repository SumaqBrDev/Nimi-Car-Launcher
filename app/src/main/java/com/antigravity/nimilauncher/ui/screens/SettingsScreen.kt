package com.antigravity.nimilauncher.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.RoundIconButton
import com.antigravity.nimilauncher.ui.components.TouchTarget
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.screens.settings.AboutSettingsPage
import com.antigravity.nimilauncher.ui.screens.settings.AppearanceSettingsPage
import com.antigravity.nimilauncher.ui.screens.settings.AppsSettingsPage
import com.antigravity.nimilauncher.ui.screens.settings.GeneralSettingsPage
import com.antigravity.nimilauncher.ui.screens.settings.NavigationSettingsPage
import com.antigravity.nimilauncher.ui.screens.settings.SettingsCategory
import com.antigravity.nimilauncher.ui.screens.settings.VehicleSettingsPage
import com.antigravity.nimilauncher.ui.screens.settings.WorkaroundsSettingsPage
import com.antigravity.nimilauncher.ui.theme.Auto

private val WideBreakpoint = 840.dp
private val ListColumnWidth = 320.dp
private val PageMaxWidth = 900.dp

/**
 * Settings in two levels: a list of categories and the page of the selected one. Wide screens show
 * both side by side; narrow screens drill down full-screen and system Back returns to the list.
 */
@Composable
fun SettingsScreen(vm: LauncherViewModel, dashboard: DashboardViewModel, modifier: Modifier = Modifier) {
    var selected by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    val workaroundsRequested by vm.workaroundsRequested.collectAsStateWithLifecycle()
    LaunchedEffect(workaroundsRequested) {
        if (workaroundsRequested) {
            selected = SettingsCategory.WORKAROUNDS
            vm.consumeWorkaroundsRequest()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (maxWidth >= WideBreakpoint) {
            val current = selected ?: SettingsCategory.GENERAL
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CategoryList(
                    selected = current,
                    onSelect = { selected = it },
                    modifier = Modifier
                        .width(ListColumnWidth)
                        .fillMaxHeight(),
                )
                CategoryPage(current, vm, dashboard, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            val current = selected
            if (current == null) {
                CategoryList(selected = null, onSelect = { selected = it }, modifier = Modifier.fillMaxSize())
            } else {
                BackHandler(enabled = true) { selected = null }
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PageTopBar(current) { selected = null }
                    CategoryPage(current, vm, dashboard, modifier = Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun CategoryList(selected: SettingsCategory?, onSelect: (SettingsCategory) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SettingsCategory.entries.forEach { category ->
            CategoryRow(category, category == selected) { onSelect(category) }
        }
    }
}

@Composable
private fun CategoryRow(category: SettingsCategory, selected: Boolean, onClick: () -> Unit) {
    val colors = Auto.colors
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clip(shape)
            .background(if (selected) colors.surfaceHigh else colors.surface)
            .tappable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(category.icon, contentDescription = null, tint = colors.accent)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(category.title),
                color = colors.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(category.summary),
                color = colors.textMuted,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = colors.textMuted)
    }
}

@Composable
private fun PageTopBar(category: SettingsCategory, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RoundIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.action_back),
            onClick = onBack,
        )
        Text(
            text = stringResource(category.title),
            color = Auto.colors.text,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun CategoryPage(
    category: SettingsCategory,
    vm: LauncherViewModel,
    dashboard: DashboardViewModel,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.widthIn(max = PageMaxWidth)) {
            when (category) {
                SettingsCategory.GENERAL -> GeneralSettingsPage(vm)
                SettingsCategory.APPEARANCE -> AppearanceSettingsPage(vm)
                SettingsCategory.NAVIGATION -> NavigationSettingsPage(vm)
                SettingsCategory.WORKAROUNDS -> WorkaroundsSettingsPage(vm, dashboard)
                SettingsCategory.APPS -> AppsSettingsPage(vm)
                SettingsCategory.VEHICLE -> VehicleSettingsPage(vm)
                SettingsCategory.ABOUT -> AboutSettingsPage(vm, dashboard)
            }
        }
    }
}
