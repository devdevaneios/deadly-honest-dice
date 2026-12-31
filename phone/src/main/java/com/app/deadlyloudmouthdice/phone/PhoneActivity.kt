package com.app.deadlyloudmouthdice.phone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.app.deadlyloudmouthdice.data.DataStoreRollStore
import com.app.deadlyloudmouthdice.data.HistoryEntry
import com.app.deadlyloudmouthdice.data.rollDataStore
import com.app.deadlyloudmouthdice.presentation.roll.MotionClientSeedProvider
import com.app.deadlyloudmouthdice.presentation.roll.MotionEntropySource
import com.app.deadlyloudmouthdice.presentation.roll.RollViewModel
import com.app.deadlyloudmouthdice.presentation.roll.RollViewModelFactory
import com.app.deadlyloudmouthdice.sync.DataLayerSync
import com.app.deadlyloudmouthdice.sync.SyncSettings
import com.app.deadlyloudmouthdice.sync.SyncStatus
import com.app.deadlyloudmouthdice.sync.mergeHistory
import com.app.deadlyloudmouthdice.sync.syncHeader
import java.security.SecureRandom
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class PhoneActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { PhoneApp() }
    }
}

/**
 * Process-scoped home for the phone's single [MotionEntropySource]. Same H-01 reasoning as
 * `MotionEntropyHolder` on the watch: the instance the composition registers must be the one
 * the surviving [RollViewModel] snapshots after an Activity recreation (rotation).
 */
object PhoneMotionEntropy {
    val source: MotionEntropySource = MotionEntropySource()
}

/** Phone screens; with the selected hashHex, the only saveable phone state (never a seed or commitment). */
enum class PhoneScreen { Ceremony, Help, History, HistoryDetail }

@Composable
fun PhoneApp() {
    val motionSource = PhoneMotionEntropy.source
    val clientSeedProvider = remember(motionSource) {
        MotionClientSeedProvider(
            secureRandomBytes = { ByteArray(32).also { SecureRandom().nextBytes(it) } },
            poolSnapshot = motionSource::snapshotPool,
        )
    }
    val viewModel: RollViewModel = viewModel(
        factory = RollViewModelFactory(LocalContext.current.applicationContext, clientSeedProvider),
    )
    var screen by rememberSaveable { mutableStateOf(PhoneScreen.Ceremony) }
    // hashHex is public after the reveal, so it is safe in saved state.
    var selectedHash by rememberSaveable { mutableStateOf<String?>(null) }
    // The card's own entry, so its detail opens before History has the roll. Holds a seed: never saved state.
    var peerDetail by remember { mutableStateOf<HistoryEntry?>(null) }
    val context = LocalContext.current
    val store = remember { DataStoreRollStore(context.applicationContext.rollDataStore) }
    // Same roll_store delegate as the rolls: never a second DataStore.
    val settings = remember { SyncSettings(context.applicationContext.rollDataStore) }
    // Remembered: a fresh Flow per recomposition would restart collection.
    val historyFlow = remember(store) { store.history() }
    val sync = remember { DataLayerSync(context.applicationContext, historyFlow, settings) }
    val prefsFlow = remember(settings) { settings.prefs }
    val prefs by prefsFlow.collectAsStateWithLifecycle(initialValue = null)
    val status by sync.status.collectAsStateWithLifecycle()
    // Not lifecycle-aware: a card cleared at stop must not flash on return.
    val peerCard by sync.peerCard.collectAsState()
    // Own + watch rows, newest first (D-02). Peers are dropped in the same emission that
    // turns sync OFF (D-08), whatever the stop() timing.
    val rowsFlow = remember(historyFlow, sync, settings) {
        combine(historyFlow, sync.peerEntries, settings.prefs) { own, peers, p ->
            mergeHistory(own, if (p.enabled) peers else emptyList())
        }
    }
    // null = not loaded yet: render nothing, so a populated history never flashes empty.
    val rows by rowsFlow.collectAsStateWithLifecycle(initialValue = null)
    // At the root, not in a screen, so publishing continues after ceremony rolls. OFF or
    // not loaded = start() never runs = zero Data Layer calls (D-07); ON republishes (D-08).
    val enabled = prefs?.enabled
    LifecycleStartEffect(enabled) {
        if (enabled == true) sync.start() else if (enabled == false) sync.clearPeerCard()
        onStopOrDispose { sync.stop() }
    }
    val scope = rememberCoroutineScope()
    // Null = no sync UI at all (solo, or settings not loaded).
    val header = syncHeader(prefs, status)
    // The status resolves after the first partner read: until then a missing watch row may still arrive.
    val peersPending = prefs?.enabled == true && status == null
    // Hoisted above the list/detail branch so Back from a detail keeps the scroll position.
    val historyListState = rememberLazyListState()
    DeadlyLoudmouthDicePhoneTheme {
        BackHandler(enabled = screen != PhoneScreen.Ceremony) {
            screen = if (screen == PhoneScreen.HistoryDetail) PhoneScreen.History else PhoneScreen.Ceremony
        }
        // Leaving the ceremony disposes it, so the shake listener unregisters while Help is open (SENSOR-05).
        // The card's detail replaces the screen, so the ceremony and its shake listener are gone too.
        val detail = peerDetail
        if (detail != null) {
            BackHandler { peerDetail = null }
            PhoneHistoryDetailScreen(entry = detail, fromPeer = true, onBack = { peerDetail = null })
        } else when (screen) {
            PhoneScreen.Ceremony -> PhoneCeremonyScreen(
                viewModel = viewModel,
                motionSource = motionSource,
                peerCard = peerCard,
                onLocalRoll = sync::clearPeerCard,
                onOpenPeer = { peerDetail = it },
                onHelpClick = { screen = PhoneScreen.Help },
                onHistoryClick = {
                    // Fresh visit from the ceremony starts at the newest roll.
                    historyListState.requestScrollToItem(0)
                    screen = PhoneScreen.History
                },
            )
            PhoneScreen.Help -> PhoneHelpScreen(onBack = { screen = PhoneScreen.Ceremony })
            PhoneScreen.History -> PhoneHistoryScreen(
                rows = rows,
                header = header,
                listState = historyListState,
                onOpen = { hash ->
                    selectedHash = hash
                    screen = PhoneScreen.HistoryDetail
                },
                onBack = { screen = PhoneScreen.Ceremony },
                onToggleSync = { scope.launch { settings.setEnabled(it) } },
                onInstall = { (header?.status as? SyncStatus.AppMissing)?.nodeId?.let { sync.openStoreOnPartner(it) } ?: false },
                onDismissInstall = { scope.launch { settings.dismissInstallPrompt() } },
            )
            PhoneScreen.HistoryDetail -> {
                val row = rows?.firstOrNull { it.entry.roll.hashHex == selectedHash }
                if (row != null) {
                    PhoneHistoryDetailScreen(
                        entry = row.entry,
                        fromPeer = row.fromPeer,
                        onBack = { screen = PhoneScreen.History },
                    )
                } else if (rows != null && !peersPending) {
                    // Evicted, sync turned OFF or the peer row is gone: back to the list, never a blank detail.
                    LaunchedEffect(selectedHash) { screen = PhoneScreen.History }
                }
            }
        }
    }
}
