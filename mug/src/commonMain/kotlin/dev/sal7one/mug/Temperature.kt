package dev.sal7one.mug

/** All temperatures are integer hundredths of a degree Celsius. Zero turns heat off. */
object Temperature {
    val range = 4900..6250

    private fun checkedTarget(value: Int): Int {
        require(value == 0 || value in range) { "Target must be off or between 49 and 62.5 °C" }
        return value
    }

    fun encode(target: Int): ByteArray {
        checkedTarget(target)
        return byteArrayOf(target.toByte(), (target ushr 8).toByte())
    }

    /** Measured temperatures can fall outside the writable range. */
    fun decode(bytes: ByteArray): Int {
        require(bytes.size == 2) { "Expected a two-byte temperature" }
        return bytes[0].unsigned() or (bytes[1].unsigned() shl 8)
    }

    internal fun decodeTarget(bytes: ByteArray): Int = checkedTarget(decode(bytes))

    fun display(celsius: Int, fahrenheit: Boolean): Double =
        if (fahrenheit) celsius * 0.018 + 32 else celsius / 100.0
}
