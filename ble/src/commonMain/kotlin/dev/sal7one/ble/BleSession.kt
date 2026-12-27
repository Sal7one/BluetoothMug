package dev.sal7one.ble

import dev.sal7one.pipeline.Pipeline
import dev.sal7one.pipeline.Priority
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Canonical lowercase UUIDs. Include both instance IDs when a profile repeats UUIDs. */
data class Attribute(
    val service: String,
    val characteristic: String,
    val serviceInstance: Int? = null,
    val characteristicInstance: Int? = null,
)

enum class Access { Read, Write, Notify }
data class Notification(val source: Attribute, val value: ByteArray)

/** Platform boundary. One connected, discovered peripheral. Transfer ownership to BleSession. */
interface BleLink : AutoCloseable {
    val disconnected: StateFlow<Boolean>
    val notifications: Flow<Notification>
    fun supports(attribute: Attribute, access: Access): Boolean
    suspend fun read(attribute: Attribute): ByteArray
    suspend fun write(attribute: Attribute, value: ByteArray)
    suspend fun subscribe(attribute: Attribute)
}

/**
 * The only entry point for connected I/O. Subscribe and write/readback transactions
 * share the same single-flight lane. Never reuse a link across sessions.
 */
class BleSession(
    owner: CoroutineScope,
    private val link: BleLink,
    timeout: Duration = 6.seconds,
) : AutoCloseable {
    // Validate before attaching a child job to the owner. A failed constructor has no caller to close it.
    init { require(timeout.isPositive()) { "Operation timeout must be positive" } }

    private val lifetime = SupervisorJob(owner.coroutineContext[Job])
    private val scope = CoroutineScope(owner.coroutineContext + lifetime)
    private val lane = Pipeline(scope, timeout = timeout)
    val snapshot = lane.snapshot

    /** Stops collecting when this session ends, even if the platform uses a never-ending SharedFlow. */
    val notifications: Flow<Notification> = channelFlow {
        if (snapshot.value.closed) return@channelFlow
        val forwarding = launch(start = CoroutineStart.UNDISPATCHED) {
            link.notifications.collect { send(it) }
        }
        val stop = launch {
            snapshot.first { it.closed }
            forwarding.cancel()
        }
        forwarding.join()
        stop.cancel()
    }.buffer(0)

    init {
        lifetime.invokeOnCompletion { link.close() }
        scope.launch { link.disconnected.first { it }; close() }
        scope.launch { snapshot.first { it.closed }; close() }
    }

    fun supports(attribute: Attribute, access: Access) =
        !snapshot.value.closed && link.supports(attribute, access)

    suspend fun read(attribute: Attribute, label: String = "Read"): ByteArray =
        lane.execute(label, Priority.Background) { link.read(attribute) }

    suspend fun subscribe(attribute: Attribute) =
        lane.execute("Enable notifications") { link.subscribe(attribute) }

    suspend fun write(
        attribute: Attribute, bytes: ByteArray, label: String = "Write", key: String? = null,
    ) {
        val payload = bytes.copyOf()
        lane.execute(label, key = key) { link.write(attribute, payload) }
    }

    /** Readback stays adjacent to the write, even if a newer request arrives meanwhile. */
    suspend fun writeAndRead(
        attribute: Attribute, bytes: ByteArray, label: String, key: String? = null,
    ): ByteArray {
        val payload = bytes.copyOf()
        return lane.execute(label, key = key) {
            link.write(attribute, payload)
            link.read(attribute)
        }
    }

    override fun close() {
        lane.close()
        lifetime.cancel()
    }
}
