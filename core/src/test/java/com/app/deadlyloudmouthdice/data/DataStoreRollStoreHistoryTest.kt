package com.app.deadlyloudmouthdice.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * history_v1 over a REAL temp-file Preferences DataStore (HIST-01, D-13): written in the
 * same edit as the last roll, survives a simulated restart, self-heals malformed lines.
 * Scaffolding copied from [DataStoreRollStoreTest].
 */
class DataStoreRollStoreHistoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun newScope(): CoroutineScope =
        CoroutineScope(Dispatchers.IO + SupervisorJob())

    private fun rawOver(file: File, scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = scope) { file }

    private suspend fun close(scope: CoroutineScope) {
        scope.coroutineContext[Job]!!.cancelAndJoin()
    }

    private val goldenRoll = Roll(
        serverSeed = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89",
        serverSeedHash = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75",
        clientSeed = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402",
        nonce = 2,
        face = 1,
        hashHex = "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd",
    )

    @Test
    fun history_isEmpty_beforeAnySave() = runTest {
        val scope = newScope()
        val store = DataStoreRollStore(rawOver(tempFolder.newFile("roll.preferences_pb"), scope), clock = { 1_000L })
        try {
            assertEquals(emptyList<HistoryEntry>(), store.history().first())
        } finally {
            close(scope)
        }
    }

    @Test
    fun saveLastRoll_writesHistoryInSameSnapshot_andKeySetIsExact() = runTest {
        val scope = newScope()
        val raw = rawOver(tempFolder.newFile("roll.preferences_pb"), scope)
        val store = DataStoreRollStore(raw, clock = { 1_000L })
        try {
            store.saveLastRoll(goldenRoll)
            val names = raw.data.first().asMap().keys.map { it.name }.toSet()
            assertEquals(
                setOf(
                    "last_server_seed", "last_server_seed_hash", "last_client_seed",
                    "last_nonce", "last_face", "last_hash_hex", "history_v1",
                ),
                names,
            )
            assertEquals(listOf(HistoryEntry(goldenRoll, 1_000L)), store.history().first())
            assertEquals(goldenRoll, store.lastRoll())
        } finally {
            close(scope)
        }
    }

    @Test
    fun history_survivesRestart() = runTest {
        val file = tempFolder.newFile("roll.preferences_pb")
        val scope1 = newScope()
        DataStoreRollStore(rawOver(file, scope1), clock = { 1_000L }).saveLastRoll(goldenRoll)
        close(scope1)

        val scope2 = newScope()
        try {
            val reopened = DataStoreRollStore(rawOver(file, scope2), clock = { 2_000L })
            assertEquals(listOf(HistoryEntry(goldenRoll, 1_000L)), reopened.history().first())
        } finally {
            close(scope2)
        }
    }

    @Test
    fun malformedLine_isDropped_andNextSavePurgesIt() = runTest {
        val scope = newScope()
        val raw = rawOver(tempFolder.newFile("roll.preferences_pb"), scope)
        val store = DataStoreRollStore(raw, clock = { 2_000L })
        val key = stringPreferencesKey("history_v1")
        val first = HistoryEntry(goldenRoll, 1_000L)
        val garbage = "not,a,valid,line"
        try {
            raw.edit { it[key] = garbage + "\n" + RollHistory.encode(first) }
            assertEquals(listOf(first), store.history().first())

            val second = goldenRoll.copy(hashHex = "%064x".format(7))
            store.saveLastRoll(second)

            assertEquals(listOf(first, HistoryEntry(second, 2_000L)), store.history().first())
            val stored = raw.data.first()[key]!!
            assertFalse("garbage must be purged: $stored", stored.contains(garbage))
            assertTrue(stored.lines().size == 2)
        } finally {
            close(scope)
        }
    }
}
