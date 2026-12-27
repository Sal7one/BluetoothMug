package dev.sal7one.mug

import dev.sal7one.ble.Access
import dev.sal7one.ble.BleSession
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

class Mug(private val session: BleSession) : AutoCloseable {
    // Select once per session, after discovery. Keep every operation on that service.
    private val service = EMBER_SERVICES.firstOrNull {
        session.supports(Field.Current.attribute.copy(service = it), Access.Read) &&
            session.supports(Field.Target.attribute.copy(service = it), Access.Read)
    } ?: EMBER_SERVICE
    private val Field.path get() = attribute.copy(service = service)

    val queue = session.snapshot
    val updates = session.notifications.filter {
        it.source.service == service && it.source.characteristic == Field.Push.path.characteristic
    }.map { changes(it.value) }

    fun readable(field: Field) = session.supports(field.path, Access.Read)
    /** The profile verifies each change by reading the same attribute back. */
    fun writable(field: Field) = readable(field) && session.supports(field.path, Access.Write)

    suspend fun subscribe(): Boolean {
        if (!session.supports(Field.Push.path, Access.Notify)) return false
        session.subscribe(Field.Push.path)
        return true
    }

    suspend fun temperature() = Temperature.decode(session.read(Field.Current.path, "Read temperature"))
    suspend fun target() = Temperature.decodeTarget(session.read(Field.Target.path, "Read target"))
    suspend fun battery() = batteryValue(session.read(Field.Battery.path, "Read battery"))
    suspend fun light() = rgb(session.read(Field.Led.path, "Read light"))
    suspend fun liquid() = Liquid.fromBytes(session.read(Field.Liquid.path, "Read drink state"))

    /** Raw device units. No conversion to ounces or percentage is assumed. */
    suspend fun liquidLevel() = levelValue(session.read(Field.Level.path, "Read liquid level"))

    /** Returns the confirmed set point, which can differ from the request. */
    suspend fun setTarget(target: Int): Int {
        val data = Temperature.encode(target)
        check(writable(Field.Target)) { "Mug does not support verifiable temperature changes" }
        val label = if (target == 0) "Heat off" else "Target ${target / 100.0}°C"
        return Temperature.decodeTarget(session.writeAndRead(Field.Target.path, data, label, "target"))
    }

    /** RGB packed as 0xRRGGBB. The fourth byte sets full brightness. */
    suspend fun setLight(color: Int): Int {
        require(color in 0..0xffffff) { "Expected a 24-bit RGB color" }
        check(writable(Field.Led)) { "Mug does not support verifiable light changes" }
        val bytes = byteArrayOf((color shr 16).toByte(), (color shr 8).toByte(), color.toByte(), -1)
        return rgb(session.writeAndRead(Field.Led.path, bytes, "Write LED", "led"))
    }

    override fun close() = session.close()
}
