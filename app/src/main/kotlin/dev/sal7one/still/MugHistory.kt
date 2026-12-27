package dev.sal7one.still

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sal7one.mug.DrinkState
import dev.sal7one.mug.Temperature
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.DataOutputStream
import java.util.Base64
import kotlin.math.abs

private const val HISTORY_KEY = "devices.v1"
private const val DEVICE_LIMIT = 12
private const val READING_LIMIT = 120
private const val NAME_LIMIT = 24
private const val ID_LIMIT = 128

/** Time is epoch milliseconds. Temperatures are hundredths of °C, with zero for heat off. */
internal data class MugReading(val time: Long, val current: Int, val target: Int, val battery: Int)

internal data class SavedMug(
    val id: String,
    val name: String,
    val lastConnected: Long,
    val readings: List<MugReading>,
) {
    override fun toString() = "SavedMug(readings=${readings.size})"
}

/** Main-thread owner of the local, most-recently-connected device list. */
internal class MugHistory(
    initial: String?,
    private val persist: (String) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    constructor(context: Context) : this(context.getSharedPreferences("mug_history", Context.MODE_PRIVATE))

    private constructor(prefs: SharedPreferences) : this(
        prefs.all[HISTORY_KEY] as? String,
        { value -> prefs.edit { putString(HISTORY_KEY, value) } },
    )

    var devices by mutableStateOf(
        initial.orEmpty().lineSequence().take(DEVICE_LIMIT).mapNotNull(::decodeMug).distinctBy { it.id }.toList()
    )
        private set

    /** Call after successful initial reads. An advertisement alone never creates a device. */
    fun connected(id: String, label: String, state: DrinkState) {
        if (id.isBlank() || id.length > ID_LIMIT || state.demo || state.syncing || state.battery == null) return
        val time = now()
        val previous = devices.find { it.id == id }
        val others = devices.filterNot { it.id == id }.take(DEVICE_LIMIT - 1)
        val name = previous?.name ?: uniqueName(label, others)
        val device = SavedMug(id, name, time, previous?.readings.orEmpty())
        save(listOf(device.withReading(state, time, first = true)) + others)
    }

    /** Ignore later emissions for a forgotten device and omit unconfirmed targets. */
    fun record(id: String, state: DrinkState) {
        if (state.demo || state.syncing) return
        update(id) { it.withReading(state, now()) }
    }

    fun rename(id: String, name: String) {
        val clean = name.cleanName()
        if (clean.isNotBlank()) update(id) { it.copy(name = clean) }
    }

    fun clearReadings(id: String) = update(id) { it.copy(readings = emptyList()) }

    fun forget(id: String) = save(devices.filterNot { it.id == id })

    private fun update(id: String, change: (SavedMug) -> SavedMug) {
        save(devices.map { if (it.id == id) change(it) else it })
    }

    private fun save(next: List<SavedMug>) {
        if (next == devices) return
        persist(next.joinToString("\n", transform = ::encodeMug))
        devices = next
    }
}

private fun String.cleanName(limit: Int = NAME_LIMIT): String =
    trim().filterNot { it.isISOControl() }.take(limit).dropLastWhile { it.isHighSurrogate() }.trim()

private fun uniqueName(label: String, others: List<SavedMug>): String {
    val base = label.cleanName().ifEmpty { "Ember Mug" }
    var name = base
    var number = 2
    while (others.any { it.name.equals(name, ignoreCase = true) }) {
        val suffix = " ${number++}"
        name = base.cleanName(NAME_LIMIT - suffix.length) + suffix
    }
    return name
}

private fun SavedMug.withReading(state: DrinkState, time: Long, first: Boolean = false): SavedMug {
    val percent = state.battery?.percent ?: return this
    val target = if (state.heating) state.target else 0
    val previous = readings.firstOrNull()
    // Deduplicate polling noise at the app's 0.1 °C precision, but always mark a reconnect.
    if (!first && previous != null && previous.target == target && previous.battery == percent &&
        abs(previous.current - state.current) < 10) return this
    val reading = MugReading(time, state.current, target, percent)
    return copy(readings = listOf(reading) + readings.take(READING_LIMIT - 1))
}

// One bounded record per line. A damaged record can be discarded without losing the other mugs.
private fun encodeMug(mug: SavedMug): String {
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).use { output ->
        output.writeUTF(mug.id)
        output.writeUTF(mug.name)
        output.writeLong(mug.lastConnected)
        output.writeInt(mug.readings.size)
        for (reading in mug.readings) {
            output.writeLong(reading.time)
            output.writeInt(reading.current)
            output.writeInt(reading.target)
            output.writeInt(reading.battery)
        }
    }
    return Base64.getEncoder().encodeToString(bytes.toByteArray())
}

private fun decodeMug(line: String): SavedMug? {
    if (line.isEmpty() || line.length > 4096) return null
    return try {
        DataInputStream(Base64.getDecoder().decode(line).inputStream()).use { input ->
            val id = input.readUTF()
            val name = input.readUTF()
            val connected = input.readLong()
            val count = input.readInt()
            require(id.isNotBlank() && id.length <= ID_LIMIT && name.isNotBlank() && name.length <= NAME_LIMIT)
            require(connected >= 0 && count in 0..READING_LIMIT)
            val readings = List(count) {
                val reading = MugReading(input.readLong(), input.readInt(), input.readInt(), input.readInt())
                require(reading.time >= 0 && reading.current in 0..65535 && reading.battery in 0..100)
                require(reading.target == 0 || reading.target in Temperature.range)
                reading
            }
            require(input.available() == 0)
            SavedMug(id, name, connected, readings)
        }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IOException) {
        null
    }
}
