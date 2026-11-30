package com.antigravity.nimilauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.ui.theme.Auto

/** Default artwork shown when a track has no cover: a music note on a gradient built from the theme colours. */
@Composable
fun ArtPlaceholder(modifier: Modifier = Modifier) {
    val colors = Auto.colors
    Box(
        modifier = modifier.background(
            Brush.linearGradient(listOf(colors.accent.copy(alpha = 0.40f), colors.surfaceHigh)),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_music_placeholder),
            contentDescription = null,
            tint = colors.text.copy(alpha = 0.85f),
            modifier = Modifier.fillMaxSize(0.5f),
        )
    }
}
