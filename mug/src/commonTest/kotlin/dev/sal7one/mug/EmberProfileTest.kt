package dev.sal7one.mug

import kotlin.test.*

class EmberProfileTest {
    @Test fun wireAddressesUseHexIds() {
        val suffix = "-236c-4c94-8fa9-944a3e5353fa"
        assertEquals(0x03c1, EMBER_MANUFACTURER)
        val expected = mapOf(
            Field.Current to "fc540002", Field.Target to "fc540003", Field.Level to "fc540005",
            Field.Battery to "fc540007", Field.Liquid to "fc540008", Field.Push to "fc540012",
            Field.Led to "fc540014",
        )
        assertEquals(Field.entries.toSet(), expected.keys)
        for ((field, prefix) in expected) {
            assertEquals("fc543622$suffix", field.attribute.service)
            assertEquals(prefix + suffix, field.attribute.characteristic)
        }
    }

    @Test fun identifiesOnlyRecognizedModelAndGenerationPairs() {
        assertEquals("Ember Mug 2 · 10 oz", modelName(byteArrayOf(0, 2, 11)))
        assertEquals("Ember Mug 1 · 14 oz", modelName(byteArrayOf(1, 1)))
        assertEquals("Ember Cup", modelName(byteArrayOf(-128, 0)))
        assertEquals("Ember Tumbler", modelName(byteArrayOf(-127, 0)))
        assertEquals("Ember Travel Mug", modelName(byteArrayOf(-125, 0)))
        assertNull(modelName(null))
        assertNull(modelName(byteArrayOf(1)))
        assertNull(modelName(byteArrayOf(-125, 2)))
        assertNull(modelName(byteArrayOf(0, 3)))
    }

    @Test fun pushEventsRefreshOnlyAffectedFieldsOncePerPacket() {
        assertTrue(changes(byteArrayOf()).isEmpty())
        assertTrue(changes(byteArrayOf(6)).isEmpty())
        assertEquals(setOf(Field.Battery), changes(byteArrayOf(1, 2, 3, 9, 3)))
        assertEquals(setOf(Field.Level), changes(byteArrayOf(7)))
        assertEquals(setOf(Field.Liquid, Field.Level), changes(byteArrayOf(8)))
        assertEquals(setOf(Field.Current, Field.Liquid), changes(byteArrayOf(-1)))
        assertEquals(setOf(Field.Target, Field.Current, Field.Liquid, Field.Level),
            changes(byteArrayOf(4, 5, 8, 5, 6)))
    }

    @Test fun measurementsAndSetPointsHaveDifferentRanges() {
        assertContentEquals(byteArrayOf(36, 19), Temperature.encode(4900))
        assertContentEquals(byteArrayOf(106, 24), Temperature.encode(6250))
        assertEquals(0, Temperature.decodeTarget(byteArrayOf(0, 0)))
        assertEquals(65535, Temperature.decode(byteArrayOf(-1, -1)))
        assertFailsWith<IllegalArgumentException> { Temperature.decodeTarget(byteArrayOf(-1, -1)) }
        assertFailsWith<IllegalArgumentException> { Temperature.encode(4899) }
        assertFailsWith<IllegalArgumentException> { Temperature.encode(-1) }
        assertFailsWith<IllegalArgumentException> { Temperature.decode(byteArrayOf(1, 2, 3)) }
    }

    @Test fun unsignedFieldsAndTrailingData() {
        assertEquals(255, levelValue(byteArrayOf(-1)))
        assertEquals(300, levelValue(byteArrayOf(44, 1, 127, 127)))
        assertEquals(Battery(100, true), batteryValue(byteArrayOf(100, 1, 99)))
        assertEquals(Battery(0, false), batteryValue(byteArrayOf(0, 0)))
        assertEquals(0xff80fe, rgb(byteArrayOf(-1, -128, -2, 20)))
        assertEquals(Liquid.Ready, Liquid.fromBytes(byteArrayOf(6)))
        assertEquals(Liquid.Unknown, Liquid.fromBytes(byteArrayOf(-1)))
    }

    @Test fun malformedPayloadsAreNotSilentlyInterpretedAsTelemetry() {
        assertFailsWith<IllegalArgumentException> { batteryValue(byteArrayOf(44)) }
        assertFailsWith<IllegalArgumentException> { batteryValue(byteArrayOf(101, 0)) }
        assertFailsWith<IllegalArgumentException> { batteryValue(byteArrayOf(-1, 0)) }
        assertFailsWith<IllegalArgumentException> { Liquid.fromBytes(byteArrayOf()) }
        assertFailsWith<IllegalArgumentException> { levelValue(byteArrayOf()) }
        assertFailsWith<IllegalArgumentException> { rgb(byteArrayOf(0, 1)) }
    }
}
