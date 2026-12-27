package dev.sal7one.mug

import dev.sal7one.ble.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class MugSessionTest {
    private class Device : BleLink {
        override val disconnected = MutableStateFlow(false)
        override var notifications: Flow<Notification> = emptyFlow()
        val requests = mutableListOf<Pair<Attribute, Access>>()
        val replies = mutableMapOf<Attribute, ByteArray>()
        var unavailable: Access? = null
        var rejectWrite = false
        var payload = byteArrayOf()

        var availableService = EMBER_SERVICE
        override fun supports(attribute: Attribute, access: Access) =
            attribute.service == availableService && access != unavailable

        override suspend fun read(attribute: Attribute): ByteArray {
            requests += attribute to Access.Read
            return replies.getValue(attribute)
        }

        override suspend fun write(attribute: Attribute, value: ByteArray) {
            requests += attribute to Access.Write
            check(!rejectWrite) { "Write rejected" }
            payload = value
        }

        override suspend fun subscribe(attribute: Attribute) {
            requests += attribute to Access.Notify
        }

        override fun close() { disconnected.value = true }
    }

    @Test fun writesReturnTheDeviceResponseRatherThanTheRequestedValue() = runTest {
        val device = Device()
        val mug = Mug(BleSession(backgroundScope, device))
        val target = Field.Target.attribute
        val led = Field.Led.attribute
        device.replies[target] = Temperature.encode(5500)
        device.replies[led] = byteArrayOf(9, 8, 7, -1)
        assertEquals(5500, mug.setTarget(5700))
        assertContentEquals(byteArrayOf(68, 22), device.payload)
        assertEquals(0x090807, mug.setLight(0xff8102))
        assertContentEquals(byteArrayOf(-1, -127, 2, -1), device.payload)
        assertEquals(listOf(target to Access.Write, target to Access.Read,
            led to Access.Write, led to Access.Read), device.requests)
    }

    @Test fun invalidRequestsAndUnsupportedAccessNeverReachTheRadio() = runTest {
        val device = Device()
        val mug = Mug(BleSession(backgroundScope, device))
        assertFailsWith<IllegalArgumentException> { mug.setLight(0x1000000) }
        assertFailsWith<IllegalArgumentException> { mug.setTarget(6251) }
        device.unavailable = Access.Notify
        assertFalse(mug.subscribe())
        device.unavailable = Access.Read
        assertFailsWith<IllegalStateException> { mug.setTarget(5700) }
        device.unavailable = Access.Write
        assertFailsWith<IllegalStateException> { mug.setLight(0x123456) }
        assertTrue(device.requests.isEmpty())
    }

    @Test fun failedWriteSkipsReadbackAndDoesNotReplay() = runTest {
        val device = Device()
        val mug = Mug(BleSession(backgroundScope, device))
        device.rejectWrite = true
        assertFailsWith<IllegalStateException> { mug.setTarget(0) }
        assertEquals(listOf(Field.Target.attribute to Access.Write), device.requests)
        device.replies[Field.Battery.attribute] = byteArrayOf(64, 1)
        assertEquals(Battery(64, true), mug.battery())
        assertEquals(2, device.requests.size)
    }

    @Test fun malformedReadbackDoesNotConfirmAChange() = runTest {
        val device = Device()
        val mug = Mug(BleSession(backgroundScope, device))
        device.replies[Field.Target.attribute] = byteArrayOf(-1, -1)
        assertFailsWith<IllegalArgumentException> { mug.setTarget(5700) }
        device.replies[Field.Level.attribute] = byteArrayOf(44, 1, 12)
        assertEquals(300, mug.liquidLevel())
    }

    @Test fun onlyTheEmberPushCharacteristicTriggersUpdates() = runTest {
        val device = Device()
        val push = Field.Push.attribute
        device.notifications = flowOf(
            Notification(push.copy(service = "another-service"), byteArrayOf(1)),
            Notification(Field.Battery.attribute, byteArrayOf(5)),
            Notification(push.copy(serviceInstance = 1, characteristicInstance = 7), byteArrayOf(4, 8)),
        )
        val mug = Mug(BleSession(backgroundScope, device))
        assertTrue(mug.subscribe())
        assertEquals(listOf(push to Access.Notify), device.requests)
        assertEquals(setOf(Field.Target, Field.Liquid, Field.Level), mug.updates.single())
    }

    @Test fun alternateServicesBindReadsWritesAndNotificationsTogether() = runTest {
        for (service in EMBER_SERVICES) {
            val device = Device().apply { availableService = service }
            val target = Field.Target.attribute.copy(service = service)
            val push = Field.Push.attribute.copy(service = service)
            device.replies[target] = Temperature.encode(5300)
            device.notifications = flowOf(Notification(push, byteArrayOf(5)))
            val mug = Mug(BleSession(backgroundScope, device))
            assertTrue(mug.subscribe())
            assertEquals(5300, mug.setTarget(5300))
            assertEquals(setOf(Field.Current), mug.updates.single())
            assertEquals(listOf(push to Access.Notify, target to Access.Write, target to Access.Read), device.requests)
            mug.close()
        }
    }

    @Test fun batteryTemperatureIsOptionalAndDistinctFromDrinkTemperature() {
        assertEquals(3100, batteryValue(byteArrayOf(79, 0, 28, 12, 0)).centiCelsius)
        assertNull(batteryValue(byteArrayOf(79, 1, 0, 0)).centiCelsius)
        assertNull(batteryValue(byteArrayOf(79, 1, -1, -1)).centiCelsius)
    }
}
