package dev.sal7one.pipeline

import kotlinx.coroutines.*
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

enum class Priority { Interactive, Background }
enum class Outcome { Completed, Failed, Replaced, Cancelled, TimedOut }

data class Record(val label: String, val outcome: Outcome, val elapsed: Duration)
data class Snapshot(
    val active: String? = null,
    val waiting: Int = 0,
    val closed: Boolean = false,
    val recent: List<Record> = emptyList(),
)

class Superseded : CancellationException("Replaced by a newer request")
class PipelineFull : Exception("No room for another request")
class PipelineClosed(cause: Throwable? = null) : Exception("Session ended", cause)
class OperationTimeout(label: String) : Exception("No response for $label")

/**
 * A single execution lane for one connection. Create a fresh lane on reconnect.
 * All blocks run in the owner's scope. They must suspend cooperatively until the
 * transport acknowledges the operation. Recursive execution on this lane fails immediately.
 */
class Pipeline(
    owner: CoroutineScope,
    private val capacity: Int = 32,
    private val burstLimit: Int = 3,
    private val timeout: Duration = 5.seconds,
) : AutoCloseable {
    init {
        require(capacity > 0 && burstLimit > 0 && timeout.isPositive())
    }

    private class Request<T>(
        val label: String,
        val priority: Priority,
        val key: String?,
        val caller: Job?,
        val work: suspend () -> T,
    ) {
        val result = CompletableDeferred<T>()
        suspend fun perform(limit: Duration): () -> Unit {
            // Box nullable successes so only our deadline is interpreted as a timeout.
            val value = withTimeoutOrNull(limit) { Result.success(work()) }
                ?: throw OperationTimeout(label)
            return { result.complete(value.getOrThrow()) }
        }
    }

    private val lock = SynchronizedObject()
    private val pending = mutableListOf<Request<*>>()
    private val signal = Channel<Unit>(Channel.CONFLATED)
    private val state = MutableStateFlow(Snapshot())
    val snapshot: StateFlow<Snapshot> = state.asStateFlow()
    private var burst = 0
    private var terminal: PipelineClosed? = null

    // The marker survives child scopes and dispatcher changes inside the operation.
    private class Worker(val lane: Pipeline) : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<Worker>
    }

    private val worker = owner.launch(Worker(this)) {
        for (notice in signal) {
            while (isActive) {
                val next = take() ?: break
                runOne(next)
            }
        }
    }.also { it.invokeOnCompletion { cause -> terminate(cause) } }

    /**
     * FIFO within each priority, with a bounded interactive burst. A non-null
     * key replaces only waiting work. Cancelling a caller removes waiting work,
     * but an operation already dispatched keeps its slot until acknowledged.
     */
    suspend fun <T> execute(
        label: String,
        priority: Priority = Priority.Interactive,
        key: String? = null,
        block: suspend () -> T,
    ): T {
        val caller = currentCoroutineContext()
        check(caller[Worker]?.lane !== this) { "An operation cannot await its own pipeline" }
        val task = Request(label, priority, key, caller[Job], block)
        val replaced = synchronized(lock) {
            if (pending.size >= capacity) removeCancelled()
            caller.ensureActive()
            if (terminal != null || !worker.isActive) throw PipelineClosed(terminal?.cause)
            val old = if (key == null) null else pending.firstOrNull { it.key == key }
            if (old != null) pending.remove(old)
            if (pending.size >= capacity) throw PipelineFull()
            pending.add(task)
            if (old != null) record(Record(old.label, Outcome.Replaced, Duration.ZERO))
            else state.value = state.value.copy(waiting = pending.size)
            old
        }
        replaced?.result?.completeExceptionally(Superseded())
        signal.trySend(Unit)
        try {
            return task.result.await()
        } finally {
            synchronized(lock) {
                if (pending.remove(task)) record(Record(label, Outcome.Cancelled, Duration.ZERO))
            }
        }
    }

    // Called under lock, both at admission and dispatch.
    private fun removeCancelled() {
        // A cancelled caller's finally may still be waiting on another dispatcher.
        val cancelled = pending.filter { it.caller?.isCancelled == true }
        for (task in cancelled) {
            pending.remove(task)
            record(Record(task.label, Outcome.Cancelled, Duration.ZERO))
        }
    }

    private fun take(): Request<*>? = synchronized(lock) {
        removeCancelled()
        if (pending.isEmpty() || terminal != null) {
            burst = 0
            return null
        }
        val preferred = if (burst < burstLimit) Priority.Interactive else Priority.Background
        val index = pending.indexOfFirst { it.priority == preferred }.coerceAtLeast(0)
        val task = pending.removeAt(index)
        burst = if (task.priority == Priority.Background) 0 else (burst + 1).coerceAtMost(burstLimit)
        state.value = state.value.copy(active = task.label, waiting = pending.size)
        task
    }

    private suspend fun runOne(task: Request<*>) {
        val start = TimeSource.Monotonic.markNow()
        var outcome = Outcome.Completed
        fun finish() = synchronized(lock) {
            record(Record(task.label, outcome, start.elapsedNow()), active = null)
        }
        val complete = try {
            currentCoroutineContext().ensureActive()
            task.perform(timeout)
        } catch (error: Throwable) {
            // A transport may have its own shorter acknowledgement deadline.
            val failure = if (error is TimeoutCancellationException) OperationTimeout(task.label) else error
            outcome = when (failure) {
                is OperationTimeout -> Outcome.TimedOut
                is CancellationException -> Outcome.Cancelled
                else -> Outcome.Failed
            }
            // A missing or cancelled acknowledgement leaves the link ambiguous.
            if (outcome != Outcome.Failed || failure !is Exception) terminate(failure)
            finish()
            task.result.completeExceptionally(
                if (failure is CancellationException) PipelineClosed(failure) else failure
            )
            if (error !is Exception) throw error
            return
        }
        finish()
        complete()
    }

    private fun record(event: Record, active: String? = state.value.active) {
        state.value = state.value.copy(
            active = active,
            waiting = pending.size,
            recent = listOf(event) + state.value.recent.take(19),
        )
    }

    private fun terminate(cause: Throwable?) {
        val abandoned = synchronized(lock) {
            if (terminal != null) return
            terminal = PipelineClosed(cause)
            val tasks = pending.toList()
            pending.clear()
            state.value = state.value.copy(closed = true, waiting = 0)
            tasks
        }
        signal.close()
        abandoned.forEach { it.result.completeExceptionally(PipelineClosed(cause)) }
    }

    override fun close() {
        terminate(null)
        worker.cancel()
    }
}
