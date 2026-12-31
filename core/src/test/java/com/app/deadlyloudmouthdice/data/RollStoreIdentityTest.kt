package com.app.deadlyloudmouthdice.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** PLAT-05: v1.0 watches keep state only if the DataStore file name and key names never change. */
class RollStoreIdentityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun storeName_isStillRollStore() {
        // Source match (DataStoreRollStore.kt is a byte-identical v1.0 move, so no constant to import).
        // Comments are stripped so a stale mention cannot pass; whitespace/extra args are tolerated.
        val code = File("src/main/java/com/app/deadlyloudmouthdice/data/DataStoreRollStore.kt").readText()
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//[^\n]*"), "")
        val delegate = Regex("""\bval\s+Context\.rollDataStore\b[^=]*?\bby\s+preferencesDataStore\(\s*name\s*=\s*"roll_store"\s*[,)]""")
        assertTrue("rollDataStore delegate must be named roll_store", delegate.containsMatchIn(code))
        assertEquals(1, Regex("""\bpreferencesDataStore\(""").findAll(code).count())
    }

    @Test
    fun v1KeyNames_areStillReadAndContinued() = runTest {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val raw = PreferenceDataStoreFactory.create(scope = scope) { tempFolder.newFile("roll_store.preferences_pb") }
        val roll = Roll(
            serverSeed = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89",
            serverSeedHash = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75",
            clientSeed = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402",
            nonce = 2,
            face = 1,
            hashHex = "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd",
        )
        try {
            raw.edit {
                it[intPreferencesKey("nonce_counter")] = 41
                it[stringPreferencesKey("last_server_seed")] = roll.serverSeed
                it[stringPreferencesKey("last_server_seed_hash")] = roll.serverSeedHash
                it[stringPreferencesKey("last_client_seed")] = roll.clientSeed
                it[intPreferencesKey("last_nonce")] = roll.nonce
                it[intPreferencesKey("last_face")] = roll.face
                it[stringPreferencesKey("last_hash_hex")] = roll.hashHex
            }
            val store = DataStoreRollStore(raw)
            assertEquals(roll, store.lastRoll())
            assertEquals(42, store.nextNonce())
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
        }
    }
}
