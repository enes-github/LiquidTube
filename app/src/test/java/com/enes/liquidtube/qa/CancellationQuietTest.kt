package com.enes.liquidtube.qa

import android.app.Application
import com.enes.liquidtube.data.MusicRepository
import com.enes.liquidtube.data.runSuspendCatching
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/**
 * A search or station replaced by a newer one is cancelled, not failed: nothing may be logged as "search failed" /
 * "radio failed" or shown as an error for it, and the cancellation must still end the coroutine.
 */
@RunWith(QaRunner::class)
@Config(sdk = [34], application = Application::class)
class CancellationQuietTest {
    @Before fun clearLog() { ShadowLog.clear() }

    private fun errors() = ShadowLog.getLogs().filter { it.type >= android.util.Log.WARN }

    @Test fun aCancelledRepositoryCallLogsNothing() = runBlocking {
        val repo = MusicRepository()
        val started = CompletableDeferred<Unit>()
        var result: Result<Unit>? = null
        val job = launch(Dispatchers.Default) {
            result = repo.io("search") { started.complete(Unit); awaitCancellation() }
        }
        withTimeout(10_000) { started.await() }
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertEquals("a cancelled call returns no result at all", null, result)
        assertTrue("logged: ${errors().map { it.msg }}", errors().none { it.msg.contains("failed") })
    }

    @Test fun aRealFailureIsStillLoggedAndReturned() = runBlocking {
        val r = MusicRepository().io("radio") { throw java.io.IOException("no route") }
        assertTrue(r.isFailure)
        assertTrue(errors().any { it.msg == "radio failed" })
    }

    @Test fun runSuspendCatchingRethrowsCancellationButKeepsOtherErrors() = runBlocking {
        var failure: Throwable? = null
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            runSuspendCatching { awaitCancellation() }.onFailure { failure = it }
            failure = IllegalStateException("went on after it was cancelled")
        }
        job.cancelAndJoin()
        assertEquals(null, failure)
        val other = runSuspendCatching { error("boom") }
        assertFalse(other.isSuccess)
        assertEquals("boom", other.exceptionOrNull()?.message)
    }
}
