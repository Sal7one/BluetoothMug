package dev.sal7one.mug

import dev.sal7one.ble.BleSession
import dev.sal7one.pipeline.Superseded
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Temperatures are hundredths of a degree Celsius. When heat is off, target is the resume value. */
data class DrinkState(
    val deviceName: String?,
    val canLight: Boolean,
    val current: Int = 5400,
    val target: Int = 5700,
    val heating: Boolean = true,
    val battery: Battery? = null,
    val led: Int = 0xff9249,
    val liquid: Liquid = Liquid.Unknown,
    val error: String? = null,
    val syncing: Boolean = false,
) {
    val demo get() = deviceName == null
}

/**
 * Controls one drink. Call from a single UI dispatcher, including the supplied scope and observe().
 * Collect state anywhere. Close on device switch. Pending edits never transfer to a new session.
 */
class DrinkSession private constructor(
    private val scope: CoroutineScope,
    private val mug: Mug,
    deviceName: String?,
) : AutoCloseable {
    companion object {
        fun demo(scope: CoroutineScope) =
            DrinkSession(scope, Mug(BleSession(scope, DemoLink())), null)

        /** Takes ownership of a discovered session. No device settings are written on open. */
        suspend fun open(scope: CoroutineScope, ble: BleSession, deviceName: String): DrinkSession {
            try {
                val drink = DrinkSession(scope, Mug(ble), deviceName)
                drink.initialize()
                currentCoroutineContext().ensureActive()
                scope.ensureActive()
                check(!ble.snapshot.value.closed) { "The mug disconnected during setup" }
                return drink
            } catch (failure: Throwable) {
                ble.close()
                throw failure
            }
        }
    }

    private val mutable = MutableStateFlow(DrinkState(deviceName, mug.writable(Field.Led)))
    val state = mutable.asStateFlow()
    val queue = mug.queue
    val demo get() = state.value.demo

    private val hasLiquid = mug.readable(Field.Liquid)
    private var push = false
    private var confirmed = state.value.target
    private var lastEnabled = confirmed
    private var confirmedLight = state.value.led
    private var targetEdit: Job? = null
    private var lightEdit: Job? = null

    private suspend fun initialize() {
        check(mug.readable(Field.Current) && mug.writable(Field.Target) && mug.readable(Field.Battery)) {
            "This device doesn't expose the expected Ember controls."
        }
        attempt { push = mug.subscribe() }
        val current = mug.temperature()
        acceptTarget(mug.target())
        val battery = mug.battery()
        mutable.update { it.copy(current = current, battery = battery) }
        refresh(Field.Led)
        refresh(Field.Liquid)
    }

    /** Run one observer while visible. On resume, refresh even if pushes were missed. */
    suspend fun observe() = coroutineScope {
        launch {
            queue.first { it.closed }
            this@coroutineScope.cancel()
        }
        if (push) launch {
            mug.updates.collect { fields -> fields.forEach { refresh(it) } }
        }
        var tick = 0
        while (isActive) {
            refresh(Field.Current)
            if (tick++ % 4 == 0) {
                refresh(Field.Battery)
                if (!demo) {
                    refresh(Field.Target)
                    refresh(Field.Liquid)
                    refresh(Field.Led)
                }
            }
            delay(when { demo -> 1300L; push -> 12_000L; else -> 3500L })
        }
    }

    private suspend fun refresh(field: Field) = attempt {
        when (field) {
            Field.Current -> mug.temperature().let { value -> mutable.update { it.copy(current = value) } }
            Field.Battery -> mug.battery().let { value -> mutable.update { it.copy(battery = value) } }
            Field.Liquid -> if (hasLiquid) {
                val value = mug.liquid()
                mutable.update { it.copy(liquid = value) }
            }
            // A slow read issued before an edit cannot replace newer user input.
            Field.Target -> if (targetEdit?.isActive != true) {
                val previous = targetEdit
                val read = mug.target()
                if (targetEdit === previous) acceptTarget(read)
            }
            Field.Led -> if (state.value.canLight && lightEdit?.isActive != true) {
                val previous = lightEdit
                val read = mug.light()
                if (lightEdit === previous) acceptLight(read)
            }
            Field.Level, Field.Push -> Unit
        }
    }

    private suspend fun attempt(block: suspend () -> Unit): Boolean {
        return try {
            block()
            true
        } catch (_: Superseded) {
            false
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            mutable.update { it.copy(error = failure.message ?: "Couldn't update mug") }
            false
        }
    }

    private fun acceptTarget(value: Int) {
        confirmed = value
        if (value != 0) lastEnabled = value
        mutable.update { it.copy(target = lastEnabled, heating = value != 0) }
    }

    fun changeTarget(value: Int) {
        if (queue.value.closed) return
        require(value == 0 || value in Temperature.range)
        targetEdit?.cancel()
        mutable.update { it.copy(error = null, heating = value != 0,
            target = if (value == 0) lastEnabled else value, syncing = true) }
        targetEdit = scope.launch {
            if (!demo && value != 0) delay(260)
            val verified = attempt {
                val actual = mug.setTarget(value)
                acceptTarget(actual)
                if (actual != value) mutable.update { it.copy(error = "Mug reported a different target") }
            }
            // A write may have reached the mug even when readback failed. Never resend it.
            if (!verified) {
                acceptTarget(confirmed)
                if (!queue.value.closed) attempt { acceptTarget(mug.target()) }
            }
            mutable.update { it.copy(syncing = false) }
        }
    }

    private fun acceptLight(value: Int) {
        confirmedLight = value
        mutable.update { it.copy(led = value) }
    }

    fun changeLight(value: Int) {
        if (!state.value.canLight || queue.value.closed) return
        require(value in 0..0xffffff)
        lightEdit?.cancel()
        mutable.update { it.copy(error = null, led = value) }
        lightEdit = scope.launch {
            val verified = attempt {
                val actual = mug.setLight(value)
                acceptLight(actual)
                if (actual != value) mutable.update { it.copy(error = "Mug reported a different light color") }
            }
            if (!verified) {
                acceptLight(confirmedLight)
                if (!queue.value.closed) attempt { acceptLight(mug.light()) }
            }
        }
    }

    fun burst() {
        if (!demo || queue.value.closed) return
        scope.launch { refresh(Field.Battery) }
        repeat(5) { scope.launch { attempt { mug.setLight(state.value.led) } } }
        scope.launch { refresh(Field.Current) }
    }

    fun dismissError() = mutable.update { it.copy(error = null) }

    override fun close() {
        targetEdit?.cancel()
        lightEdit?.cancel()
        mutable.update { it.copy(syncing = false) }
        mug.close()
    }
}
