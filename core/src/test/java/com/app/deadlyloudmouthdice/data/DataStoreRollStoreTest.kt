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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Integration test for [DataStoreRollStore] over a REAL Preferences DataStore
 * backed by a temp file (datastore-preferences-core is JVM-capable
 * without an Android Context via [PreferenceDataStoreFactory]).
 *
 * The restart-simulation test proves the CORE-02 no-reuse-across-restart
 * guarantee. Each DataStore is created with its OWN cancellable scope; closing a
 * store = cancelling + joining that scope, which releases the file so a second
 * store can be opened over the SAME file (DataStore forbids two active instances
 * for one file — this cancel-then-recreate IS the simulated process restart).
 */
class DataStoreRollStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun newScope(): CoroutineScope =
        CoroutineScope(Dispatchers.IO + SupervisorJob())

    private fun storeOver(file: File, scope: CoroutineScope): DataStoreRollStore =
        DataStoreRollStore(PreferenceDataStoreFactory.create(scope = scope) { file })

    /** Cancel + join the store's scope — releases the file (a simulated restart). */
    private suspend fun close(scope: CoroutineScope) {
        scope.coroutineContext[Job]!!.cancelAndJoin()
    }

    // Golden vector #1 (from ProvablyFairRNGTest) — a valid 64-hex roll tuple.
    private val goldenRoll = Roll(
        serverSeed = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89",
        serverSeedHash = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75",
        clientSeed = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402",
        nonce = 2,
        face = 1,
        hashHex = "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd",
    )

    @Test
    fun nextNonce_returnsStrictlyIncreasing_fromOne() = runTest {
        val scope = newScope()
        val store = storeOver(tempFolder.newFile("roll.preferences_pb"), scope)
        try {
            assertEquals(1, store.nextNonce())
            assertEquals(2, store.nextNonce())
            assertEquals(3, store.nextNonce())
        } finally {
            close(scope)
        }
    }

    @Test
    fun nextNonce_survivesRestart_withNoReuse() = runTest {
        val file = tempFolder.newFile("roll.preferences_pb")

        // Store #1 — a few rolls, then "restart" (cancel scope, release file).
        val scope1 = newScope()
        val store1 = storeOver(file, scope1)
        val beforeRestart = mutableListOf<Int>()
        beforeRestart += store1.nextNonce()
        beforeRestart += store1.nextNonce()
        beforeRestart += store1.nextNonce()
        close(scope1)

        // Store #2 — NEW instance over the SAME file continues the counter.
        val scope2 = newScope()
        val store2 = storeOver(file, scope2)
        val afterRestart = mutableListOf<Int>()
        try {
            afterRestart += store2.nextNonce()
            afterRestart += store2.nextNonce()
        } finally {
            close(scope2)
        }

        val all = beforeRestart + afterRestart
        // Strictly increasing across the restart boundary.
        for (i in 1 until all.size) {
            assertTrue(
                "nonce sequence must strictly increase across restart: $all",
                all[i] > all[i - 1],
            )
        }
        // Zero reuse.
        assertEquals("no nonce may repeat across restart: $all", all.size, all.toSet().size)
        // Continuity: first post-restart value is exactly last pre-restart + 1.
        assertEquals(beforeRestart.last() + 1, afterRestart.first())
    }

    @Test
    fun saveLastRoll_thenLastRoll_roundTripsTheTuple() = runTest {
        val scope = newScope()
        val store = storeOver(tempFolder.newFile("roll.preferences_pb"), scope)
        try {
            store.saveLastRoll(goldenRoll)
            assertEquals(goldenRoll, store.lastRoll())
        } finally {
            close(scope)
        }
    }

    @Test
    fun lastRoll_returnsNull_whenNeverSaved() = runTest {
        val scope = newScope()
        val store = storeOver(tempFolder.newFile("roll.preferences_pb"), scope)
        try {
            assertNull(store.lastRoll())
        } finally {
            close(scope)
        }
    }

    @Test
    fun lastRoll_returnsNull_forHalfWrittenTuple() = runTest {
        val file = tempFolder.newFile("roll.preferences_pb")
        val scope = newScope()
        val raw: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) { file }
        val store = DataStoreRollStore(raw)
        try {
            // Write ONLY the serverSeed key — a partial/half-written tuple.
            raw.edit { prefs ->
                prefs[stringPreferencesKey("last_server_seed")] =
                    "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89"
            }
            assertNull("partial tuple must read back as absent", store.lastRoll())
        } finally {
            close(scope)
        }
    }
}
