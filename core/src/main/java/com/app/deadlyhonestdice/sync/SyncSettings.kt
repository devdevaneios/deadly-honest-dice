package com.app.deadlyhonestdice.sync

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The three per-device sync settings. */
data class SyncPrefs(val enabled: Boolean, val peerEverSeen: Boolean, val installDismissed: Boolean)

/**
 * Per-device sync settings, never mirrored to the partner (D-07), stored as booleans in
 * the existing roll_store file. Callers pass `context.applicationContext.rollDataStore` —
 * never declare a second DataStore delegate (the store identity test counts exactly one).
 * Nothing is written eagerly; an absent sync_enabled reads as ON (D-06). Roll keys
 * (history_v1, last_*, nonce_counter) are never touched here.
 */
class SyncSettings(private val dataStore: DataStore<Preferences>) {

    private companion object {
        val ENABLED = booleanPreferencesKey("sync_enabled")
        val EVER_SEEN = booleanPreferencesKey("peer_ever_seen")
        val DISMISSED = booleanPreferencesKey("install_prompt_dismissed")
    }

    val prefs: Flow<SyncPrefs> = dataStore.data
        .map { SyncPrefs(it[ENABLED] ?: true, it[EVER_SEEN] ?: false, it[DISMISSED] ?: false) }
        .distinctUntilChanged()

    suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit {
            it[ENABLED] = enabled
            // OFF is only reachable from a visible header, which AppMissing shows before any capable
            // partner was seen: without this the header hides and sync can never be turned ON (D-09).
            if (!enabled) it[EVER_SEEN] = true
        }
    }

    /** D-09: once a capable partner was seen, the toggle stays visible even when OFF. */
    suspend fun markPeerSeen() {
        dataStore.edit { it[EVER_SEEN] = true }
    }

    /** D-12: dismissing the install banner is permanent. */
    suspend fun dismissInstallPrompt() {
        dataStore.edit { it[DISMISSED] = true }
    }
}
