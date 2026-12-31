package com.app.deadlyloudmouthdice.roll

import com.app.deadlyloudmouthdice.logic.ProvablyFairRNG
import com.app.deadlyloudmouthdice.presentation.roll.ClientSeedProvider
import com.app.deadlyloudmouthdice.presentation.roll.RollState
import com.app.deadlyloudmouthdice.presentation.roll.RollViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * D-02 ViewModel half: a recreated composition re-collecting the surviving
 * [RollViewModel] sees the same state and consumes no extra nonce (PHONE-06 rotation).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RollViewModelRotationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    // Golden vector #1, copied from RollViewModelTest.
    private val g1Server = "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89"
    private val g1Client = "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402"
    private val g1ServerHash = "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75"
    private val g1Nonce = 2

    private fun vmFor(store: FakeRollStore) =
        RollViewModel(ProvablyFairRNG(), store, ClientSeedProvider { g1Client }, serverSeedProvider = { g1Server })

    @Test
    fun idle_reCollected_keepsCommitment_andConsumesNoNonce() = runTest(mainDispatcherRule.dispatcher) {
        val store = FakeRollStore(initialNonce = g1Nonce - 1)
        val vm = vmFor(store)
        advanceUntilIdle()

        val first = vm.state.first()
        val second = vm.state.first()

        assertTrue(first is RollState.Committed)
        assertEquals(g1ServerHash, (first as RollState.Committed).serverSeedHash)
        assertEquals(first, second)
        assertEquals(0, store.nextNonceCount)
    }

    @Test
    fun revealed_reCollected_keepsRoll_withExactlyOneNonce() = runTest(mainDispatcherRule.dispatcher) {
        val store = FakeRollStore(initialNonce = g1Nonce - 1)
        val vm = vmFor(store)
        advanceUntilIdle()
        vm.onRoll()
        advanceUntilIdle()

        val first = vm.state.first()
        val second = vm.state.first()

        assertTrue(first is RollState.Revealed)
        assertTrue(second is RollState.Revealed)
        assertEquals((first as RollState.Revealed).roll, (second as RollState.Revealed).roll)
        assertEquals(1, store.nextNonceCount)
    }
}
