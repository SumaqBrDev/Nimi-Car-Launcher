package com.antigravity.nimilauncher.ui.screens

import android.Manifest
import android.provider.CallLog
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.BluetoothState
import com.antigravity.nimilauncher.data.Contact
import com.antigravity.nimilauncher.data.RecentCall
import com.antigravity.nimilauncher.data.bluetoothRuntimePermission
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.PhoneViewModel
import com.antigravity.nimilauncher.ui.components.ArtImage
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.CenteredBox
import com.antigravity.nimilauncher.ui.components.GrantPrompt
import com.antigravity.nimilauncher.ui.components.PanelRadius
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.isGranted
import com.antigravity.nimilauncher.ui.placeCall
import com.antigravity.nimilauncher.ui.theme.Auto

private enum class PhoneTab(val icon: ImageVector, val title: Int) {
    CONTACTS(Icons.Rounded.Person, R.string.phone_contacts),
    FAVORITES(Icons.Rounded.Star, R.string.phone_favorites),
    RECENTS(Icons.Rounded.History, R.string.phone_recents),
}

private val keypad = listOf(
    "1" to "", "2" to "ABC", "3" to "DEF",
    "4" to "GHI", "5" to "JKL", "6" to "MNO",
    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
    "*" to "", "0" to "+", "#" to "",
)

private val dialable = Regex("^[0-9+*#\\-() ]+$")

/**
 * Phone: left panel with search, a Contacts / Favorites / Recents toggle and the list; right panel
 * with the dial pad. Typing in the search field or the pad filters the list by name or number.
 */
