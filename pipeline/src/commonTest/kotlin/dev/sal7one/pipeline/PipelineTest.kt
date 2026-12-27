package dev.sal7one.pipeline

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class PipelineTest {
    @Test fun boundedPriorityAndFifo() = runTest {
        val lane = Pipeline(backgroundScope, burstLimit = 2)
        val order = mutableListOf<Int>()
        var active = 0
        (1..6).map { i ->
            async {
                val priority = if (i <= 2) Priority.Background else Priority.Interactive
                lane.execute("op$i", priority) {
                    assertEquals(1, ++active)
                    delay(10)
                    order.add(i)
                    active--
                }
            }
        }.awaitAll()
        assertEquals(listOf(3, 4, 1, 5, 6, 2), order)
    }

    @Test fun cancelledWaiterCannotReleaseTheRadio() = runTest {
        val lane = Pipeline(backgroundScope)
        val ack = CompletableDeferred<Unit>()
        val first = launch { lane.execute("first") { ack.await() } }
        runCurrent()
        first.cancelAndJoin()
        val skipped = launch { lane.execute("skip") { error("cancelled work ran") } }
        val last = async { lane.execute("last") { 42 } }
        runCurrent()
        skipped.cancelAndJoin()
        assertFalse(last.isCompleted)
        assertEquals(1, lane.snapshot.value.waiting)
        ack.complete(Unit)
        assertEquals(42, last.await())
    }

    @Test fun replacesOnlyWaitingWorkEvenAtCapacity() = runTest {
        val lane = Pipeline(backgroundScope, capacity = 1)
        val active = async { lane.execute("a", key = "temp") { delay(20); 1 } }
        runCurrent()
        val stale = async { assertFailsWith<Superseded> { lane.execute("b", key = "temp") { 2 } } }
        runCurrent()
        assertFailsWith<PipelineFull> { lane.execute("read") {} }
        val latest = async { lane.execute("c", key = "temp") { 3 } }
        stale.await()
        assertEquals(1, active.await())
        assertEquals(3, latest.await())
    }

    @Test fun timeoutInvalidatesPendingAndFutureWork() = runTest {
        val lane = Pipeline(backgroundScope, timeout = 50.milliseconds)
        val first = async { assertFailsWith<OperationTimeout> { lane.execute("read") { awaitCancellation() } } }
        val next = async { assertFailsWith<PipelineClosed> { lane.execute("next") {} } }
        first.await()
        next.await()
        assertFailsWith<PipelineClosed> { lane.execute("retry") {} }
        assertEquals(Outcome.TimedOut, lane.snapshot.value.recent.first().outcome)
    }

    @Test fun failureDoesNotPoisonNextRead() = runTest {
        val lane = Pipeline(backgroundScope)
        assertFailsWith<IllegalArgumentException> { lane.execute("bad") { require(false) } }
        assertNull(lane.execute<String?>("optional") { null })
        repeat(30) { lane.execute("ok") {} }
        assertEquals(20, lane.snapshot.value.recent.size)
    }

    @Test fun ownerCancellationResolvesAllCallers() = runTest {
        val owner = Job()
        val lane = Pipeline(CoroutineScope(coroutineContext + owner))
        val requests = List(3) {
            async { assertFailsWith<PipelineClosed> { lane.execute("pending") { awaitCancellation() } } }
        }
        runCurrent()
        owner.cancelAndJoin()
        requests.awaitAll()
        assertTrue(lane.snapshot.value.closed)
        assertNull(lane.snapshot.value.active)
    }

    @Test fun explicitCloseIsIdempotentAndRejectsWork() = runTest {
        val lane = Pipeline(backgroundScope)
        val pending = async { assertFailsWith<PipelineClosed> { lane.execute("active") { awaitCancellation() } } }
        runCurrent()
        lane.close()
        lane.close()
        pending.await()
        assertFailsWith<PipelineClosed> { lane.execute("new") {} }
    }

    @Test fun independentSessionsCanExecuteConcurrently() = runTest {
        val one = Pipeline(backgroundScope)
        val two = Pipeline(backgroundScope)
        val barrier = CompletableDeferred<Unit>()
        val first = async { one.execute("waiting") { barrier.await() } }
        runCurrent()
        two.execute("signal") { barrier.complete(Unit) }
        first.await()
        assertFalse(one.snapshot.value.closed)
    }

    @Test fun recursiveSubmissionFailsBeforePoisoningTheSession() = runTest {
        val lane = Pipeline(backgroundScope)
        val other = Pipeline(backgroundScope)
        assertFailsWith<IllegalStateException> {
            lane.execute("outer") { coroutineScope { lane.execute("inner") { 1 } } }
        }
        assertEquals(0L, currentTime)
        assertEquals(42, lane.execute("valid") { other.execute("different lane") { 42 } })
    }

    @Test fun cancelledWaiterReleasesCapacityBeforeItsDispatcherResumes() = runTest {
        val lane = Pipeline(backgroundScope, capacity = 1)
        val ack = CompletableDeferred<Unit>()
        val first = launch { lane.execute("active") { ack.await() } }
        runCurrent()
        val waiter = launch { lane.execute("withdrawn") { error("should never dispatch") } }
        runCurrent()
        waiter.cancel()
        // Enter now, before the cancelled waiter's finally block has run.
        val next = async(start = CoroutineStart.UNDISPATCHED) { lane.execute("next") { 7 } }
        ack.complete(Unit)
        first.join()
        assertEquals(7, next.await())
        assertEquals(1, lane.snapshot.value.recent.count { it.outcome == Outcome.Cancelled })
    }

    @Test fun shorterTransportDeadlineUsesSameFailureContract() = runTest {
        val lane = Pipeline(backgroundScope, timeout = 100.milliseconds)
        assertFailsWith<OperationTimeout> {
            lane.execute("read") { withTimeout(10) { awaitCancellation() } }
        }
        assertEquals(10L, currentTime)
        assertTrue(lane.snapshot.value.closed)
        assertEquals(Outcome.TimedOut, lane.snapshot.value.recent.single().outcome)
    }

    @Test fun cancelledOwnerRejectsSubmissionsBeforeWorkerCleanup() = runTest {
        val owner = Job()
        val lane = Pipeline(CoroutineScope(coroutineContext + owner))
        owner.cancel()
        val rejected = async(start = CoroutineStart.UNDISPATCHED) {
            assertFailsWith<PipelineClosed> { lane.execute("too late") {} }
        }
        assertTrue(rejected.isCompleted)
        assertEquals(0, lane.snapshot.value.waiting)
        owner.join()
    }
}
