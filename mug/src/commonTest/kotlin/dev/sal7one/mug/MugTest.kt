package dev.sal7one.mug

import dev.sal7one.ble.BleSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.*
import kotlin.test.*

class MugTest {
    @Test fun codec() {
        assertContentEquals(byteArrayOf(0x44, 0x16), Temperature.encode(5700))
        for (value in Temperature.range) assertEquals(value, Temperature.decode(Temperature.encode(value)))
        assertEquals(0, Temperature.decode(Temperature.encode(0)))
        assertEquals(131.9, Temperature.display(5550, true), 0.001)
        assertFailsWith<IllegalArgumentException> { Temperature.encode(6251) }
        assertFailsWith<IllegalArgumentException> { Temperature.decode(byteArrayOf(1)) }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun simulatedSession() = runTest {
        val device = DemoLink(testScheduler.timeSource)
        val mug = Mug(BleSession(backgroundScope, device))
        assertEquals(84, mug.battery().percent)
        mug.setTarget(6100)
        delay(65000)
        assertEquals(6100, mug.temperature())
        mug.setTarget(0)
        delay(10000)
        assertTrue(mug.temperature() < 6100)
        mug.setLight(0xff8102)
        assertContentEquals(byteArrayOf(-1, -127, 2, -1), device.read(Field.Led.attribute))
    }
}
