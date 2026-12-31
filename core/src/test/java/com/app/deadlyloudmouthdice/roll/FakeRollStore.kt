package com.app.deadlyloudmouthdice.roll

import com.app.deadlyloudmouthdice.data.Roll
import com.app.deadlyloudmouthdice.data.RollStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield

/**
 * In-memory [RollStore] fake for fast, deterministic ViewModel tests.
 *
 * Faithful to the real [com.app.deadlyloudmouthdice.data.DataStoreRollStore] in the
 * one way that matters for observing the state machine: [nextNonce] and
 * [saveLastRoll] genuinely suspend (`yield()`), so the transient
 * [com.app.deadlyloudmouthdice.presentation.roll.RollState.Rolling] emission is
 * observable and not swallowed by StateFlow conflation.
 *
 * @param initialNonce the counter's starting value; the first [nextNonce] returns
 *   `initialNonce + 1`. Set to `1` to make the first roll use nonce `2` (golden
 *   vector #1).
 * @param preloadedLastRoll a persisted tuple for the rehydration test; when
 *   non-null, [lastRoll] returns it on construction (simulating an app restart).
 */
class FakeRollStore(
    initialNonce: Int = 0,
    preloadedLastRoll: Roll? = null,
) : RollStore {

    private var nonceCounter: Int = initialNonce
    private var stored: Roll? = preloadedLastRoll

    /** Ordered log of store calls — proves nextNonce is invoked before saveLastRoll (CORE-02). */
    val callLog: MutableList<String> = mutableListOf()

    /** Number of times [nextNonce] was invoked. */
    var nextNonceCount: Int = 0
        private set

    override suspend fun nextNonce(): Int {
        yield() // genuine suspension — real DataStore.edit{} suspends; keeps Rolling observable
        nextNonceCount++
        nonceCounter += 1
        callLog += "nextNonce"
        return nonceCounter
    }

    override suspend fun saveLastRoll(roll: Roll) {
        yield()
        callLog += "saveLastRoll"
        stored = roll
    }

    override suspend fun lastRoll(): Roll? {
        // MD-02 regression note: `yield()` under `UnconfinedTestDispatcher` (see
        // MainDispatcherRule) does NOT create a genuine suspension window — since
        // `isDispatchNeeded` is always false for that dispatcher, a yield()-suspended
        // continuation resumes synchronously within the SAME call stack, not via the
        // scheduler queue. That made `init{}`'s rehydration coroutine run to full
        // completion synchronously during `RollViewModel` construction, closing the
        // race window a MD-02 test needs BEFORE `onRoll()` could ever be called.
        // `delay()` is routed through the scheduler's virtual clock instead (a
        // `Delay`-interface mechanism, independent of `isDispatchNeeded`), so it
        // genuinely pauses here until an explicit `advanceUntilIdle()` — giving a
        // real interleaving window for `onRoll()` to run first.
        delay(1)
        return stored
    }
}
