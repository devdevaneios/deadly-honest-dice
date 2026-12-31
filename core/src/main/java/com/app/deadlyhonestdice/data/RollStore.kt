package com.app.deadlyhonestdice.data

/**
 * Persistence seam for the roll ceremony (CORE-02).
 *
 * Injecting behind this interface lets 02-02's `RollViewModel` unit-tests use an
 * in-memory fake, while production uses [DataStoreRollStore] over a real
 * DataStore. The two load-bearing contracts:
 *
 * - [nextNonce] increments AND durably persists the global monotonic counter
 *   BEFORE returning, so no two rolls ever share a nonce — even across an app
 *   restart. A crash may *skip* a nonce (harmless gap); it must never *reuse*
 *   one.
 * - [lastRoll] treats a partial/half-written tuple as absent (returns null),
 *   never surfacing a half-populated [Roll].
 */
interface RollStore {
    /**
     * Atomically increments and persists the global nonce counter, returning the
     * new value. Called BEFORE the roll is computed — the whole CORE-02 no-reuse
     * guarantee.
     */
    suspend fun nextNonce(): Int

    /** Persists all six tuple fields of [roll] in a single atomic transaction. */
    suspend fun saveLastRoll(roll: Roll)

    /**
     * Reads back the last completed roll, or null if none was ever saved or the
     * persisted tuple is incomplete (half-written → "no reveal").
     */
    suspend fun lastRoll(): Roll?
}
