package com.app.deadlyloudmouthdice.presentation.history

import android.content.Context
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.SwitchButtonDefaults
import androidx.wear.compose.material3.Text
import com.app.deadlyloudmouthdice.core.R
import com.app.deadlyloudmouthdice.data.HistoryEntry
import com.app.deadlyloudmouthdice.presentation.roll.HapticDispatcher
import com.app.deadlyloudmouthdice.presentation.roll.HapticEvent
import com.app.deadlyloudmouthdice.presentation.roll.SeedField
import com.app.deadlyloudmouthdice.presentation.roll.VerifyStatus
import com.app.deadlyloudmouthdice.presentation.roll.VerifyStatusBlock
import com.app.deadlyloudmouthdice.presentation.roll.verifyRoll
import com.app.deadlyloudmouthdice.presentation.theme.HighlightAmber
import com.app.deadlyloudmouthdice.sync.HistoryRow
import com.app.deadlyloudmouthdice.sync.SyncHeader
import com.app.deadlyloudmouthdice.sync.SyncStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The merged roll history (HIST-01/03/04): this watch's rolls plus the phone's, newest first,
 * and a per-item detail that re-verifies locally. [rows] come from WearApp (null = not loaded
 * yet: no rows and no empty state); while [peersPending] an open phone roll is not evicted.
 * [header] null = no sync UI (solo). The selection lives here, with its own [BackHandler]
 * (composed inside MainActivity's, so it wins while a detail is open).
 */
@Composable
fun HistoryScreen(
    rows: List<HistoryRow>?,
    peersPending: Boolean,
    header: SyncHeader?,
    onToggleSync: (Boolean) -> Unit,
    onInstall: suspend () -> Boolean,
    onDismissInstall: () -> Unit,
    onBack: () -> Unit,
) {
    var selectedHash by remember { mutableStateOf<String?>(null) }
    // Hoisted above the list/detail branch so Back from a detail keeps the scroll position.
    val listState = rememberTransformingLazyColumnState()
    BackHandler(enabled = selectedHash != null) { selectedHash = null }

    if (selectedHash != null) {
        val row = rows?.firstOrNull { it.entry.roll.hashHex == selectedHash }
        if (row != null) {
            HistoryDetail(row.entry, fromPeer = row.fromPeer, onBack = { selectedHash = null })
        } else if (rows != null && !peersPending) {
            // Evicted, sync turned OFF or the phone row is gone: back to the list, never a blank detail.
            LaunchedEffect(selectedHash) { selectedHash = null }
        }
    } else {
        HistoryList(
            rows,
            header,
            listState,
            onOpen = { selectedHash = it },
            onToggleSync = onToggleSync,
            onInstall = onInstall,
            onDismissInstall = onDismissInstall,
            onBack = onBack,
        )
    }
}

@Composable
private fun HistoryList(
    rows: List<HistoryRow>?,
    header: SyncHeader?,
    listState: TransformingLazyColumnState,
    onOpen: (String) -> Unit,
    onToggleSync: (Boolean) -> Unit,
    onInstall: suspend () -> Boolean,
    onDismissInstall: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    // Remembered here so leaving History resets the install button (D-11).
    var inFlight by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<Boolean?>(null) }
    val statusText = header?.let {
        stringResource(
            when {
                !it.enabled -> R.string.sync_status_off
                it.status is SyncStatus.Connected -> R.string.sync_status_connected
                it.status is SyncStatus.AppMissing -> R.string.sync_status_app_missing_phone
                else -> R.string.sync_status_disconnected // Disconnected, or Hidden
            },
        )
    }.orEmpty()
    // The outcome label replaces the button text for 3 s, then reverts (no toast, no dialog).
    LaunchedEffect(outcome) {
        if (outcome != null) {
            delay(3_000)
            outcome = null
        }
    }
    HistoryScaffold(onBack = onBack, listState = listState) {
        item {
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // Before the rows / empty state so the header and the empty state coexist.
        // No transport caption on the watch (D-15: Help only).
        if (header != null) {
            item {
                SwitchButton(
                    checked = header.enabled,
                    onCheckedChange = onToggleSync,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(painterResource(R.drawable.ic_smartphone), contentDescription = null) },
                    secondaryLabel = { Text(statusText, maxLines = 3) },
                    colors = SwitchButtonDefaults.switchButtonColors(
                        checkedContainerColor = colors.surfaceContainer,
                        checkedContentColor = colors.onSurface,
                        checkedSecondaryContentColor = colors.onSurfaceVariant,
                        checkedIconColor = colors.onSurfaceVariant,
                        checkedTrackColor = colors.primary,
                        checkedThumbColor = colors.onPrimary,
                        uncheckedContainerColor = colors.surfaceContainer,
                        uncheckedContentColor = colors.onSurface,
                        uncheckedSecondaryContentColor = colors.onSurfaceVariant,
                        uncheckedIconColor = colors.onSurfaceVariant,
                        uncheckedThumbColor = colors.onSurfaceVariant,
                        uncheckedTrackBorderColor = colors.onSurfaceVariant,
                    ),
                ) {
                    Text(stringResource(R.string.sync_with_phone), maxLines = 3)
                }
            }
            if (header.showInstall) {
                item {
                    Button(
                        // Never disabled: the screen reader would say that change and drop the outcome.
                        onClick = {
                            if (!inFlight) {
                                inFlight = true
                                outcome = null
                                scope.launch {
                                    val ok = onInstall()
                                    inFlight = false
                                    outcome = ok
                                }
                            }
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        Text(
                            stringResource(
                                when (outcome) {
                                    true -> R.string.sync_install_sent_phone
                                    false -> R.string.sync_install_failed_short
                                    null -> R.string.sync_install_on_phone
                                },
                            ),
                        )
                    }
                }
                item {
                    // Permanent (D-12): the AppMissing status text stays.
                    Button(
                        onClick = onDismissInstall,
                        colors = ButtonDefaults.childButtonColors(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.sync_install_dismiss))
                    }
                }
            }
        }
        when {
            rows == null -> Unit
            rows.isEmpty() -> {
                item {
                    Text(
                        text = stringResource(R.string.history_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Text(
                        text = stringResource(R.string.history_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            // mergeHistory's output: own + phone rows sorted newest first by atMillis (D-02).
            // Rows arriving while open are inserted silently (no live region, no auto-scroll).
            else -> items(rows, key = { it.entry.roll.hashHex }) { row ->
                val entry = row.entry
                Button(
                    onClick = { onOpen(entry.roll.hashHex) },
                    modifier = Modifier.fillMaxWidth(),
                    secondaryLabel = {
                        if (row.fromPeer) {
                            Icon(
                                painter = painterResource(R.drawable.ic_smartphone),
                                contentDescription = stringResource(R.string.origin_from_phone),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(timeLabel(context, entry.atMillis))
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(),
                ) {
                    Text(stringResource(R.string.cd_result, entry.roll.face))
                }
            }
        }
    }
}

/**
 * Face, time, result hash, Verificar and the v1.0 verdict block. No quip, seeds or copy.
 * A phone roll ([fromPeer]) adds the "rolled on the phone" origin line (D-04).
 */
@Composable
internal fun HistoryDetail(entry: HistoryEntry, fromPeer: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    // Screen-local verdict, recomputed by verifyRoll on each tap, never persisted (HIST-02).
    var verify by remember(entry.roll.hashHex) { mutableStateOf<VerifyStatus?>(null) }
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

    val resultDesc = stringResource(R.string.cd_result, entry.roll.face)
    val verdictDesc = verify?.let {
        stringResource(
            R.string.cd_verify_prefix,
            stringResource(if (it is VerifyStatus.Valid) R.string.verify_valid else R.string.verify_invalid),
        )
    }
    val numeralDesc = listOfNotNull(resultDesc, verdictDesc).joinToString(". ")

    HistoryScaffold(onBack = onBack) {
        item {
            Text(
                text = entry.roll.face.toString(),
                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                color = HighlightAmber,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = numeralDesc },
            )
        }
        item {
            Text(
                text = DateUtils.formatDateTime(
                    context,
                    entry.atMillis,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (fromPeer) {
            item {
                Text(
                    text = stringResource(R.string.rolled_on_phone),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            SeedField(
                label = stringResource(R.string.label_result_hash),
                value = entry.roll.hashHex,
            )
        }
        item {
            Button(
                onClick = { verify = verifyRoll(entry.roll) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.verify_cta))
            }
        }
        verify?.let {
            item {
                VerifyStatusBlock(verify = it, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** HelpScreen scaffold: scrolling TransformingLazyColumn with a back-arrow EdgeButton. */
@Composable
private fun HistoryScaffold(
    onBack: () -> Unit,
    listState: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
    content: TransformingLazyColumnScope.() -> Unit,
) {
    AppScaffold {
        ScreenScaffold(
            scrollState = listState,
            edgeButton = {
                EdgeButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.help_dismiss),
                    )
                }
            },
        ) { contentPadding ->
            TransformingLazyColumn(contentPadding = contentPadding, state = listState) {
                content()
            }
        }
    }
}

/** Time when the roll was today, otherwise the abbreviated date (locale and 12/24 h aware). */
private fun timeLabel(context: Context, millis: Long): String =
    DateUtils.formatDateTime(
        context,
        millis,
        if (DateUtils.isToday(millis)) DateUtils.FORMAT_SHOW_TIME else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
    )
