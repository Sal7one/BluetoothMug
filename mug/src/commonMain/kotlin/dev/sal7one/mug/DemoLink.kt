package dev.sal7one.mug

import dev.sal7one.ble.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.time.TimeSource

/** No radio access. A clock-controlled peripheral for the demo and shared tests. */
class DemoLink(private val clock: TimeSource = TimeSource.Monotonic) : BleLink {
    override val disconnected = MutableStateFlow(false)
    override val notifications = emptyFlow<Notification>()
    private var last = clock.markNow()
    private var current = 5400.0
    private var target = 5700
    private var light = byteArrayOf(-1, -110, 73, -1)

    override fun supports(attribute: Attribute, access: Access) = when (access) {
        Access.Notify -> false
        Access.Write -> attribute == Field.Target.attribute || attribute == Field.Led.attribute
        Access.Read -> attribute == Field.Current.attribute || attribute == Field.Battery.attribute ||
            attribute == Field.Target.attribute || attribute == Field.Led.attribute
    }

    private fun advance() {
        check(!disconnected.value)
        val seconds = last.elapsedNow().inWholeMilliseconds / 1000.0
        last = clock.markNow()
        val destination = if (target == 0) 2200 else target
        current += (destination - current).coerceIn(-9 * seconds, 12 * seconds)
    }

    override suspend fun read(attribute: Attribute): ByteArray {
        delay(120)
        advance()
        return when (attribute) {
            Field.Current.attribute -> current.toInt().let { byteArrayOf(it.toByte(), (it shr 8).toByte()) }
            Field.Target.attribute -> Temperature.encode(target)
            Field.Battery.attribute -> byteArrayOf(84, 0)
            Field.Led.attribute -> light.copyOf()
            else -> error("Unknown demo field")
        }
    }

    override suspend fun write(attribute: Attribute, value: ByteArray) {
        delay(260)
        advance()
        when (attribute) {
            Field.Target.attribute -> target = Temperature.decodeTarget(value)
            Field.Led.attribute -> light = value.copyOf()
            else -> error("Read-only field")
        }
    }

    override suspend fun subscribe(attribute: Attribute) = error("Demo uses polling")
    override fun close() { disconnected.value = true }
}
