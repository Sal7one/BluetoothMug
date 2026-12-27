package dev.sal7one.mug

import dev.sal7one.ble.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class DrinkSessionTest {
    private class TestLink(private val device: DemoLink = DemoLink()) : BleLink by device {
        val writes = mutableListOf<Attribute>()
        var failRead: Attribute? = null
        var rejectWrites = false

        override suspend fun read(attribute: Attribute): ByteArray {
            if (failRead == attribute) {
                failRead = null
                error("Readback failed")
            }
            return device.read(attribute)
        }

        override suspend fun write(attribute: Attribute, value: ByteArray) {
            writes += attribute
            check(!rejectWrites) { "Write rejected" }
            device.write(attribute, value)
        }
    }

    private suspend fun TestScope.live(link: BleLink) =
        DrinkSession.open(backgroundScope, BleSession(backgroundScope, link), "Test mug")

    @Test fun openingAndDiagnosticsNeverWriteToRealTransport() = runTest {
        val link = TestLink()
        val drink = live(link)
        drink.burst()
        advanceTimeBy(3_000)
        assertTrue(link.writes.isEmpty())
        assertEquals(84, drink.state.value.battery?.percent)
        assertEquals(5700, drink.state.value.target)
        assertEquals(0xff9249, drink.state.value.led)
    }

    @Test fun debouncesEditsAndRestoresLastVerifiedTargetAfterHeatOff() = runTest {
        val link = TestLink()
        val drink = live(link)
        drink.changeTarget(5300)
        advanceTimeBy(120)
        drink.changeTarget(6100)
        advanceTimeBy(200)
        assertTrue(link.writes.isEmpty())
        assertTrue(drink.state.value.syncing)
        advanceTimeBy(800)
        assertEquals(listOf(Field.Target.attribute), link.writes.toList())
        assertFalse(drink.state.value.syncing)
        drink.changeTarget(0)
        advanceTimeBy(600)
        assertFalse(drink.state.value.heating)
        assertEquals(6100, drink.state.value.target)
    }

    @Test fun lostAcknowledgementReconcilesWithoutRepeatingWrite() = runTest {
        val link = TestLink()
        val drink = live(link)
        link.failRead = Field.Target.attribute
        drink.changeTarget(6000)
        advanceTimeBy(1_000)
        assertEquals("Readback failed", drink.state.value.error)
        assertFalse(drink.state.value.syncing)
        assertEquals(6000, drink.state.value.target)
        assertEquals(listOf(Field.Target.attribute), link.writes.toList())
    }

    @Test fun rejectedTargetDoesNotRollBackAnIndependentLightEdit() = runTest {
        val link = TestLink()
        val drink = live(link)
        drink.changeLight(0x28507f)
        advanceTimeBy(500)
        link.rejectWrites = true
        drink.changeTarget(5800)
        advanceTimeBy(1_000)
        assertEquals(5700, drink.state.value.target)
        assertEquals(0x28507f, drink.state.value.led)
        assertEquals("Write rejected", drink.state.value.error)
    }

    @Test fun disconnectCancelsObservationAndQueuedEdits() = runTest {
        val link = TestLink()
        val drink = live(link)
        val observation = launch { drink.observe() }
        drink.changeTarget(5800)
        advanceTimeBy(100)
        drink.close()
        drink.changeLight(0xff0000)
        advanceTimeBy(1_000)
        assertTrue(observation.isCompleted)
        assertFalse(drink.state.value.syncing)
        assertTrue(link.writes.isEmpty())
    }

    @Test fun failedInitialReadReleasesTheOwnedLinkWithoutWriting() = runTest {
        val link = TestLink().apply { failRead = Field.Target.attribute }
        assertFailsWith<IllegalStateException> { live(link) }
        runCurrent()
        assertTrue(link.disconnected.value)
        assertTrue(link.writes.isEmpty())
    }

    @Test fun pendingDemoEditsCannotCarryIntoANewSession() = runTest {
        val preview = DrinkSession.demo(backgroundScope)
        preview.changeTarget(6050)
        preview.close()
        val link = TestLink()
        val live = live(link)
        advanceTimeBy(1_000)
        assertFalse(live.state.value.demo)
        assertEquals(5700, live.state.value.target)
        assertTrue(link.writes.isEmpty())
    }
}
