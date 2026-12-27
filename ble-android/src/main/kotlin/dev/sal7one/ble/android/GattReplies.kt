package dev.sal7one.ble.android

import dev.sal7one.ble.Attribute
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class Operation { Read, Write, Configure }
internal data class ReplyKey(val operation: Operation, val attribute: Attribute, val descriptor: String? = null)

class GattFailure(val status: Int) : Exception(
    when (status) {
        5, 15 -> "Pairing required. Check the system pairing prompt."
        else -> "Bluetooth operation failed (GATT $status)"
    }
)

/** A callback slot, never a second queue. Allocate one instance per BluetoothGatt. */
internal class GattReplies {
    private sealed interface Slot
    private class Pending(val key: ReplyKey, val result: CompletableDeferred<ByteArray>) : Slot
    private class Closed(val cause: Throwable) : Slot
    private val slot = AtomicReference<Slot?>()

    suspend fun await(key: ReplyKey, dispatch: () -> Boolean): ByteArray {
        val pending = Pending(key, CompletableDeferred())
        if (!slot.compareAndSet(null, pending)) {
            (slot.get() as? Closed)?.let { throw it.cause }
            error("Overlapping GATT requests")
        }
        try {
            currentCoroutineContext().ensureActive()
            check(dispatch()) { "Android rejected the Bluetooth request" }
            return pending.result.await()
        } finally {
            slot.compareAndSet(pending, null)
        }
    }

    fun deliver(key: ReplyKey, status: Int, value: ByteArray = byteArrayOf()) {
        val pending = slot.get() as? Pending ?: return
        if (pending.key != key) return
        if (status == 0) pending.result.complete(value.copyOf())
        else pending.result.completeExceptionally(GattFailure(status))
    }

    fun fail(error: Throwable) {
        // A disconnect is terminal even if no request was pending at that instant.
        val pending = slot.getAndSet(Closed(error)) as? Pending ?: return
        pending.result.completeExceptionally(error)
    }
}
