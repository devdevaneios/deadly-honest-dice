package com.app.deadlyhonestdice.sync

/** What the sync header can show about the partner device (SYNC-05, SYNC-06). */
sealed interface SyncStatus {
    /** Solo: no partner and no capable gate, so no sync UI at all (SYNC-05). */
    data object Hidden : SyncStatus

    /** A partner with this app has a direct link now, such as Bluetooth (SYNC-06). */
    data object Connected : SyncStatus

    /** A partner with this app is known without a direct link; rolls may still arrive over the internet (SYNC-06). */
    data object Disconnected : SyncStatus

    /** A connected node lacks this app; [nodeId] is where the install prompt opens (SYNC-06). */
    data class AppMissing(val nodeId: String) : SyncStatus
}

/**
 * Pure status reducer over one snapshot of the Google Play services queries. A nearby
 * capable node wins over a second node that lacks the app; [peerEverSeen] keeps the
 * partner known as [SyncStatus.Disconnected] once it drops out of every query.
 */
fun reduceSyncStatus(
    available: Boolean,
    connectedNodeIds: Set<String>,
    capableAll: Set<String>,
    capableNearby: Set<String>,
    peerEverSeen: Boolean,
): SyncStatus {
    val missing = connectedNodeIds - capableAll
    return when {
        !available -> SyncStatus.Hidden
        capableNearby.isNotEmpty() -> SyncStatus.Connected
        missing.isNotEmpty() -> SyncStatus.AppMissing(missing.first())
        capableAll.isNotEmpty() || peerEverSeen -> SyncStatus.Disconnected
        else -> SyncStatus.Hidden
    }
}

/** The History header row: toggle state, connection status, install banner. */
data class SyncHeader(val enabled: Boolean, val status: SyncStatus, val showInstall: Boolean)

/**
 * The header to render, or null when it must be absent.
 *
 * Null until the settings load. An unresolved status (null: not started, stopped or still
 * querying) renders as Disconnected after a partner was ever seen and as absent otherwise
 * Visible iff (enabled and status is not Hidden) or
 * (disabled and a partner was ever seen) per D-09. The install banner shows only while
 * enabled, the partner lacks the app and the prompt was never dismissed (D-11); a
 * dismissed prompt keeps the AppMissing status text (D-12).
 */
fun syncHeader(prefs: SyncPrefs?, resolved: SyncStatus?): SyncHeader? {
    if (prefs == null) return null
    val status = resolved ?: if (prefs.peerEverSeen) SyncStatus.Disconnected else SyncStatus.Hidden
    val visible = (prefs.enabled && status != SyncStatus.Hidden) || (!prefs.enabled && prefs.peerEverSeen)
    if (!visible) return null
    val showInstall = prefs.enabled && status is SyncStatus.AppMissing && !prefs.installDismissed
    return SyncHeader(prefs.enabled, status, showInstall)
}
