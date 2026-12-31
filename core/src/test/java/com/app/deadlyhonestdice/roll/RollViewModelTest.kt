package com.app.deadlyhonestdice.roll

import com.app.deadlyhonestdice.data.Roll
import com.app.deadlyhonestdice.logic.ProvablyFairRNG
import com.app.deadlyhonestdice.presentation.roll.ClientSeedProvider
import com.app.deadlyhonestdice.presentation.roll.RollState
import com.app.deadlyhonestdice.presentation.roll.RollViewModel
import com.app.deadlyhonestdice.presentation.roll.VerifyStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Proves the COMMITTED → ROLLING → REVEALED state machine, the CORE-02
 * nonce-persist-before-roll ordering, the VERIFY-01 two-sub-check decomposition,
 * and Pattern 5 rehydration — all off the UI thread against the reused Phase 1
 * golden vectors (deterministic faces/hashes).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RollViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    // ---- Golden vectors (copied verbatim from ProvablyFairRNGTest / GOLDEN_VECTORS.md) ----
    // Vector #1: nonce=2, face=1
    private val g1Server = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89"
    private val g1Client = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402"
    private val g1ServerHash = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75"
    private val g1RollHash = "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd"
    private val g1Face = 1
    private val g1Nonce = 2

    // Vector #2 serverSeed — a second distinct valid seed for the "roll again" rotation check.
    private val g2Server = "d948fa5bebb8ba590b14f7d36f9a0a5ebabc71f2e1356ceaf0cdd2d36f5941f8"
    private val g2ServerHash = "09f530740e9a21910df9da5b5ab113e4ce2739840b353a26da615831208493de"

    // Vector #4: nonce=0, face=4 — anchor for the verify tamper cases.
    private val g4Server = "e925e0d1710785064595478f7b431b442f52af1c55875a99db0ea9656d0e9cda"
    private val g4Client = "16c2885525297d1180848aeac75b8fbddaf5e28db93c81cd95b65cf4fd93f906"
    private val g4ServerHash = "4256be8001f33394a979b93f7ff6bac294f11941c32c5012f44efe138f70d3c7"
    private val g4RollHash = "b5427ed712f6f245585fd1cf695535c1cbaf72970da27b5a05f77903d08427b2"
    private val g4Face = 4
    private val g4Nonce = 0

    private val rng = ProvablyFairRNG()

    /** A [ClientSeedProvider] that always returns the same fixed golden clientSeed. */
    private fun fixedClient(seed: String) = ClientSeedProvider { seed }

    /** Builds a ViewModel with a fixed serverSeed and clientSeed and a nonce-controlled store. */
    private fun vmFor(
        serverSeed: String,
        clientSeed: String,
        store: FakeRollStore,
    ) = RollViewModel(rng, store, fixedClient(clientSeed), serverSeedProvider = { serverSeed })

    // ---- init: synchronous Committed with the correct commitment hash (ROLL-01) ----
    @Test
    fun init_stateIsCommittedWithServerSeedHash() = runTest(mainDispatcherRule.dispatcher) {
        val vm = vmFor(g1Server, g1Client, FakeRollStore())
        advanceUntilIdle()
        val s = vm.state.value
        assertTrue("initial state must be Committed", s is RollState.Committed)
        assertEquals(g1ServerHash, (s as RollState.Committed).serverSeedHash)
    }

    // ---- onRoll happy path: Committed → Rolling → Revealed with golden face/hash (ROLL-02/03) ----
    @Test
    fun onRoll_emitsRollingThenRevealed_withGoldenTuple() = runTest(mainDispatcherRule.dispatcher) {
        val store = FakeRollStore(initialNonce = g1Nonce - 1) // first nextNonce() → g1Nonce
        val vm = vmFor(g1Server, g1Client, store)
        advanceUntilIdle()

        // Collector launched BEFORE onRoll so the conflated Rolling emission is captured.
        val emissions = mutableListOf<RollState>()
        val job = launch { vm.state.collect { emissions += it } }

        vm.onRoll()
        advanceUntilIdle()
        job.cancel()

        // Full ordered sequence — proves no illegal in-between state (ROLL-02).
        assertTrue("must pass through Rolling", emissions.any { it is RollState.Rolling })
        assertTrue("must end in Revealed", emissions.last() is RollState.Revealed)
        val rollingIdx = emissions.indexOfFirst { it is RollState.Rolling }
        val revealedIdx = emissions.indexOfLast { it is RollState.Revealed }
        assertTrue("Rolling must precede Revealed", rollingIdx in 0 until revealedIdx)

        val revealed = emissions.last() as RollState.Revealed
        assertEquals(g1Face, revealed.roll.face)
        assertEquals(g1RollHash, revealed.roll.hashHex)
        assertEquals(g1ServerHash, revealed.roll.serverSeedHash)
        assertEquals(g1Server, revealed.roll.serverSeed)
        assertEquals(g1Client, revealed.roll.clientSeed)
        assertEquals(g1Nonce, revealed.roll.nonce)
        assertEquals(null, revealed.verify)
    }

    // ---- CORE-02: nextNonce() persists BEFORE the roll is computed ----
    @Test
    fun onRoll_persistsNonceBeforeComputingRoll() = runTest(mainDispatcherRule.dispatcher) {
        val store = FakeRollStore(initialNonce = g1Nonce - 1)
        val vm = vmFor(g1Server, g1Client, store)
        advanceUntilIdle()

        vm.onRoll()
        advanceUntilIdle()

        // Store call ordering: the nonce is persisted before the tuple is saved.
        assertEquals(listOf("nextNonce", "saveLastRoll"), store.callLog)
        assertEquals(1, store.nextNonceCount)

        // Data-dependency proof: the revealed face/hash are the golden values for THIS
        // nonce, so the roll could only have been computed AFTER nextNonce() returned it.
        val revealed = vm.state.value as RollState.Revealed
        assertEquals(g1Nonce, revealed.roll.nonce)
        assertEquals(g1Face, revealed.roll.face)
        assertEquals(g1RollHash, revealed.roll.hashHex)
    }

    // ---- ROLL-02: rolling again from Revealed resets to a fresh Committed (new hash) ----
    @Test
    fun onRoll_fromRevealed_resetsToFreshCommitted() = runTest(mainDispatcherRule.dispatcher) {
        val seeds = ArrayDeque(listOf(g1Server, g2Server))
        val store = FakeRollStore(initialNonce = g1Nonce - 1)
        val vm = RollViewModel(rng, store, fixedClient(g1Client), serverSeedProvider = { seeds.removeFirst() })
        advanceUntilIdle()

        vm.onRoll() // Committed(g1) → Revealed
        advanceUntilIdle()
        assertTrue(vm.state.value is RollState.Revealed)

        vm.onRoll() // Revealed → fresh Committed(g2)
        advanceUntilIdle()

        val s = vm.state.value
        assertTrue("must return to Committed", s is RollState.Committed)
        assertEquals(g2ServerHash, (s as RollState.Committed).serverSeedHash)
        assertNotEquals("commitment must rotate to a new hash", g1ServerHash, s.serverSeedHash)
    }

    // ---- VERIFY-01: a valid app-generated roll verifies as Valid ----
    @Test
    fun onVerify_validRoll_isValid() = runTest(mainDispatcherRule.dispatcher) {
        val store = FakeRollStore(initialNonce = g1Nonce - 1)
        val vm = vmFor(g1Server, g1Client, store)
        advanceUntilIdle()
        vm.onRoll()
        advanceUntilIdle()

        vm.onVerify()
        advanceUntilIdle()

        val revealed = vm.state.value as RollState.Revealed
        assertEquals(VerifyStatus.Valid, revealed.verify)
    }

    // ---- VERIFY-01: tampered commitment hash → Invalid(hashOk=false) ----
    @Test
    fun onVerify_tamperedHash_isInvalidHashOkFalse() = runTest(mainDispatcherRule.dispatcher) {
        val tampered = Roll(
            serverSeed = g4Server,
            serverSeedHash = "00".repeat(32), // wrong commitment
            clientSeed = g4Client,
            nonce = g4Nonce,
            face = g4Face,
            hashHex = g4RollHash,
        )
        val vm = RollViewModel(
            rng, FakeRollStore(preloadedLastRoll = tampered), fixedClient(g4Client),
            serverSeedProvider = { g4Server },
        )
        advanceUntilIdle() // rehydrates to Revealed(tampered)

        vm.onVerify()
        advanceUntilIdle()

        val verify = (vm.state.value as RollState.Revealed).verify
        assertTrue(verify is VerifyStatus.Invalid)
        assertFalse("hashOk must be false", (verify as VerifyStatus.Invalid).hashOk)
    }

    // ---- VERIFY-01: tampered face value → Invalid(valueOk=false) ----
    @Test
    fun onVerify_tamperedValue_isInvalidValueOkFalse() = runTest(mainDispatcherRule.dispatcher) {
        val tampered = Roll(
            serverSeed = g4Server,
            serverSeedHash = g4ServerHash, // correct commitment
            clientSeed = g4Client,
            nonce = g4Nonce,
            face = 3, // wrong face (actual is 4)
            hashHex = g4RollHash,
        )
        val vm = RollViewModel(
            rng, FakeRollStore(preloadedLastRoll = tampered), fixedClient(g4Client),
            serverSeedProvider = { g4Server },
        )
        advanceUntilIdle()

        vm.onVerify()
        advanceUntilIdle()

        val verify = (vm.state.value as RollState.Revealed).verify
        assertTrue(verify is VerifyStatus.Invalid)
        assertFalse("valueOk must be false", (verify as VerifyStatus.Invalid).valueOk)
        assertTrue("hashOk must be true (only the value was tampered)", verify.hashOk)
    }

    // ---- ROLL-04: the compute path is fast (generous bound) ----
    @Test
    fun onRoll_completesWellUnderLatencyBound() = runTest(mainDispatcherRule.dispatcher) {
        val store = FakeRollStore(initialNonce = g1Nonce - 1)
        val vm = vmFor(g1Server, g1Client, store)
        advanceUntilIdle()

        val startNs = System.nanoTime()
        vm.onRoll()
        advanceUntilIdle()
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000

        assertTrue("onRoll compute path must be well under 100ms, was ${elapsedMs}ms", elapsedMs < 100)
        assertTrue(vm.state.value is RollState.Revealed)
    }

    // ---- Pattern 5: a persisted tuple rehydrates directly into Revealed(roll, verify=null) ----
    @Test
    fun init_withPersistedRoll_rehydratesToRevealed() = runTest(mainDispatcherRule.dispatcher) {
        val persisted = Roll(g1Server, g1ServerHash, g1Client, g1Nonce, g1Face, g1RollHash)
        val vm = vmFor(g1Server, g1Client, FakeRollStore(preloadedLastRoll = persisted))
        advanceUntilIdle()

        val s = vm.state.value
        assertTrue("must rehydrate to Revealed", s is RollState.Revealed)
        assertEquals(persisted, (s as RollState.Revealed).roll)
        assertEquals(null, s.verify)
    }

    // ---- MD-01: onVerify() on a malformed/tampered persisted serverSeed must not throw ----
    @Test
    fun onVerify_malformedPersistedServerSeed_doesNotThrow_reportsInvalid() = runTest(mainDispatcherRule.dispatcher) {
        val malformed = Roll(
            serverSeed = "not-64-hex", // corrupted/tampered on-disk value (fails HEX64)
            serverSeedHash = g4ServerHash,
            clientSeed = g4Client,
            nonce = g4Nonce,
            face = g4Face,
            hashHex = g4RollHash,
        )
        val vm = RollViewModel(
            rng, FakeRollStore(preloadedLastRoll = malformed), fixedClient(g4Client),
            serverSeedProvider = { g4Server },
        )
        advanceUntilIdle() // rehydrates to Revealed(malformed)

        vm.onVerify() // must not throw despite the malformed serverSeed
        advanceUntilIdle()

        val verify = (vm.state.value as RollState.Revealed).verify
        assertTrue("must report Invalid, not throw", verify is VerifyStatus.Invalid)
        assertFalse("hashOk must be false", (verify as VerifyStatus.Invalid).hashOk)
        assertFalse("valueOk must be false", verify.valueOk)
    }

    // ---- MD-02: a user-initiated roll before rehydration completes must win the race ----
    @Test
    fun onRoll_beforeRehydrationCompletes_rehydrationDoesNotClobberFreshRoll() = runTest(mainDispatcherRule.dispatcher) {
        val stale = Roll(g1Server, g1ServerHash, g1Client, g1Nonce, g1Face, g1RollHash)
        val store = FakeRollStore(initialNonce = g4Nonce - 1, preloadedLastRoll = stale)
        val vm = vmFor(g4Server, g4Client, store)

        // Trigger a fresh roll IMMEDIATELY — before advanceUntilIdle() lets init{}'s
        // store.lastRoll() suspend point resolve — racing the rehydration coroutine.
        vm.onRoll()
        advanceUntilIdle()

        val s = vm.state.value
        assertTrue("must end in Revealed, was $s", s is RollState.Revealed)
        val revealed = (s as RollState.Revealed).roll
        assertEquals("fresh roll's nonce must win", g4Nonce, revealed.nonce)
        assertEquals("fresh roll's face must win", g4Face, revealed.face)
        assertEquals("fresh roll's hash must win", g4RollHash, revealed.hashHex)
        assertNotEquals("the stale persisted roll must never appear", stale, revealed)
    }
}
