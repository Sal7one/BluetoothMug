package dev.sal7one.ble.android

import dev.sal7one.ble.Attribute
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GattRepliesTest {
    private val attribute = Attribute("service", "value", serviceInstance = 1, characteristicInstance = 2)
    private val read = ReplyKey(Operation.Read, attribute)

    @Test fun matchesOperationServiceCharacteristicInstancesAndDescriptor() = runTest {
        val replies = GattReplies()
        val key = ReplyKey(Operation.Configure, attribute, "cccd")
        val pending = async { replies.await(key) { true } }
        runCurrent()
        val unrelated = listOf(
            key.copy(operation = Operation.Write),
            key.copy(attribute = attribute.copy(service = "other")),
            key.copy(attribute = attribute.copy(characteristic = "other")),
            key.copy(attribute = attribute.copy(serviceInstance = 2)),
            key.copy(attribute = attribute.copy(characteristicInstance = 1)),
            key.copy(descriptor = "other"),
        )
        for (mismatch in unrelated) replies.deliver(mismatch, status = 5)
        runCurrent()
        assertFalse(pending.isCompleted)
        replies.deliver(key, status = 0)
        assertArrayEquals(byteArrayOf(), pending.await())
    }

    @Test fun synchronousCallbackWinsOnceAndCopiesThePayload() = runTest {
        val replies = GattReplies()
        val bytes = byteArrayOf(3)
        val result = replies.await(read) {
            replies.deliver(read, 0, bytes)
            bytes[0] = 4
            replies.deliver(read, 5)
            true
        }
        assertArrayEquals(byteArrayOf(3), result)
    }

    @Test fun rejectedDispatchAndErrorStatusReleaseTheSlot() = runTest {
        val replies = GattReplies()
        val rejection = runCatching { replies.await(read) { false } }.exceptionOrNull()
        assertTrue(rejection is IllegalStateException)
        val failed = runCatching {
            replies.await(read) {
                replies.deliver(read, 15)
                true
            }
        }.exceptionOrNull()
        assertEquals(15, (failed as GattFailure).status)
        val result = replies.await(read) {
            replies.deliver(read, 0, byteArrayOf(7))
            true
        }
        assertArrayEquals(byteArrayOf(7), result)
    }

    @Test fun overlappingDispatchCannotReplaceThePendingRequest() = runTest {
        val replies = GattReplies()
        val pending = async { replies.await(read) { true } }
        runCurrent()
        val error = runCatching {
            replies.await(read) { throw AssertionError("second dispatch reached the radio") }
        }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        replies.deliver(read, 0, byteArrayOf(1))
        assertArrayEquals(byteArrayOf(1), pending.await())
    }

    @Test fun lateReplyFromDisconnectedGattCannotCompleteAnIdenticalReadOnReconnect() = runTest {
        val old = GattReplies()
        val disconnected = IllegalStateException("disconnected")
        val pending = async { runCatching { old.await(read) { true } }.exceptionOrNull() }
        runCurrent()
        old.fail(disconnected)
        assertEquals(disconnected.message, pending.await()?.message)

        val fresh = GattReplies()
        val next = async { fresh.await(read) { true } }
        runCurrent()
        old.deliver(read, 0, byteArrayOf(1))
        runCurrent()
        assertFalse(next.isCompleted)
        fresh.deliver(read, 0, byteArrayOf(2))
        assertArrayEquals(byteArrayOf(2), next.await())
    }

    @Test fun cancelledWaitLeavesNoPendingCallback() = runTest {
        val replies = GattReplies()
        val waiting = launch { replies.await(read) { true } }
        runCurrent()
        waiting.cancelAndJoin()
        replies.deliver(read, 0)
        val write = ReplyKey(Operation.Write, attribute)
        val result = replies.await(write) {
            replies.deliver(write, 0)
            true
        }
        assertArrayEquals(byteArrayOf(), result)
    }

    @Test fun disconnectBetweenWriteAndReadbackRejectsDispatch() = runTest {
        val replies = GattReplies()
        val write = ReplyKey(Operation.Write, attribute)
        replies.await(write) {
            replies.deliver(write, 0)
            true
        }
        replies.fail(IllegalStateException("disconnected"))
        val error = runCatching {
            replies.await(read) { throw AssertionError("readback reached a closed link") }
        }.exceptionOrNull()
        assertEquals("disconnected", error?.message)
    }

    @Test fun cancelledWorkerNeverStartsTheNextRadioOperation() = runTest {
        val replies = GattReplies()
        var started = false
        launch {
            cancel()
            replies.await(read) { started = true; true }
        }.join()
        assertFalse(started)
        replies.await(read) { replies.deliver(read, 0); true }
    }
}
