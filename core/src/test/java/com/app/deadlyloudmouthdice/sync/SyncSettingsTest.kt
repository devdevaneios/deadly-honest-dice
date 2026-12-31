package com.app.deadlyloudmouthdice.sync

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.app.deadlyloudmouthdice.data.DataStoreRollStore
import com.app.deadlyloudmouthdice.data.Roll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Per-device sync settings over a REAL temp-file Preferences DataStore (D-06, D-07, D-09,
 * D-12): default ON with nothing written, survive a restart, never touch roll data.
 * Scaffolding copied from DataStoreRollStoreHistoryTest.
 */
class SyncSettingsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun newScope(): CoroutineScope =
        CoroutineScope(Dispatchers.IO + SupervisorJob())

    private fun rawOver(file: File, scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = scope) { file }

    private suspend fun close(scope: CoroutineScope) {
        scope.coroutineContext[Job]!!.cancelAndJoin()
    }

    private val g1 = Roll(
        serverSeed = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89",
        serverSeedHash = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75",
        clientSeed = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402",
        nonce = 2,
        face = 1,
        hashHex = "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd",
    )

    @Test
    fun freshFile_defaultsOn_andWritesNothing() = runTest {
        val scope = newScope()
        val raw = rawOver(tempFolder.newFile("roll.preferences_pb"), scope)
        try {
            val settings = SyncSettings(raw)
            assertEquals(SyncPrefs(enabled = true, peerEverSeen = false, installDismissed = false), settings.prefs.first())
            assertTrue(raw.data.first().asMap().isEmpty())
        } finally {
            close(scope)
        }
    }

    @Test
    fun setEnabledFalse_survivesRestart() = runTest {
        val file = tempFolder.newFile("roll.preferences_pb")
        val scope1 = newScope()
        SyncSettings(rawOver(file, scope1)).setEnabled(false)
        close(scope1)

        val scope2 = newScope()
        try {
            assertEquals(false, SyncSettings(rawOver(file, scope2)).prefs.first().enabled)
        } finally {
            close(scope2)
        }
    }

    @Test
    fun turnedOffBeforeAnyCapablePartner_keepsTheSwitchReachable() = runTest {
        val scope = newScope()
        try {
            val settings = SyncSettings(rawOver(tempFolder.newFile("roll.preferences_pb"), scope))
            settings.setEnabled(false)
            assertNotNull(syncHeader(settings.prefs.first(), null))
        } finally {
            close(scope)
        }
    }

    @Test
    fun peerSeenAndDismissed_surviveRestart_enabledStaysOn() = runTest {
        val file = tempFolder.newFile("roll.preferences_pb")
        val scope1 = newScope()
        SyncSettings(rawOver(file, scope1)).apply {
            markPeerSeen()
            dismissInstallPrompt()
        }
        close(scope1)

        val scope2 = newScope()
        try {
            assertEquals(
                SyncPrefs(enabled = true, peerEverSeen = true, installDismissed = true),
                SyncSettings(rawOver(file, scope2)).prefs.first(),
            )
        } finally {
            close(scope2)
        }
    }

    @Test
    fun settingsWrites_leaveRollDataUntouched_keySetIsExact() = runTest {
        val scope = newScope()
        val raw = rawOver(tempFolder.newFile("roll.preferences_pb"), scope)
        val store = DataStoreRollStore(raw, clock = { 1_000L })
        val settings = SyncSettings(raw)
        try {
            store.saveLastRoll(g1)
            settings.setEnabled(false)
            settings.markPeerSeen()
            settings.dismissInstallPrompt()

            assertEquals(g1, store.lastRoll())
            assertEquals(1, store.history().first().size)
            assertEquals(
                setOf(
                    "last_server_seed", "last_server_seed_hash", "last_client_seed",
                    "last_nonce", "last_face", "last_hash_hex", "history_v1",
                    "sync_enabled", "peer_ever_seen", "install_prompt_dismissed",
                ),
                raw.data.first().asMap().keys.map { it.name }.toSet(),
            )
        } finally {
            close(scope)
        }
    }
}
