package com.antigravity.nimilauncher.ui.screens

import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.ui.WebViewModel
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.PanelRadius
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.theme.Auto

private const val PROGRESS_DONE = 100

/**
 * In-app browser: back, forward, reload and home controls, an address/search field with a clear
 * button, a progress bar, and the WebView owned by [WebViewModel] (so state survives tab switches).
 */
@Composable
fun WebScreen(web: WebViewModel, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val context = LocalContext.current
    val input by web.input.collectAsStateWithLifecycle()
    val progress by web.progress.collectAsStateWithLifecycle()
    val canGoBack by web.canGoBack.collectAsStateWithLifecycle()
    val canGoForward by web.canGoForward.collectAsStateWithLifecycle()

    BackHandler(enabled = canGoBack) { web.goBack() }
    val surfaceArgb = colors.surface.toArgb()
    val dark = colors.isDark

    Column(modifier = modifier.fillMaxSize().imePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PanelRadius))
                .background(colors.surface)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BrowserButton(Icons.AutoMirrored.Rounded.ArrowBack, R.string.web_back, canGoBack, web::goBack)
            BrowserButton(Icons.AutoMirrored.Rounded.ArrowForward, R.string.web_forward, canGoForward, web::goForward)
            BrowserButton(Icons.Rounded.Refresh, R.string.web_reload, true, web::reload)
            BrowserButton(Icons.Rounded.Home, R.string.web_home, true, web::goHome)
            AutoTextField(
                value = input,
                onValueChange = web::onInputChange,
                placeholder = stringResource(R.string.web_address_hint),
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { web.submit() }),
                trailingContent = {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .tappable(onClick = web::clearInput),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.web_clear),
                            tint = colors.textMuted,
                        )
                    }
                },
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(PanelRadius))
                .background(colors.surface),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = {
                    web.attach(context)
                    web.webView.also { view -> (view.parent as? ViewGroup)?.removeView(view) }
                },
                update = { view: WebView ->
                    view.setBackgroundColor(surfaceArgb)
                    web.applyDarkMode(dark)
                },
                onRelease = {
                    (it.parent as? ViewGroup)?.removeView(it)
                    web.detach()
                },
            )
            if (progress < PROGRESS_DONE) {
                LinearProgressIndicator(
                    progress = { progress / PROGRESS_DONE.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.TopCenter),
                    color = colors.accent,
                    trackColor = Color.Transparent,
                )
            }
        }
    }
}

@Composable
private fun BrowserButton(icon: ImageVector, description: Int, enabled: Boolean, onClick: () -> Unit) {
    val colors = Auto.colors
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .tappable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(description),
            tint = if (enabled) colors.text else colors.textMuted.copy(alpha = 0.5f),
        )
    }
}