@Composable
fun PhoneScreen(
    phone: PhoneViewModel,
    dashboard: DashboardViewModel,
    tick: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bluetooth by dashboard.bluetooth.collectAsStateWithLifecycle()
    val contacts by phone.contacts.collectAsStateWithLifecycle()
    val recents by phone.recents.collectAsStateWithLifecycle()
    val favoriteKeys by phone.favoriteKeys.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(PhoneTab.CONTACTS) }
    var number by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var pendingCall by remember { mutableStateOf<String?>(null) }
    var contactsGranted by remember(tick) { mutableStateOf(context.isGranted(Manifest.permission.READ_CONTACTS)) }
    var callLogGranted by remember(tick) { mutableStateOf(context.isGranted(Manifest.permission.READ_CALL_LOG)) }

    val callLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingCall?.let { context.placeCall(it) }
        pendingCall = null
    }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        contactsGranted = granted
        if (granted) phone.loadContacts()
    }
    val callLogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        callLogGranted = granted
        if (granted) phone.loadRecents()
    }
    val bluetoothLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        dashboard.refresh()
    }

    LaunchedEffect(tick) {
        if (context.isGranted(Manifest.permission.READ_CONTACTS)) phone.ensureContactsLoaded()
        if (context.isGranted(Manifest.permission.READ_CALL_LOG)) phone.loadRecents()
    }

    val call: (String) -> Unit = { target ->
        if (target.isNotBlank()) {
            if (context.isGranted(Manifest.permission.CALL_PHONE)) {
                context.placeCall(target)
            } else {
                pendingCall = target
                callLauncher.launch(Manifest.permission.CALL_PHONE)
            }
        }
    }
    val dialTarget = number.ifBlank { query.trim().takeIf { dialable.matches(it) && it.any(Char::isDigit) }.orEmpty() }

    val search: @Composable (Modifier) -> Unit = { m ->
        AutoTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.phone_search_or_dial),
            leadingIcon = Icons.Rounded.Search,
            modifier = m.fillMaxWidth(),
        )
    }
    val toggle: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            TabToggle(tab) { tab = it }
            BluetoothChip(bluetooth) { bluetoothRuntimePermission()?.let { bluetoothLauncher.launch(it) } }
        }
    }
    val list: @Composable (Modifier) -> Unit = { m ->
        ListPanel(
            tab = tab,
            query = query,
            dialDigits = number.filter(Char::isDigit),
            contacts = contacts,
            recents = recents,
            favoriteKeys = favoriteKeys,
            onToggleFavorite = phone::toggleFavorite,
            contactsGranted = contactsGranted,
            callLogGranted = callLogGranted,
            onGrantContacts = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
            onGrantCallLog = { callLogLauncher.launch(Manifest.permission.READ_CALL_LOG) },
            onCall = call,
            modifier = m,
        )
    }
    val dial: @Composable (Modifier) -> Unit = { m ->
        DialPanel(
            number = number,
            onNumberChange = { number = it },
            onCall = { call(dialTarget) },
            modifier = m,
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    search(Modifier)
                    toggle()
                    list(Modifier.weight(1f))
                }
                dial(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                search(Modifier)
                toggle()
                list(Modifier.weight(0.8f))
                dial(Modifier.weight(1.2f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun TabToggle(selected: PhoneTab, onSelect: (PhoneTab) -> Unit) {
    val colors = Auto.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PhoneTab.entries.forEach { tab ->
            val active = tab == selected
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) colors.surfaceHigh else colors.surface)
                    .tappable { onSelect(tab) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = stringResource(tab.title),
                    tint = if (active) colors.accent else colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun BluetoothChip(state: BluetoothState, onGrant: () -> Unit) {
    val colors = Auto.colors
    val connected = state.deviceName != null
    val icon = when {
        !state.permission || !state.enabled || !state.available -> Icons.Rounded.BluetoothDisabled
        connected -> Icons.Rounded.BluetoothConnected
        else -> Icons.Rounded.Bluetooth
    }
    val text = when {
        !state.available -> stringResource(R.string.bt_unavailable)
        !state.permission -> stringResource(R.string.bt_grant)
        !state.enabled -> stringResource(R.string.bt_off)
        connected -> state.deviceName.orEmpty()
        else -> stringResource(R.string.bt_no_device)
    }
    Row(
        modifier = Modifier
            .padding(start = 10.dp)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .then(if (!state.permission && state.available) Modifier.tappable(onClick = onGrant) else Modifier)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (connected) colors.accent else colors.textMuted, modifier = Modifier.size(20.dp))
        Text(
            text = text,
            color = if (connected) colors.text else colors.textMuted,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 130.dp),
        )
    }
}

@Composable
private fun ListPanel(
    tab: PhoneTab,
    query: String,
    dialDigits: String,
    contacts: List<Contact>,
    recents: List<RecentCall>,
    favoriteKeys: Set<String>,
    onToggleFavorite: (Contact) -> Unit,
    contactsGranted: Boolean,
    callLogGranted: Boolean,
    onGrantContacts: () -> Unit,
    onGrantCallLog: () -> Unit,
    onCall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val q = query.trim()
    val matches: (String, String) -> Boolean = { name, number ->
        (q.isEmpty() || name.contains(q, ignoreCase = true) || number.contains(q)) &&
            (dialDigits.isEmpty() || number.filter(Char::isDigit).contains(dialDigits))
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PanelRadius))
            .background(colors.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = stringResource(tab.title),
            color = colors.text,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Divider()
        when {
            tab == PhoneTab.RECENTS && !callLogGranted -> CenteredBox {
                GrantPrompt(
                    icon = Icons.Rounded.History,
                    message = stringResource(R.string.recents_grant_message),
                    buttonText = stringResource(R.string.recents_grant_button),
                    onGrant = onGrantCallLog,
                )
            }
            tab != PhoneTab.RECENTS && !contactsGranted -> CenteredBox {
                GrantPrompt(
                    icon = Icons.Rounded.Contacts,
                    message = stringResource(R.string.contacts_grant_message),
                    buttonText = stringResource(R.string.contacts_grant_button),
                    onGrant = onGrantContacts,
                )
            }
            tab == PhoneTab.RECENTS -> {
                val shown = remember(recents, q, dialDigits) {
                    recents.filter { matches(it.name, it.number) }
                }
                if (shown.isEmpty()) {
                    EmptyState(R.string.recents_empty)
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(shown, key = { it.number + it.dateMs }) { RecentRow(it, onCall) }
                    }
                }
            }
            else -> {
                val shown = remember(contacts, favoriteKeys, tab, q, dialDigits) {
                    contacts.filter {
                        (tab == PhoneTab.CONTACTS || it.starred || it.favoriteKey in favoriteKeys) && matches(it.name, it.number)
                    }
                }
                if (shown.isEmpty()) {
                    EmptyState(if (tab == PhoneTab.FAVORITES) R.string.favorites_empty else R.string.contacts_empty)
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(shown, key = { it.name + it.number }) { contact ->
                            ContactRow(
                                contact = contact,
                                favorite = contact.starred || contact.favoriteKey in favoriteKeys,
                                canToggleFavorite = contact.favoriteKey in favoriteKeys || !contact.starred,
                                onCall = onCall,
                                onToggleFavorite = { onToggleFavorite(contact) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Divider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Auto.colors.outline),
    )
}

@Composable
private fun EmptyState(message: Int) {
    CenteredBox {
        Text(text = stringResource(message), color = Auto.colors.textMuted, fontSize = 16.sp)
    }
}

@Composable
private fun Avatar(contact: Contact) {
    val colors = Auto.colors
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(colors.surfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        ArtImage(
            model = contact.photoUri,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text(
                text = contact.name.firstOrNull()?.uppercase() ?: "#",
                color = colors.textMuted,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ContactRow(
    contact: Contact,
    favorite: Boolean,
    canToggleFavorite: Boolean,
    onCall: (String) -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val colors = Auto.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .tappable(onLongClick = onToggleFavorite.takeIf { canToggleFavorite }) { onCall(contact.number) }
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Avatar(contact)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = contact.name,
                color = colors.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = contact.number, color = colors.textMuted, fontSize = 14.sp, maxLines = 1)
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .tappable(enabled = canToggleFavorite, onClick = onToggleFavorite),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = stringResource(
                    if (favorite) R.string.contact_favorite_remove else R.string.contact_favorite_add,
                ),
                tint = if (favorite) colors.accent else colors.textMuted,
            )
        }
        Icon(Icons.Rounded.Call, contentDescription = stringResource(R.string.action_call), tint = colors.accent)
    }
    Divider()
}

@Composable
private fun RecentRow(call: RecentCall, onCall: (String) -> Unit) {
    val colors = Auto.colors
    val context = LocalContext.current
    val missed = call.type == CallLog.Calls.MISSED_TYPE || call.type == CallLog.Calls.REJECTED_TYPE
    val typeIcon = when (call.type) {
        CallLog.Calls.OUTGOING_TYPE -> Icons.AutoMirrored.Rounded.CallMade
        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> Icons.AutoMirrored.Rounded.CallMissed
        else -> Icons.AutoMirrored.Rounded.CallReceived
    }
    val whenText = remember(call.dateMs) {
        DateUtils.formatDateTime(
            context,
            call.dateMs,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL,
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .tappable { onCall(call.number) }
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(colors.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(typeIcon, contentDescription = null, tint = if (missed) colors.danger else colors.textMuted)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = call.name.ifBlank { call.number },
                color = if (missed) colors.danger else colors.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = (if (call.name.isBlank()) "" else call.number + " · ") + whenText,
                color = colors.textMuted,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Rounded.Call, contentDescription = stringResource(R.string.action_call), tint = colors.accent)
    }
    Divider()
}

@Composable
private fun DialPanel(
    number: String,
    onNumberChange: (String) -> Unit,
    onCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(PanelRadius))
            .background(colors.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.ifEmpty { stringResource(R.string.phone_enter_number) },
                color = if (number.isEmpty()) colors.textMuted else colors.text,
                fontSize = if (number.isEmpty()) 18.sp else 34.sp,
                fontWeight = FontWeight.Light,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            keypad.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { (digit, letters) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.surfaceHigh)
                                .tappable(
                                    onLongClick = if (digit == "0") ({ onNumberChange(number + "+") }) else null,
                                    onClick = { onNumberChange(number + digit) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(text = digit, color = colors.text, fontSize = 26.sp, fontWeight = FontWeight.Medium)
                                if (letters.isNotEmpty()) {
                                    Text(text = letters, color = colors.textMuted, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        ) {
            RoundAction(
                icon = Icons.Rounded.Call,
                description = stringResource(R.string.action_call),
                background = colors.accent,
                tint = colors.onAccent,
                onClick = onCall,
            )
            RoundAction(
                icon = Icons.AutoMirrored.Rounded.Backspace,
                description = stringResource(R.string.action_backspace),
                background = colors.danger,
                tint = colors.onAccent,
                onClick = { onNumberChange(number.dropLast(1)) },
                onLongClick = { onNumberChange("") },
            )
        }
    }
}

@Composable
private fun RoundAction(
    icon: ImageVector,
    description: String,
    background: androidx.compose.ui.graphics.Color,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(background)
            .tappable(onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(28.dp))
    }
}
