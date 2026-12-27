package dev.sal7one.ble

import dev.sal7one.pipeline.OperationTimeout
import dev.sal7one.pipeline.Outcome
import dev.sal7one.pipeline.PipelineClosed
import dev.sal7one.pipeline.Superseded
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.*
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class BleSessionTest {
    private val value = Attribute("service", "value")
    private val events = Attribute("service", "events")

    // A gate represents the first platform acknowledgement. Every call is observable,
    // even if the coroutine waiting for its result has since been cancelled.
    private class Link : BleLink {
        override val disconnected = MutableStateFlow(false)
        override val notifications = MutableSharedFlow<Notification>()
        val ack = CompletableDeferred<Unit>()
        val operations = mutableListOf<String>()
        var closes = 0
        private var stored = byteArrayOf(0)

        override fun supports(attribute: Attribute, access: Access) = true

        override suspend fun read(attribute: Attribute): ByteArray {
            operations.add("read")
            ack.await()
            return stored.copyOf()
        }

        override suspend fun write(attribute: Attribute, value: ByteArray) {
            operations.add("write ${value.first()}")
            ack.await()
            stored = value.copyOf()
        }

        override suspend fun subscribe(attribute: Attribute) {
            operations.add("subscribe")
            ack.await()
        }

        override fun close() {
            closes++
        }
    }

    @Test fun readbackCannotBeOvertakenOrReplacedByNewerWrite() = runTest {
        val link = Link()
        val session = BleSession(backgroundScope, link)
        val first = async { session.writeAndRead(value, byteArrayOf(1), "first", key = "level") }
        runCurrent()
        val stale = async { session.write(value, byteArrayOf(2), key = "level") }
        runCurrent()
        val payload = byteArrayOf(3)
        val latest = async { session.writeAndRead(value, payload, "latest", key = "level") }
        runCurrent()
        payload[0] = 99

        assertFailsWith<Superseded> { stale.await() }
        assertEquals(listOf("write 1"), link.operations)
        link.ack.complete(Unit)
        assertContentEquals(byteArrayOf(1), first.await())
        assertContentEquals(byteArrayOf(3), latest.await())
        assertEquals(listOf("write 1", "read", "write 3", "read"), link.operations)
    }

    @Test fun notificationsCannotAcknowledgeAnInFlightDescriptorWrite() = runTest {
        val link = Link()
        val session = BleSession(backgroundScope, link)
        val subscription = launch { session.subscribe(events) }
        val pushed = async { session.notifications.first() }
        runCurrent()
        subscription.cancelAndJoin()
        val read = async { session.read(value) }
        runCurrent()

        link.notifications.emit(Notification(events, byteArrayOf(9)))
        assertContentEquals(byteArrayOf(9), pushed.await().value)
        assertEquals(listOf("subscribe"), link.operations)
        assertFalse(read.isCompleted)
        link.ack.complete(Unit)
        assertContentEquals(byteArrayOf(0), read.await())
    }

    @Test fun timeoutClosesTransportAndDiscardsWaitingWrite() = runTest {
        val link = Link()
        val session = BleSession(backgroundScope, link, timeout = 50.milliseconds)
        val read = async { assertFailsWith<OperationTimeout> { session.read(value) } }
        runCurrent()
        val waiting = async { assertFailsWith<PipelineClosed> { session.write(value, byteArrayOf(7)) } }
        read.await()
        waiting.await()
        runCurrent()

        assertEquals(Outcome.TimedOut, session.snapshot.value.recent.first().outcome)
        assertEquals(listOf("read"), link.operations)
        assertEquals(1, link.closes)
        assertFailsWith<PipelineClosed> { session.read(value) }
        Unit
    }

    @Test fun disconnectReleasesBothCallersAndClosesExactlyOnce() = runTest {
        val link = Link()
        val session = BleSession(backgroundScope, link)
        val requests = List(2) { async { assertFailsWith<PipelineClosed> { session.read(value) } } }
        runCurrent()
        link.disconnected.value = true
        requests.awaitAll()
        session.close()
        runCurrent()
        assertTrue(session.snapshot.value.closed)
        assertEquals(1, link.closes)
        assertEquals(listOf("read"), link.operations)
    }

    @Test fun cancellingOwnerReleasesLinkWithoutExplicitClose() = runTest {
        val owner = Job()
        val link = Link()
        val session = BleSession(CoroutineScope(coroutineContext + owner), link)
        runCurrent()
        owner.cancelAndJoin()
        assertTrue(session.snapshot.value.closed)
        assertEquals(1, link.closes)
    }

    @Test fun invalidTimeoutDoesNotAttachAChildToTheOwner() = runTest {
        val owner = Job()
        try {
            assertFailsWith<IllegalArgumentException> {
                BleSession(CoroutineScope(coroutineContext + owner), Link(), 0.milliseconds)
            }
            assertFalse(owner.children.any())
        } finally {
            owner.cancelAndJoin()
        }
    }

    @Test fun closeCompletesCurrentAndFutureNotificationCollectors() = runTest {
        val link = Link()
        val session = BleSession(backgroundScope, link)
        val collected = async { session.notifications.toList() }
        runCurrent()
        assertEquals(1, link.notifications.subscriptionCount.value)
        link.notifications.emit(Notification(events, byteArrayOf(8)))
        runCurrent()
        session.close()
        runCurrent()

        assertTrue(collected.isCompleted)
        assertContentEquals(byteArrayOf(8), collected.await().single().value)
        assertEquals(0, link.notifications.subscriptionCount.value)
        assertTrue(session.notifications.toList().isEmpty())
        assertFalse(session.supports(value, Access.Read))
    }
}
