package com.app.deadlyloudmouthdice.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.phone.interactions.PhoneTypeHelper
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.app.deadlyloudmouthdice.data.DataStoreRollStore
import com.app.deadlyloudmouthdice.data.HistoryEntry
import com.app.deadlyloudmouthdice.data.rollDataStore
import com.app.deadlyloudmouthdice.presentation.help.HelpScreen
import com.app.deadlyloudmouthdice.presentation.history.HistoryDetail
import com.app.deadlyloudmouthdice.presentation.history.HistoryScreen
import com.app.deadlyloudmouthdice.presentation.roll.CeremonyScreen
import com.app.deadlyloudmouthdice.presentation.roll.MotionClientSeedProvider
import com.app.deadlyloudmouthdice.presentation.roll.MotionEntropyHolder
import com.app.deadlyloudmouthdice.presentation.roll.RollViewModelFactory
import com.app.deadlyloudmouthdice.presentation.theme.DeadlyLoudmouthDiceTheme
import com.app.deadlyloudmouthdice.sync.DataLayerSync
import com.app.deadlyloudmouthdice.sync.SyncSettings
import com.app.deadlyloudmouthdice.sync.SyncStatus
import com.app.deadlyloudmouthdice.sync.mergeHistory
import com.app.deadlyloudmouthdice.sync.syncHeader
import java.security.SecureRandom
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Compat lib (minSdk 30) only paints the themed splash (styles.xml
        // MainActivityTheme.Starting) when this is called before super.onCreate() —
        // without it, API<31 falls back to the OS default cold-start splash.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            WearApp()
        }
    }
}

/**
 * App entry point: hosts the state-driven [CeremonyScreen] inside the app theme.
 *
 * The [RollViewModel] is obtained via [RollViewModelFactory] using the APPLICATION
 * context (`LocalContext.current.applicationContext`) so its DataStore is process-scoped
 * (never tied to this Activity) — see RollViewModelFactory (02-02 Pattern 6, no DI framework).
 *
 * The single [MotionEntropySource] is taken from the process-scoped [MotionEntropyHolder]
 * (H-01 fix) so it survives Activity recreation — the SAME instance is seen by BOTH the
 * factory-injected [MotionClientSeedProvider] (`poolSnapshot`) and `CeremonyScreen`'s
 * lifecycle wiring, even after a config-change recreation where a `remember`'d source
 * would be orphaned. The clientSeed is `SHA-256(SecureRandom32 ‖ motionPool32)`; the
 * SecureRandom floor is mixed unconditionally, so a null-sensor or stationary wrist still
 * yields a full 256-bit seed (SENSOR-04).
 *
 * The root also owns the own-history store and the single [DataLayerSync], started while
 * sync is ON and visible, so publishing follows ceremony rolls, not just the History screen.
 */
@Composable
fun WearApp() {
    val motionSource = MotionEntropyHolder.source
    val clientSeedProvider = remember(motionSource) {
        MotionClientSeedProvider(
            secureRandomBytes = { ByteArray(32).also { SecureRandom().nextBytes(it) } },
            poolSnapshot = motionSource::snapshotPool,
        )
    }
    var showHelp by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    // The partner card's own entry: the detail does not need the history row. Plain remember on purpose.
    var peerDetail by remember { mutableStateOf<HistoryEntry?>(null) }
    val context = LocalContext.current
    val store = remember { DataStoreRollStore(context.applicationContext.rollDataStore) }
    // Same roll_store delegate as the rolls: never a second DataStore.
    val settings = remember { SyncSettings(context.applicationContext.rollDataStore) }
    // Remembered: a fresh Flow per recomposition would restart collection.
    val historyFlow = remember(store) { store.history() }
    val sync = remember {
        DataLayerSync(
            context.applicationContext,
            historyFlow,
            settings,
            // iPhone companion = solo watch (SYNC-05); evaluated only inside start(), after the GMS gate.
            isIosCompanion = {
                PhoneTypeHelper.getPhoneDeviceType(context.applicationContext) == PhoneTypeHelper.DEVICE_TYPE_IOS
            },
        )
    }
    val prefsFlow = remember(settings) { settings.prefs }
    val prefs by prefsFlow.collectAsStateWithLifecycle(initialValue = null)
    val status by sync.status.collectAsStateWithLifecycle()
    // Not lifecycle-aware: a card cleared while stopped must not flash on return.
    val peerCard by sync.peerCard.collectAsState()
    // Own + phone rows, newest first (D-02). Peers are dropped in the same emission that
    // turns sync OFF (D-08), whatever the stop() timing.
    val rowsFlow = remember(historyFlow, sync, settings) {
        combine(historyFlow, sync.peerEntries, settings.prefs) { own, peers, p ->
            mergeHistory(own, if (p.enabled) peers else emptyList())
        }
    }
    // null = not loaded yet: render nothing, so a populated history never flashes empty.
    val rows by rowsFlow.collectAsStateWithLifecycle(initialValue = null)
    // At the root, not in History (composed only while visible), so publishing continues
    // after ceremony rolls. OFF or not loaded = start() never runs = zero Data Layer calls (D-07).
    val enabled = prefs?.enabled
    LifecycleStartEffect(enabled) {
        if (enabled == true) sync.start() else if (enabled == false) sync.clearPeerCard()
        onStopOrDispose { sync.stop() }
    }
    val scope = rememberCoroutineScope()
    // Null = no sync UI at all (solo, or settings not loaded).
    val header = syncHeader(prefs, status)
    // The status resolves after the first partner read: until then a missing phone row may still arrive.
    val peersPending = prefs?.enabled == true && status == null
    DeadlyLoudmouthDiceTheme {
        val detail = peerDetail
        if (detail != null) {
            BackHandler { peerDetail = null }
            HistoryDetail(entry = detail, fromPeer = true, onBack = { peerDetail = null })
        } else if (showHelp) {
            BackHandler { showHelp = false }
            HelpScreen(onBack = { showHelp = false })
        } else if (showHistory) {
            BackHandler { showHistory = false }
            HistoryScreen(
                rows = rows,
                peersPending = peersPending,
                header = header,
                onToggleSync = { scope.launch { settings.setEnabled(it) } },
                onInstall = { (header?.status as? SyncStatus.AppMissing)?.nodeId?.let { sync.openStoreOnPartner(it) } ?: false },
                onDismissInstall = { scope.launch { settings.dismissInstallPrompt() } },
                onBack = { showHistory = false },
            )
        } else {
            CeremonyScreen(
                viewModel = viewModel(
                    factory = RollViewModelFactory(
                        LocalContext.current.applicationContext,
                        clientSeedProvider,
                    ),
                ),
                motionSource = motionSource,
                peerCard = peerCard,
                onLocalRoll = sync::clearPeerCard,
                onOpenPeer = { peerDetail = it },
                onHelpClick = { showHelp = true },
                onHistoryClick = { showHistory = true },
            )
        }
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun DefaultPreview() {
    WearApp()
}
