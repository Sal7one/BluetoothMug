package dev.sal7one.still

import dev.sal7one.mug.Battery
import dev.sal7one.mug.DrinkState
import org.junit.Assert.*
import org.junit.Test

class MugHistoryTest {
    private var clock = 1_000L
    private var saved = ""
    private var writes = 0
    private fun load() = MugHistory(saved, { saved = it; writes++ }, { clock++ })
    private val live = DrinkState("Ember", canLight = true, battery = Battery(72, false))

    @Test fun savesOnlyLiveReadingsAfterSuccessfulSetup() {
        val history = load()
        history.connected("a", "Cup", live.copy(deviceName = null))
        history.connected("b", "Cup", live.copy(battery = null))
        history.connected("c", "Cup", live.copy(syncing = true))
        history.record("unknown", live)
        assertTrue(history.devices.isEmpty())
        assertEquals(0, writes)
    }

    @Test fun duplicateLabelsStayDistinctAndAliasesSurviveReconnection() {
        val history = load()
        history.connected("a", "Cup", live)
        history.connected("b", "Cup", live.copy(current = 5300))
        assertEquals(listOf("Cup 2", "Cup"), history.devices.map { it.name })
        history.rename("a", "  صَباح ☕  ")
        history.rename("a", "   ")
        val restored = load()
        restored.connected("a", "Other label", live.copy(current = 5450))
        assertEquals(listOf("a", "b"), restored.devices.map { it.id })
        assertEquals("صَباح ☕", restored.devices.first().name)
        assertEquals(1_002L, restored.devices.first().lastConnected)
        assertEquals(listOf(5450, 5400), restored.devices.first().readings.map { it.current })
        assertEquals(5300, restored.devices.last().readings.single().current)
        assertEquals(restored.devices, load().devices)
    }

    @Test fun ignoresDemoPendingChangesAndSensorNoiseButKeepsConfirmedEdits() {
        val history = load()
        history.connected("a", "Mug", live)
        history.record("a", live)
        history.record("a", live.copy(deviceName = null, current = 5000))
        history.record("a", live.copy(syncing = true, target = 6100))
        history.record("a", live.copy(current = 5409))
        assertEquals(1, writes)
        history.record("a", live.copy(target = 6100))
        history.record("a", live.copy(heating = false))
        history.record("a", live.copy(heating = false, battery = Battery(71, false)))
        val readings = load().devices.single().readings
        assertEquals(listOf(0, 0, 6100, 5700), readings.map { it.target })
        assertEquals(71, readings.first().battery)
        assertEquals(readings.sortedByDescending { it.time }, readings)
    }

    @Test fun clearAndForgetRemainIsolatedEvenWithLateEvents() {
        val history = load()
        history.connected("a", "Cup", live)
        history.connected("b", "Desk", live)
        history.clearReadings("a")
        assertTrue(load().devices.last().readings.isEmpty())
        assertEquals(1, load().devices.first().readings.size)
        history.forget("a")
        history.record("a", live.copy(current = 5000))
        history.rename("a", "Late")
        assertEquals("b", load().devices.single().id)
        history.forget("b")
        assertTrue(load().devices.isEmpty())
        assertTrue(saved.isEmpty())
    }

    @Test fun historyIsBoundedByDeviceAndReadingCount() {
        val history = load()
        repeat(13) { history.connected("mug-$it", "A name longer than twenty-four characters", live) }
        repeat(125) { history.record("mug-12", live.copy(current = 4000 + 10 * it)) }
        val devices = load().devices
        assertEquals(12, devices.size)
        assertFalse(devices.any { it.id == "mug-0" })
        assertEquals(12, devices.distinctBy { it.name }.size)
        assertTrue(devices.all { it.name.length <= 24 })
        val readings = devices.first().readings
        assertEquals(120, readings.size)
        assertEquals(5240, readings.first().current)
        assertEquals(4050, readings.last().current)
    }

    @Test fun malformedAndDuplicateRecordsCannotHideOtherDevices() {
        val history = load()
        history.connected("a", "Cup", live)
        history.connected("b", "Other", live)
        val (a, b) = saved.lines()
        saved = "not base64\nAA==\n$a\n$a\n${"A".repeat(5000)}\n$b"
        assertEquals(history.devices, load().devices)
    }
}
