package dev.sal7one.mug

import dev.sal7one.ble.Attribute

const val EMBER_SERVICE = "fc543622-236c-4c94-8fa9-944a3e5353fa"
// Some Travel Mug generations expose the same attributes under another service.
val EMBER_SERVICES: Set<String> = setOf(
    EMBER_SERVICE,
    "fc543621-236c-4c94-8fa9-944a3e5353fa",
    "fc5421a1-236c-4c94-8fa9-944a3e5353fa",
)
const val EMBER_MANUFACTURER = 0x03c1

enum class Field(id: Int) {
    Current(0x02), Target(0x03), Level(0x05), Battery(0x07), Liquid(0x08), Push(0x12), Led(0x14);

    val attribute = Attribute(EMBER_SERVICE, "fc54${id.toString(16).padStart(4, '0')}-236c-4c94-8fa9-944a3e5353fa")
}

/** Manufacturer payload after the two-byte company identifier. */
fun modelName(data: ByteArray?): String? {
    if (data == null || data.size < 2) return null
    val id = data[0].unsigned()
    val generation = data[1].unsigned()
    if (generation in 1..2) {
        val ounces = when (id) {
            0 -> 10
            1 -> 14
            else -> return null
        }
        return "Ember Mug $generation · $ounces oz"
    }
    return when (id) {
        0x80 -> "Ember Cup"
        0x81 -> "Ember Tumbler"
        0x83 -> "Ember Travel Mug"
        else -> null
    }
}

fun changes(bytes: ByteArray): Set<Field> = buildSet {
    for (id in bytes) when (id.unsigned()) {
        1, 2, 3, 9 -> add(Field.Battery)
        4 -> add(Field.Target)
        5 -> add(Field.Current)
        6 -> Unit // Authentication event, no telemetry change.
        7 -> add(Field.Level)
        8 -> { add(Field.Liquid); add(Field.Level) }
        else -> { add(Field.Current); add(Field.Liquid) }
    }
}

enum class Liquid(private val code: Int) {
    Standby(0), Empty(1), Filling(2), Cold(3), Cooling(4), Heating(5), Ready(6), Warm(7), Stable(8), Unknown(9);

    companion object {
        internal fun fromBytes(bytes: ByteArray): Liquid {
            require(bytes.isNotEmpty()) { "Missing drink state" }
            return entries.firstOrNull { it.code == bytes[0].unsigned() } ?: Unknown
        }
    }
}

/** The optional temperature belongs to the battery, never to the drink. */
data class Battery(val percent: Int, val charging: Boolean, val centiCelsius: Int? = null)

internal fun Byte.unsigned() = toInt() and 0xff

/** Some firmware appends unrelated bytes to the raw little-endian level. */
internal fun levelValue(bytes: ByteArray): Int {
    require(bytes.isNotEmpty()) { "Missing liquid level" }
    val high = bytes.getOrNull(1)?.unsigned() ?: 0
    return bytes[0].unsigned() or (high shl 8)
}

internal fun batteryValue(bytes: ByteArray): Battery {
    require(bytes.size >= 2 && bytes[0].unsigned() <= 100) { "Invalid battery response" }
    val cell = if (bytes.size < 4) null else
        Temperature.decode(bytes.copyOfRange(2, 4)).takeIf { it in 1..9999 }
    return Battery(bytes[0].unsigned(), bytes[1].unsigned() == 1, cell)
}

internal fun rgb(bytes: ByteArray): Int {
    require(bytes.size >= 3) { "Invalid light response" }
    return (bytes[0].unsigned() shl 16) or (bytes[1].unsigned() shl 8) or bytes[2].unsigned()
}
