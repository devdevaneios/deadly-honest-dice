package com.app.deadlyloudmouthdice.sync

import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** D-08: a Play services read still running at stop() must never write peer rows afterwards. */
@OptIn(ExperimentalCoroutinesApi::class)
class AwaitOrNullTest {

    @Test
    fun readFinishingAfterCancel_neverReachesTheWrite() = runTest {
        val read = TaskCompletionSource<String>()
        var wrote = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            read.task.awaitOrNull()
            wrote = true
        }
        job.cancel()
        read.setResult("late rows")
        job.join()
        assertFalse(wrote)
    }

    @Test
    fun failedOrCancelledTask_isNull_whileTheCallerIsAlive() = runTest {
        assertNull(Tasks.forException<String>(IllegalStateException()).awaitOrNull())
        assertNull(Tasks.forCanceled<String>().awaitOrNull())
    }
}
