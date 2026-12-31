package com.app.deadlyhonestdice.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Application-scoped DataStore delegate. 02-02's `RollViewModelFactory` obtains
 * the store from the application [Context] via `appContext.rollDataStore`.
 */
val Context.rollDataStore: DataStore<Preferences> by preferencesDataStore(name = "roll_store")

/**
 * [RollStore] backed by a Preferences [DataStore] (CORE-02).
 *
 * The `edit { }` block is transactional and serialized: it completes only after
 * the data is durably on disk, and concurrent edits are ordered — so two rapid
 * rolls cannot read the same counter.
 */
class DataStoreRollStore(
    private val dataStore: DataStore<Preferences>,
    private val clock: () -> Long = System::currentTimeMillis,
) : RollStore {

    private companion object {
        val NONCE_KEY = intPreferencesKey("nonce_counter")

        val SERVER_SEED_KEY = stringPreferencesKey("last_server_seed")
        val SERVER_SEED_HASH_KEY = stringPreferencesKey("last_server_seed_hash")
        val CLIENT_SEED_KEY = stringPreferencesKey("last_client_seed")
        val LAST_NONCE_KEY = intPreferencesKey("last_nonce")
        val FACE_KEY = intPreferencesKey("last_face")
        val HASH_HEX_KEY = stringPreferencesKey("last_hash_hex")

        /** Capped local history (D-13), newline-separated [RollHistory] lines. */
        val HISTORY_KEY = stringPreferencesKey("history_v1")
    }

    /**
     * Increment AND persist the nonce inside a SINGLE atomic `edit { }`, BEFORE
     * the caller computes the roll. This is the entire CORE-02 no-reuse-across-
     * restart guarantee — do NOT increment in memory and persist later, and do
     * NOT use a non-`edit` read-then-write (Pitfall 1).
     */
    override suspend fun nextNonce(): Int {
        var newValue = 0
        dataStore.edit { prefs ->
            newValue = (prefs[NONCE_KEY] ?: 0) + 1
            prefs[NONCE_KEY] = newValue
        }
        return newValue
    }

    /**
     * Persist all six tuple fields in ONE `edit { }` transaction (Pitfall 3 —
     * never field-by-field across multiple edits, which could leave a
     * half-written tuple on a crash).
     */
    override suspend fun saveLastRoll(roll: Roll) {
        dataStore.edit { prefs ->
            prefs[SERVER_SEED_KEY] = roll.serverSeed
            prefs[SERVER_SEED_HASH_KEY] = roll.serverSeedHash
            prefs[CLIENT_SEED_KEY] = roll.clientSeed
            prefs[LAST_NONCE_KEY] = roll.nonce
            prefs[FACE_KEY] = roll.face
            prefs[HASH_HEX_KEY] = roll.hashHex
            prefs[HISTORY_KEY] = RollHistory.append(prefs[HISTORY_KEY], HistoryEntry(roll, clock()))
        }
    }

    /**
     * Local roll history, oldest-first (the UI reverses). Not on [RollStore]: screens
     * read it, the ViewModel does not. `distinctUntilChanged` because the nonce edit
     * also emits a new Preferences snapshot.
     */
    fun history(): Flow<List<HistoryEntry>> =
        dataStore.data.map { RollHistory.decode(it[HISTORY_KEY]) }.distinctUntilChanged()

    /**
     * One-shot Flow read (`dataStore.data.first()`). Reconstruct the [Roll] only
     * if ALL six keys are present; if ANY field is absent the tuple is treated as
     * "no reveal" and null is returned (V5 input-validation control — never
     * surface a half-populated [Roll]).
     */
    override suspend fun lastRoll(): Roll? {
        val prefs = dataStore.data.first()
        val serverSeed = prefs[SERVER_SEED_KEY] ?: return null
        val serverSeedHash = prefs[SERVER_SEED_HASH_KEY] ?: return null
        val clientSeed = prefs[CLIENT_SEED_KEY] ?: return null
        val nonce = prefs[LAST_NONCE_KEY] ?: return null
        val face = prefs[FACE_KEY] ?: return null
        val hashHex = prefs[HASH_HEX_KEY] ?: return null
        return Roll(
            serverSeed = serverSeed,
            serverSeedHash = serverSeedHash,
            clientSeed = clientSeed,
            nonce = nonce,
            face = face,
            hashHex = hashHex,
        )
    }
}
