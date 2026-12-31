package com.app.deadlyloudmouthdice.phone

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.app.deadlyloudmouthdice.core.R
import com.app.deadlyloudmouthdice.data.HistoryEntry
import com.app.deadlyloudmouthdice.presentation.roll.HapticDispatcher
import com.app.deadlyloudmouthdice.presentation.roll.HapticEvent
import com.app.deadlyloudmouthdice.presentation.roll.VerifyStatus
import com.app.deadlyloudmouthdice.presentation.roll.verifyRoll
import com.app.deadlyloudmouthdice.sync.HistoryRow
import com.app.deadlyloudmouthdice.sync.SyncHeader
import com.app.deadlyloudmouthdice.sync.SyncStatus
import kotlinx.coroutines.launch

private const val DATE_TIME_FLAGS =
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH

/**
 * This phone's rolls plus the watch's (HIST-01/03/04): [rows] is `mergeHistory` output, newest
 * first by atMillis (D-02), up to 100 own + 100 per peer (D-03); watch rows carry an origin
 * icon (D-01). `null` until the first emission (renders nothing, so a populated list never
 * flashes empty).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneHistoryScreen(
    rows: List<HistoryRow>?,
    header: SyncHeader?,
    listState: LazyListState,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    onToggleSync: (Boolean) -> Unit,
    onInstall: suspend () -> Boolean,
    onDismissInstall: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    // Hoisted: on short screens the card is a list item, and scrolling it away must not cancel an install.
    val scope = rememberCoroutineScope()
    var installing by remember { mutableStateOf(false) }
    val sentText = stringResource(R.string.sync_install_sent)
    val failedText = stringResource(R.string.sync_install_failed)
    val onInstallClick: () -> Unit = {
        scope.launch {
            installing = true
            val ok = onInstall()
            installing = false
            snackbarHostState.showSnackbar(if (ok) sentText else failedText)
        }
    }
    HistoryScaffold(
        title = stringResource(R.string.history_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) { innerPadding ->
        val headerCard = @Composable {
            header?.let { SyncHeaderCard(it, onToggleSync, onInstallClick, installing, onDismissInstall) }
        }
        // A phone on its side at a large font has no room for a pinned card plus the list.
        val shortScreen = LocalConfiguration.current.screenHeightDp < 480
        // At a large font the decorative hash prefix squeezed the result and date into broken words.
        val showHashPrefix = LocalDensity.current.fontScale <= 1.3f
        // At the top, stay at the top: key anchoring would leave a roll that just arrived, or the
        // header after a rotation, hidden above the first visible row. An effect runs before layout.
        DisposableEffect(rows?.firstOrNull()?.entry?.roll?.hashHex, shortScreen, header == null) {
            if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                listState.requestScrollToItem(0)
            }
            onDispose {}
        }
        Column(Modifier.fillMaxSize().padding(innerPadding), horizontalAlignment = Alignment.CenterHorizontally) {
            // Pinned above the list and the empty state (D-05), except on short screens; absent when solo (SYNC-05).
            if (!shortScreen) headerCard()
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Not before the rows load: a one-item list would reset the scroll restored after a rotation.
                if (shortScreen && rows != null) {
                    // Never zero-height: a header that shows up later would land above the viewport.
                    item(key = "header") { Box(Modifier.heightIn(min = 1.dp)) { headerCard() } }
                }
                when {
                    rows == null -> Unit
                    rows.isEmpty() -> item(key = "empty") {
                        Column(
                            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spacer(Modifier.height(48.dp))
                            Icon(
                                painter = painterResource(R.drawable.ic_history),
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.history_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.history_empty_body),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    else -> {
                        // mergeHistory output: newest first by atMillis (D-02), own + all peers, hashHex
                        // unique. Rows arriving while open keep the scroll position; no announcement.
                        items(rows, key = { it.entry.roll.hashHex }) { row ->
                            val entry = row.entry
                            ListItem(
                                modifier = Modifier
                                    .widthIn(max = 600.dp)
                                    .fillMaxWidth()
                                    .heightIn(min = 72.dp)
                                    .clickable { onOpen(entry.roll.hashHex) }
                                    .semantics(mergeDescendants = true) {},
                                colors = ListItemDefaults.colors(containerColor = colors.background),
                                leadingContent = { DieGlyph(entry.roll.face, colors.primary, Modifier.size(48.dp)) },
                                headlineContent = {
                                    Text(stringResource(R.string.cd_result, entry.roll.face), style = MaterialTheme.typography.bodyLarge)
                                },
                                supportingContent = {
                                    val date = @Composable {
                                        Text(
                                            text = DateUtils.formatDateTime(context, entry.atMillis, DATE_TIME_FLAGS),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                    if (row.fromPeer) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_watch),
                                                contentDescription = stringResource(R.string.origin_from_watch),
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            date()
                                        }
                                    } else {
                                        date()
                                    }
                                },
                                trailingContent = if (!showHashPrefix) null else {
                                    {
                                        Text(
                                            text = entry.roll.hashHex.take(8) + "…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontFamily = FontFamily.Monospace,
                                            color = colors.onSurfaceVariant,
                                            modifier = Modifier.clearAndSetSemantics {},
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The sync header card (UI-SPEC "Phone — History screen" item 1): one toggle row with the
 * connection status (D-10, SYNC-06), the transport caption (D-15) and, while the watch lacks
 * the app, the install / dismiss buttons (D-11, D-12). No dialog anywhere: a tap flips the
 * setting at once, install reports by Snackbar and the banner stays until dismissed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncHeaderCard(
    header: SyncHeader,
    onToggleSync: (Boolean) -> Unit,
    onInstallClick: () -> Unit,
    installing: Boolean,
    onDismissInstall: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val statusText = stringResource(
        when {
            !header.enabled -> R.string.sync_status_off
            header.status is SyncStatus.Connected -> R.string.sync_status_connected
            header.status is SyncStatus.AppMissing -> R.string.sync_status_app_missing_watch
            else -> R.string.sync_status_disconnected // Disconnected, or Hidden
        },
    )
    Surface(
        color = colors.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 8.dp),
    ) {
        Column {
            ListItem(
                // One focusable node announced as a switch (role Switch); the Switch itself is inert.
                modifier = Modifier.toggleable(value = header.enabled, role = Role.Switch, onValueChange = onToggleSync),
                colors = ListItemDefaults.colors(containerColor = colors.surfaceContainer),
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_watch),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                },
                headlineContent = {
                    Text(stringResource(R.string.sync_with_watch), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                },
                supportingContent = {
                    Text(statusText, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                },
                trailingContent = {
                    Switch(
                        checked = header.enabled,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = colors.primary,
                            checkedThumbColor = colors.onPrimary,
                            checkedBorderColor = colors.primary,
                            uncheckedTrackColor = colors.surfaceContainer,
                            uncheckedThumbColor = colors.onSurfaceVariant,
                            uncheckedBorderColor = colors.onSurfaceVariant,
                        ),
                    )
                },
            )
            Text(
                text = stringResource(R.string.sync_caption_transport),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
            if (header.showInstall) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = onDismissInstall,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.sync_install_dismiss)) }
                    OutlinedButton(
                        onClick = onInstallClick,
                        enabled = !installing,
                        border = BorderStroke(1.dp, colors.primary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.sync_install_on_watch)) }
                }
            }
        }
    }
}

/**
 * One stored roll in the reveal layout (no animation, numeral not clickable). The verdict is
 * screen-local, recomputed by [verifyRoll] on each tap, never persisted (HIST-02); a watch
 * roll ([fromPeer]) adds the "rolled on the watch" origin line (D-04).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneHistoryDetailScreen(entry: HistoryEntry, fromPeer: Boolean, onBack: () -> Unit) {
    var verify by remember(entry.roll.hashHex) { mutableStateOf<VerifyStatus?>(null) }
    val context = LocalContext.current
    val hapticFeedback = LocalHapticFeedback.current
    val hapticDispatcher = remember(context, hapticFeedback) { HapticDispatcher(context, hapticFeedback) }
    var previousVerify by remember(entry.roll.hashHex) { mutableStateOf<VerifyStatus?>(null) }
    LaunchedEffect(verify) {
        val current = verify
        if (previousVerify == null && current != null) {
            when (current) {
                is VerifyStatus.Valid -> hapticDispatcher.fire(HapticEvent.Valid)
                is VerifyStatus.Invalid -> hapticDispatcher.fire(HapticEvent.Invalid)
            }
        }
        previousVerify = current
    }
    val snackbarHostState = remember { SnackbarHostState() }
    HistoryScaffold(
        title = stringResource(R.string.history_detail_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RevealedBody(
                roll = entry.roll,
                verify = verify,
                onVerify = { verify = verifyRoll(entry.roll) },
                onRoll = null,
                onCopy = rememberCopyAction(snackbarHostState),
                modifier = Modifier.widthIn(max = 600.dp).padding(horizontal = 16.dp),
                rolledAtMillis = entry.atMillis,
                originLabel = if (fromPeer) stringResource(R.string.rolled_on_watch) else null,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryScaffold(
    title: String,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.help_dismiss),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        content = content,
    )
}
