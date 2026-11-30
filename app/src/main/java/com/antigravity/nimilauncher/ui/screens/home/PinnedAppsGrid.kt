package com.antigravity.nimilauncher.ui.screens.home

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.AppInfo
import com.antigravity.nimilauncher.ui.MAX_PINNED_APPS
import com.antigravity.nimilauncher.ui.components.AppPickerDialog
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.launchPackage
import com.antigravity.nimilauncher.ui.theme.Auto
import kotlin.math.roundToInt

private const val COLUMNS = 4
private const val ROWS = 3
private const val TAP_SLOP_PX = 24f

/**
 * Pinned apps in a fixed 4 x 3 grid (at most [MAX_PINNED_APPS]). Tap launches, a "+" tile adds an
 * app, long-press then drag reorders live, and long-press without moving opens a remove menu.
 *
 * @param pinned apps in their saved order
 * @param allApps every launchable app, offered by the "+" picker
 * @param onOrderChange called with the new package order after a drag
 * @param onAdd called when the user picks an app to pin
 * @param onRemove called with the package to unpin
 */
@Composable
fun PinnedAppsGrid(
    pinned: List<AppInfo>,
    allApps: List<AppInfo>,
    onOrderChange: (List<String>) -> Unit,
    onAdd: (AppInfo) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val savedOrder = pinned.map { it.packageName }
    var order by remember(savedOrder) { mutableStateOf(savedOrder) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragTopLeft by remember { mutableStateOf(Offset.Zero) }
    var dragDistance by remember { mutableStateOf(0f) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    val byPackage = remember(pinned) { pinned.associateBy { it.packageName } }
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val cellWidth = with(density) { maxWidth.toPx() } / COLUMNS
        val cellHeight = with(density) { maxHeight.toPx() } / ROWS
        val cellWidthDp = maxWidth / COLUMNS
        val cellHeightDp = maxHeight / ROWS
        fun slot(index: Int) = IntOffset(
            x = ((index % COLUMNS) * cellWidth).roundToInt(),
            y = ((index / COLUMNS) * cellHeight).roundToInt(),
        )

        order.forEachIndexed { index, pkg ->
            val app = byPackage[pkg] ?: return@forEachIndexed
            val isDragging = dragging == pkg
            val animated by animateIntOffsetAsState(
                targetValue = slot(index),
                animationSpec = tween(180),
                label = "pinned-slot",
            )
            val position = if (isDragging) {
                IntOffset(dragTopLeft.x.roundToInt(), dragTopLeft.y.roundToInt())
            } else {
                animated
            }
            Box(
                modifier = Modifier
                    .offset { position }
                    .size(cellWidthDp, cellHeightDp)
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        val lift = if (isDragging) 1.08f else 1f
                        scaleX = lift
                        scaleY = lift
                        alpha = if (isDragging) 0.92f else 1f
                    }
                    .pointerInput(pkg, cellWidth, cellHeight) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                dragging = pkg
                                dragTopLeft = Offset(slot(order.indexOf(pkg)).x.toFloat(), slot(order.indexOf(pkg)).y.toFloat())
                                dragDistance = 0f
                            },
                            onDrag = { change, delta ->
                                change.consume()
                                dragTopLeft += delta
                                dragDistance += delta.getDistance()
                                val centerX = dragTopLeft.x + cellWidth / 2f
                                val centerY = dragTopLeft.y + cellHeight / 2f
                                val col = (centerX / cellWidth).toInt().coerceIn(0, COLUMNS - 1)
                                val row = (centerY / cellHeight).toInt().coerceIn(0, ROWS - 1)
                                val target = (row * COLUMNS + col).coerceIn(0, order.lastIndex)
                                val from = order.indexOf(pkg)
                                if (target != from) {
                                    order = order.toMutableList().apply { add(target, removeAt(from)) }
                                }
                            },
                            onDragEnd = {
                                val tapped = dragDistance < TAP_SLOP_PX
                                dragging = null
                                if (tapped) {
                                    menuFor = pkg
                                } else if (order != savedOrder) {
                                    onOrderChange(order)
                                }
                            },
                            onDragCancel = {
                                dragging = null
                                order = savedOrder
                            },
                        )
                    },
            ) {
                PinnedCell(app, onClick = { context -> context.launchPackage(pkg) })
                DropdownMenu(
                    expanded = menuFor == pkg,
                    onDismissRequest = { menuFor = null },
                    containerColor = Auto.colors.surfaceHigh,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.pinned_remove), color = Auto.colors.text) },
                        onClick = {
                            menuFor = null
                            onRemove(pkg)
                        },
                    )
                }
            }
        }

        if (order.size < MAX_PINNED_APPS) {
            val addPosition by animateIntOffsetAsState(
                targetValue = slot(order.size),
                animationSpec = tween(180),
                label = "pinned-add-slot",
            )
            Box(
                modifier = Modifier
                    .offset { addPosition }
                    .size(cellWidthDp, cellHeightDp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Auto.colors.surfaceHigh)
                        .tappable { picking = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.pinned_add),
                        tint = Auto.colors.text,
                    )
                }
            }
        }
    }

    if (picking) {
        AppPickerDialog(
            apps = allApps.filter { it.packageName !in savedOrder },
            onPick = {
                picking = false
                onAdd(it)
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun PinnedCell(app: AppInfo, onClick: (android.content.Context) -> Unit) {
    val colors = Auto.colors
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 2.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .tappable { onClick(context) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(60.dp))
        Text(
            text = app.label,
            color = colors.text,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
        )
    }
}
