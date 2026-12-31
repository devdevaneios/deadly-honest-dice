package com.app.deadlyloudmouthdice.sync

import com.app.deadlyloudmouthdice.data.HistoryEntry
import com.app.deadlyloudmouthdice.data.Roll
import com.app.deadlyloudmouthdice.data.RollHistory
import com.app.deadlyloudmouthdice.logic.ProvablyFairRNG
import com.app.deadlyloudmouthdice.presentation.roll.ClientSeedProvider
import com.app.deadlyloudmouthdice.presentation.roll.RollState
import com.app.deadlyloudmouthdice.presentation.roll.RollViewModel
import com.app.deadlyloudmouthdice.presentation.roll.VerifyStatus
import com.app.deadlyloudmouthdice.roll.FakeRollStore
import com.app.deadlyloudmouthdice.roll.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** SYNC-01/03/04: the live send, the arriving-message reducer, the hold rule. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveRollTest {

    // Standard, not Unconfined: yield() in the fake store must really suspend for the concurrency tests.
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    // Golden vector #1 (nonce 2, face 1), as in PeerHistoryTest.
    private val g1 = Roll(
        serverSeed = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89",
        serverSeedHash = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75",
        clientSeed = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402",
        nonce = 2,
        face = 1,
        hashHex = "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd",
    )

    private val rng = ProvablyFairRNG()

    /** A REAL tuple: g1's seeds with nonce [n], face and hashHex recomputed. */
    private fun real(n: Int, at: Long = n.toLong()): HistoryEntry {
        val (face, hashHex) = rng.rollWithHash(g1.serverSeed, g1.clientSeed, n)
        return HistoryEntry(g1.copy(nonce = n, face = face, hashHex = hashHex), at)
    }

    private fun bytes(vararg entries: HistoryEntry) = encodePayload(entries.toList())

    private fun arrive(entry: HistoryEntry) = peerCardFrom(null, bytes(entry))

    private suspend fun sentFrom(vararg histories: List<HistoryEntry>) =
        flowOf(*histories).newOwnRolls().toList()

    // --- newOwnRolls ---

    @Test
    fun firstEmission_isNotSent() = runTest {
        assertEquals(emptyList<HistoryEntry>(), sentFrom(listOf(real(1), real(2))))
    }

    @Test
    fun firstRollOnEmptyHistory_isSentOnce() = runTest {
        assertEquals(listOf(real(1)), sentFrom(emptyList(), listOf(real(1))))
    }

    @Test
    fun sameNewestRollAgain_isNotSent() = runTest {
        assertEquals(listOf(real(2)), sentFrom(listOf(real(1)), listOf(real(1), real(2)), listOf(real(2))))
    }

    @Test
    fun newRollAtTheCap_isSent() = runTest {
        val full = (1..RollHistory.MAX_ENTRIES).map { real(it) }
        val next = real(RollHistory.MAX_ENTRIES + 1)
        assertEquals(listOf(next), sentFrom(full, full.drop(1) + next))
    }

    // --- mirrorNewRolls, virtual time ---

    private fun TestScope.mirror(history: MutableStateFlow<List<HistoryEntry>>, send: suspend (HistoryEntry) -> Unit) =
        launch { history.mirrorNewRolls(send) }.also { runCurrent() }

    private fun TestScope.roll(history: MutableStateFlow<List<HistoryEntry>>, entry: HistoryEntry) {
        history.value += entry
        runCurrent()
    }

    private fun TestScope.pass(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    @Test
    fun send_waitsForTheReveal() = runTest(mainDispatcherRule.dispatcher) {
        val history = MutableStateFlow(emptyList<HistoryEntry>())
        val sent = mutableListOf<HistoryEntry>()
        val job = mirror(history) { sent += it }
        roll(history, real(1))
        pass(1499)
        assertEquals(0, sent.size)
        pass(1)
        assertEquals(listOf(real(1)), sent)
        job.cancel()
    }

    @Test
    fun twoQuickRolls_areBothSentInOrder() = runTest(mainDispatcherRule.dispatcher) {
        val history = MutableStateFlow(emptyList<HistoryEntry>())
        val sent = mutableListOf<HistoryEntry>()
        val job = mirror(history) { sent += it }
        roll(history, real(1))
        pass(100)
        roll(history, real(2))
        pass(LIVE_SEND_DELAY_MS)
        assertEquals(listOf(real(1), real(2)), sent)
        job.cancel()
    }

    @Test
    fun cancelDuringTheDelay_sendsNothing() = runTest(mainDispatcherRule.dispatcher) {
        val history = MutableStateFlow(emptyList<HistoryEntry>())
        val sent = mutableListOf<HistoryEntry>()
        val job = mirror(history) { sent += it }
        roll(history, real(1))
        pass(1000)
        job.cancel()
        advanceUntilIdle()
        assertEquals(0, sent.size)
    }

    @Test
    fun hangingSend_doesNotHoldBackTheNext() = runTest(mainDispatcherRule.dispatcher) {
        val history = MutableStateFlow(emptyList<HistoryEntry>())
        val sent = mutableListOf<HistoryEntry>()
        val job = mirror(history) {
            sent += it
            if (it == real(1)) awaitCancellation()
        }
        roll(history, real(1))
        pass(LIVE_SEND_DELAY_MS)
        roll(history, real(2))
        pass(LIVE_SEND_DELAY_MS)
        assertEquals(listOf(real(1), real(2)), sent)
        job.cancel()
    }

    // --- peerCardFrom ---

    @Test
    fun roundTrip_becomesValidCard() {
        val e = real(3, at = 1000L)
        assertEquals(PeerCard(e, VerifyStatus.Valid), arrive(e))
    }

    @Test
    fun wrongFace_isInvalidValue() {
        val tampered = HistoryEntry(g1.copy(face = 2), 1000L)
        assertEquals(VerifyStatus.Invalid(hashOk = true, valueOk = false), arrive(tampered)?.verify)
    }

    @Test
    fun wrongServerSeedHash_isInvalidHash() {
        val v = arrive(HistoryEntry(g1.copy(serverSeedHash = "00".repeat(32)), 1000L))?.verify
        assertTrue("must be Invalid with hashOk=false: $v", v is VerifyStatus.Invalid && !v.hashOk)
    }

    @Test
    fun badPayloads_keepTheCurrentCard() {
        val current = arrive(real(1))
        val line = RollHistory.encode(real(2))
        val bad = mapOf(
            "malformed" to "a,b,c".toByteArray(),
            "oversized" to (line + "\n" + "x".repeat(MAX_PEER_PAYLOAD_BYTES)).toByteArray(),
            "empty" to ByteArray(0),
            "two rolls" to bytes(real(2), real(3)),
            "forged hash" to bytes(real(2).let { it.copy(roll = it.roll.copy(hashHex = "00".repeat(32))) }),
        )
        bad.forEach { (name, payload) ->
            assertSame(name, current, peerCardFrom(current, payload))
            assertNull(name, peerCardFrom(null, payload))
        }
    }

    @Test
    fun sameHashAgain_keepsTheSameInstance() {
        val current = arrive(real(1))
        assertSame(current, peerCardFrom(current, bytes(real(1, at = 99))))
    }

    @Test
    fun differentRoll_replacesTheCard() {
        assertEquals(real(2), peerCardFrom(arrive(real(1)), bytes(real(2)))?.entry)
    }

    // --- heldCard ---

    @Test
    fun heldCard_busy_keepsWhatIsShownUnlessCleared() {
        assertNull(heldCard(null, "B", busy = true))
        assertEquals("A", heldCard("A", "B", busy = true))
        assertNull(heldCard("A", null, busy = true))
    }

    @Test
    fun heldCard_idle_showsTheLatest() {
        assertEquals("B", heldCard(null, "B", busy = false))
        assertEquals("B", heldCard("A", "B", busy = false))
    }

    // --- SYNC-04: the reducer has no access to the roll or the nonce. The screen wiring is proven on devices only. ---

    private fun viewModel(store: FakeRollStore) = RollViewModel(
        rng, store, ClientSeedProvider { g1.clientSeed }, serverSeedProvider = { g1.serverSeed },
    )

    @Test
    fun arrivalDuringALocalRoll_leavesTheRollAndNonceAlone() = runTest(mainDispatcherRule.dispatcher) {
        val store = FakeRollStore(initialNonce = 1)
        val vm = viewModel(store)
        advanceUntilIdle()
        var card: PeerCard? = null
        vm.onRoll()
        launch { // queued behind the roll: runs inside its suspension
            assertTrue(vm.state.value is RollState.Rolling)
            card = peerCardFrom(card, bytes(real(4)))
        }
        advanceUntilIdle()
        assertNotNull(card)
        assertEquals(1, store.nextNonceCount)
        assertEquals(g1.hashHex, (vm.state.value as RollState.Revealed).roll.hashHex)
    }

    @Test
    fun arrivalWhileCommitted_leavesStateAndStoreAlone() = runTest(mainDispatcherRule.dispatcher) {
        val store = FakeRollStore()
        val vm = viewModel(store)
        advanceUntilIdle()
        val before = vm.state.value
        assertNotNull(arrive(real(4)))
        advanceUntilIdle()
        assertTrue(before is RollState.Committed)
        assertEquals(before, vm.state.value)
        assertEquals(0, store.nextNonceCount)
        assertTrue(store.callLog.isEmpty())
    }
}
