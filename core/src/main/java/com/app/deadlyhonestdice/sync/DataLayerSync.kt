package com.app.deadlyhonestdice.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.concurrent.futures.await
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.app.deadlyhonestdice.data.HistoryEntry
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.NodeClient
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The phase's only Google Play services holder: publishes the own history, reads the
 * partner's, reports the connection status and opens the Play listing on the partner.
 *
 * Lifecycle-scoped: the activity root calls [start] while sync is enabled and visible and
 * [stop] otherwise. No client exists before [start] (D-07: sync OFF = zero Data Layer
 * calls). The only input is the own-history Flow plus [SyncSettings]; the ceremony's
 * ViewModel and the roll store interface are never referenced, and peer rolls only ever
 * live in [peerEntries] and [peerCard] (never in roll_store). Listener callbacks are
 * marshalled onto the scope even though they arrive on main.
 *
 * Any gate failure (Google Play services missing or outdated, Wearable API unavailable,
 * iOS companion on the watch) is silent solo mode: status Hidden, no further call, no
 * dialog, no notification (SYNC-05).
 */
class DataLayerSync(
    private val appContext: Context,
    private val ownHistory: Flow<List<HistoryEntry>>,
    private val settings: SyncSettings,
    private val isIosCompanion: () -> Boolean = { false },
) {
    companion object {
        const val HISTORY_PATH = "/dhd/v1/history"

        /** One revealed roll as a RollHistory line, by MessageClient: best effort, no replay. */
        const val LIVE_PATH = "/dhd/v1/live"

        /** Must equal the item in res/values/wear.xml (REL-07). */
        const val CAPABILITY = "deadly_honest_dice"

        private const val STATUS_REFRESH_MS = 10_000L

        private val HISTORY_URI: Uri = Uri.parse("wear://*$HISTORY_PATH")

        // The host wildcard is required, or the path filter is ignored.
        private val LIVE_URI: Uri = Uri.parse("wear://*$LIVE_PATH")
    }

    private val _status = MutableStateFlow<SyncStatus?>(null)

    /** Null = unresolved or stopped (the header applies the "Before first resolution" rule). */
    val status: StateFlow<SyncStatus?> = _status.asStateFlow()

    private val _peerEntries = MutableStateFlow<List<HistoryEntry>>(emptyList())

    /**
     * Decoded, hashHex-checked partner rolls from every peer node. Kept after [stop], so a list
     * scrolled to a partner row is still there on return; readers drop them while sync is OFF (D-08).
     */
    val peerEntries: StateFlow<List<HistoryEntry>> = _peerEntries.asStateFlow()

    private val _peerCard = MutableStateFlow<PeerCard?>(null)

    /** The newest live partner roll, in memory only. Kept across [stop] on screen off. */
    val peerCard: StateFlow<PeerCard?> = _peerCard.asStateFlow()

    fun clearPeerCard() {
        _peerCard.value = null
    }

    private var scope: CoroutineScope? = null
    private var dataClient: DataClient? = null
    private var nodeClient: NodeClient? = null
    private var capabilityClient: CapabilityClient? = null
    private var messageClient: MessageClient? = null
    private var localId: String? = null
    private var dataListener: DataClient.OnDataChangedListener? = null
    private var capabilityListener: CapabilityClient.OnCapabilityChangedListener? = null
    private var messageListener: MessageClient.OnMessageReceivedListener? = null

    /** Idempotent. Gates, then publishes on every own-history emission and reads peers. */
    fun start() {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = s
        // Before connect, so a roll made while the gates resolve is not taken for the stored history.
        s.launch { ownHistory.mirrorNewRolls(::send) }
        s.launch { connect(s) }
    }

    /** No sync UI in solo mode, so no partner rows kept from an earlier start either. */
    private fun goSolo() {
        _status.value = SyncStatus.Hidden
        _peerEntries.value = emptyList()
        clearPeerCard()
    }

    private suspend fun connect(s: CoroutineScope) {
        val gms = GoogleApiAvailability.getInstance()
        // Local PackageManager check first, so a device without Play services makes no call.
        if (gms.isGooglePlayServicesAvailable(appContext) != ConnectionResult.SUCCESS) {
            goSolo()
            return
        }
        val data = Wearable.getDataClient(appContext)
        val nodes = Wearable.getNodeClient(appContext)
        val caps = Wearable.getCapabilityClient(appContext)
        val messages = Wearable.getMessageClient(appContext)
        dataClient = data
        nodeClient = nodes
        capabilityClient = caps
        messageClient = messages

        val apiOk = try {
            gms.checkApiAvailability(data).await()
            true
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive() // our own cancellation propagates
            false
        } catch (e: Exception) {
            false
        }
        if (!apiOk || isIosCompanion()) {
            goSolo()
            return
        }
        val local = nodes.localNode.awaitOrNull()?.id
        if (local == null) {
            goSolo()
            return
        }
        localId = local

        val dl = DataClient.OnDataChangedListener { s.launch { readPeers() } }
        val cl = CapabilityClient.OnCapabilityChangedListener { s.launch { refreshStatus() } }
        val ml = MessageClient.OnMessageReceivedListener { event ->
            s.launch { _peerCard.value = peerCardFrom(_peerCard.value, event.data) }
        }
        dataListener = dl
        capabilityListener = cl
        messageListener = ml
        data.addListener(dl, HISTORY_URI, DataClient.FILTER_LITERAL)
        caps.addListener(cl, CAPABILITY)
        messages.addListener(ml, LIVE_URI, MessageClient.FILTER_LITERAL)

        // First emission after start = the D-08 full republish when sync turns ON.
        s.launch { ownHistory.collect { publish(it) } }
        readPeers()
        // Losing the direct link fires no capability event, so ask again while the app is visible.
        while (true) {
            refreshStatus()
            delay(STATUS_REFRESH_MS)
        }
    }

    private suspend fun publish(own: List<HistoryEntry>) {
        val data = dataClient ?: return
        // setUrgent: a non-urgent item may wait up to 30 minutes before syncing.
        data.putDataItem(PutDataRequest.create(HISTORY_PATH).setData(encodePayload(own)).setUrgent()).awaitOrNull()
    }

    /** To every reachable partner, once: a lost message is not sent again. */
    private suspend fun send(entry: HistoryEntry) {
        val messages = messageClient ?: return
        val caps = capabilityClient ?: return
        val local = localId ?: return
        val payload = encodePayload(listOf(entry))
        capableNodes(caps, CapabilityClient.FILTER_REACHABLE)
            ?.filter { it.id != local }
            ?.forEach { messages.sendMessage(it.id, LIVE_PATH, payload).awaitOrNull() }
    }

    /**
     * Reads every node's item regardless of reachability (Play services keeps the partner's
     * last item cached, so Disconnected still shows it) and drops this device's own item,
     * which the wildcard read includes.
     */
    private suspend fun readPeers() {
        val data = dataClient ?: return
        val local = localId ?: return
        val buffer = data.getDataItems(HISTORY_URI, DataClient.FILTER_LITERAL).awaitOrNull() ?: return
        // Copy the bytes out inside use {}: the buffer is released on close.
        val payloads = buffer.use { b -> b.filter { it.uri.host != local }.map { it.data ?: ByteArray(0) } }
        _peerEntries.value = payloads.flatMap { decodePeerPayload(it) }
    }

    /**
     * A failed capability query must not read as "app not installed": it reports Disconnected
     * after a partner was seen and Hidden otherwise. A failed node query is an empty set.
     * Connected needs a direct link (isNearby): a watch on Wi-Fi keeps listing a phone that is
     * offline as reachable.
     */
    private suspend fun refreshStatus() {
        val nodes = nodeClient ?: return
        val caps = capabilityClient ?: return
        val local = localId ?: return
        val connected = nodes.connectedNodes.awaitOrNull().orEmpty().mapTo(HashSet()) { it.id } - local
        val all = capableNodes(caps, CapabilityClient.FILTER_ALL)?.mapTo(HashSet()) { it.id }?.minus(local)
        val nearby = capableNodes(caps, CapabilityClient.FILTER_REACHABLE)
            ?.filter { it.isNearby }?.mapTo(HashSet()) { it.id }?.minus(local)
        val prefs = settings.prefs.first()
        if (all == null || nearby == null) {
            _status.value = if (prefs.peerEverSeen) SyncStatus.Disconnected else SyncStatus.Hidden
            return
        }
        val s = reduceSyncStatus(true, connected, all, nearby, prefs.peerEverSeen)
        if ((s == SyncStatus.Connected || all.isNotEmpty()) && !prefs.peerEverSeen) {
            settings.markPeerSeen() // D-09
        }
        _status.value = s
    }

    private suspend fun capableNodes(caps: CapabilityClient, filter: Int): Set<Node>? =
        caps.getCapability(CAPABILITY, filter).awaitOrNull()?.nodes

    /**
     * Idempotent. Removes the three listeners registered by [start] (the only calls made at
     * the OFF transition) and cancels the scope. The peer rows stay in memory: see [peerEntries].
     * The live card stays only when the screen is off; leaving the app clears it.
     * The published item is left in place: the partner keeps what was already sent (D-17).
     */
    fun stop() {
        dataListener?.let { dataClient?.removeListener(it) }
        capabilityListener?.let { capabilityClient?.removeListener(it) }
        messageListener?.let { messageClient?.removeListener(it) }
        dataListener = null
        capabilityListener = null
        messageListener = null
        scope?.cancel()
        scope = null
        dataClient = null
        nodeClient = null
        capabilityClient = null
        messageClient = null
        localId = null
        _status.value = null
        // shortcut: screen off, then unlocking straight into another app keeps the card; listen for the unlock if that matters.
        if (appContext.getSystemService(PowerManager::class.java)?.isInteractive != false) clearPeerCard()
    }

    /**
     * Opens this app's Play listing on [nodeId] (D-11). True if the partner accepted the
     * request within 5 s; false on any failure or timeout — never throws, never shows a
     * dialog, so a failure simply keeps the banner.
     */
    suspend fun openStoreOnPartner(nodeId: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setData(Uri.parse("market://details?id=" + appContext.packageName))
        return try {
            // withTimeoutOrNull, not withTimeout: a timeout must return false, not surface
            // as a CancellationException.
            withTimeoutOrNull(5_000) {
                RemoteActivityHelper(appContext).startRemoteActivity(intent, nodeId).await()
                true
            } ?: false
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive() // our own cancellation propagates
            false
        } catch (e: Exception) {
            false
        }
    }
}

/**
 * Every Play services await goes through here (Pitfall 2): any failure (including a
 * cancelled Task) maps to null, but the caller's own cancellation is rethrown so a read finishing after [DataLayerSync.stop] can never
 * change the peer rows.
 */
internal suspend fun <T> Task<T>.awaitOrNull(): T? = try {
    await()
} catch (e: CancellationException) {
    currentCoroutineContext().ensureActive() // our own cancellation propagates
    null
} catch (e: Exception) {
    null
}
