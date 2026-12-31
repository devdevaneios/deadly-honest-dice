package com.app.deadlyloudmouthdice.roll

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * JUnit4 rule that swaps `Dispatchers.Main` for a [TestDispatcher] so the
 * ViewModel's `viewModelScope` (which uses `Dispatchers.Main.immediate`) is
 * drivable from tests.
 *
 * [dispatcher] is exposed so a test can share its scheduler with `runTest` —
 * `runTest(mainDispatcherRule.dispatcher) { ... }` — guaranteeing a single
 * virtual clock across the ViewModel scope and the test body.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
