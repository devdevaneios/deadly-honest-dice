package com.app.deadlyloudmouthdice.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SYNC-05 / SYNC-06 reducer truth table and the D-09 / D-11 / D-12 header-visibility rule. */
class SyncStatusTest {

    private fun reduce(
        available: Boolean = true,
        connected: Set<String> = emptySet(),
        all: Set<String> = emptySet(),
        nearby: Set<String> = emptySet(),
        everSeen: Boolean = false,
    ) = reduceSyncStatus(available, connected, all, nearby, everSeen)

    private fun prefs(enabled: Boolean = true, everSeen: Boolean = false, dismissed: Boolean = false) =
        SyncPrefs(enabled = enabled, peerEverSeen = everSeen, installDismissed = dismissed)

    // --- reduceSyncStatus ---

    @Test
    fun unavailable_isHidden_evenWithNodes() {
        assertEquals(SyncStatus.Hidden, reduce(available = false, connected = setOf("n1"), all = setOf("n1"), nearby = setOf("n1"), everSeen = true))
    }

    @Test
    fun available_noNodes_neverSeen_isHidden() {
        assertEquals(SyncStatus.Hidden, reduce())
    }

    @Test
    fun connectedNodeWithoutCapability_isAppMissing() {
        assertEquals(SyncStatus.AppMissing("n1"), reduce(connected = setOf("n1")))
    }

    @Test
    fun capableNearby_isConnected() {
        assertEquals(SyncStatus.Connected, reduce(connected = setOf("n1"), all = setOf("n1"), nearby = setOf("n1")))
    }

    @Test
    fun capableConnectedWithoutDirectLink_isDisconnected() {
        assertEquals(SyncStatus.Disconnected, reduce(connected = setOf("n1"), all = setOf("n1")))
    }

    @Test
    fun onlyPeerEverSeen_isDisconnected() {
        assertEquals(SyncStatus.Disconnected, reduce(everSeen = true))
    }

    @Test
    fun nearbyCapableNode_winsOverSecondNodeWithoutApp() {
        assertEquals(
            SyncStatus.Connected,
            reduce(connected = setOf("n1", "n2"), all = setOf("n1"), nearby = setOf("n1")),
        )
    }

    // --- syncHeader ---

    @Test
    fun header_settingsNotLoaded_isAbsent() {
        assertNull(syncHeader(null, SyncStatus.Connected))
    }

    @Test
    fun header_enabledHidden_isAbsent() {
        assertNull(syncHeader(prefs(), SyncStatus.Hidden))
    }

    @Test
    fun header_enabledConnected_isVisible() {
        assertEquals(SyncHeader(true, SyncStatus.Connected, false), syncHeader(prefs(), SyncStatus.Connected))
    }

    @Test
    fun header_disabledAfterPeerSeen_isVisible_noInstall() {
        val h = syncHeader(prefs(enabled = false, everSeen = true), null)!!
        assertEquals(false, h.enabled)
        assertEquals(false, h.showInstall)
    }

    @Test
    fun header_disabledNeverSeen_isAbsent() {
        assertNull(syncHeader(prefs(enabled = false), SyncStatus.Connected))
    }

    @Test
    fun header_unresolvedAfterPeerSeen_rendersDisconnected() {
        assertEquals(
            SyncHeader(true, SyncStatus.Disconnected, false),
            syncHeader(prefs(everSeen = true), null),
        )
    }

    @Test
    fun header_unresolvedNeverSeen_isAbsent() {
        assertNull(syncHeader(prefs(), null))
    }

    @Test
    fun header_appMissingNotDismissed_showsInstall() {
        assertEquals(
            SyncHeader(true, SyncStatus.AppMissing("n1"), true),
            syncHeader(prefs(), SyncStatus.AppMissing("n1")),
        )
    }

    @Test
    fun header_appMissingDismissed_keepsStatus_noInstall() {
        assertEquals(
            SyncHeader(true, SyncStatus.AppMissing("n1"), false),
            syncHeader(prefs(dismissed = true), SyncStatus.AppMissing("n1")),
        )
    }

    @Test
    fun header_disabledAppMissing_neverShowsInstall() {
        val h = syncHeader(prefs(enabled = false, everSeen = true), SyncStatus.AppMissing("n1"))!!
        assertEquals(false, h.showInstall)
    }
}
