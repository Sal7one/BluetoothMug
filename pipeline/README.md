# Pipeline

A Kotlin Multiplatform queue for operations that must run one at a time. Use one [Pipeline](src/commonMain/kotlin/dev/sal7one/pipeline/Pipeline.kt) per independently scheduled resource. Bluetooth clients can use [BleSession](../ble/) directly. It already owns a pipeline.

```kotlin
import dev.sal7one.pipeline.Pipeline
import dev.sal7one.pipeline.Priority
import kotlinx.coroutines.CoroutineScope

class Lamp(owner: CoroutineScope) : AutoCloseable {
    private val lane = Pipeline(owner)

    suspend fun brightness(read: suspend () -> Int): Int =
        lane.execute("Read brightness", Priority.Background) { read() }

    suspend fun setBrightness(value: Int, writeAndAwaitAck: suspend (Int) -> Unit) =
        lane.execute("Set brightness", key = "brightness") { writeAndAwaitAck(value) }

    override fun close() = lane.close()
}
```

The worker runs in the owner's scope. Suspend until the operation settles. Returning as soon as the platform accepts a request allows the next operation to start too early. Avoid blocking calls and recursive submission to the same lane.

## Scheduling and cancellation

- Each priority runs in arrival order. A waiting background request gets a turn after at most three consecutive interactive requests by default.
- The default limit is 32 **waiting** requests. A full lane throws `PipelineFull`. Replacing a matching waiting request still works at capacity.
- A key is unique across the lane. A newer request replaces the waiting request with that key and moves to the back of its priority. The replaced caller receives `Superseded`, a cancellation exception. Use keys for absolute settings. Leave increments and ordered commands unkeyed.
- Cancelling a queued caller withdraws the work. Cancelling a caller after dispatch stops its wait while the worker keeps the slot until completion or timeout.
- An ordinary operation exception goes to that caller. Cancellation **inside the worker's operation** closes the lane. When the default five-second execution deadline expires, the active caller receives `OperationTimeout` and remaining callers receive `PipelineClosed`. The device may already have applied the command. Reconnect and read its state before deciding whether to retry.

Call `close()` or cancel the owner when finished. Create a fresh pipeline on reconnect. Observe `snapshot` for current activity, waiting count, closure and the latest 20 outcomes. Execution times exclude waiting. StateFlow can skip intermediate changes, so keep a separate audit log if required.

Run `./gradlew :pipeline:jvmTest` from the repository root.
