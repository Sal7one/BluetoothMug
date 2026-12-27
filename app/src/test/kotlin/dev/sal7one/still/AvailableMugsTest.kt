package dev.sal7one.still

import dev.sal7one.ble.android.Peer
import dev.sal7one.mug.EMBER_SERVICE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AvailableMugsTest {
    private fun bond(id: String, name: String? = null) =
        Peer(id, name, 0, emptySet(), emptyMap(), paired = true)

    private fun saved(id: String, name: String) = SavedMug(id, name, 1L, emptyList())

    @Test fun freshScanWinsOverBondAndKeepsTheLocalAlias() {
        val paired = bond("desk", "Ember Mug")
        val scanned = paired.copy(name = null, rssi = -47, services = setOf(EMBER_SERVICE))
        val result = availableMugs(listOf(scanned), listOf(paired), listOf(saved("desk", "Morning")))

        assertSame(scanned, result.single().peer)
        assertEquals("Morning", result.single().label)
    }

    @Test fun sameNameOnDifferentDevicesDoesNotShareAnAliasOrCollapseRows() {
        val desk = bond("desk", "Ember Mug")
        val kitchen = bond("kitchen", "Ember Mug").copy(paired = false, rssi = -56)
        val result = availableMugs(listOf(kitchen), listOf(desk), listOf(saved("desk", "Morning")))

        assertEquals(2, result.size)
        assertEquals(mapOf("desk" to "Morning", "kitchen" to "Ember Mug"),
            result.associate { it.peer.id to it.label })
    }

    @Test fun anonymousBondIsReconnectableOnlyWhileRemembered() {
        val paired = bond("desk")
        val saved = listOf(saved("desk", "Desk"))
        val result = availableMugs(emptyList(), listOf(paired), saved)

        assertSame(paired, result.single().peer)
        assertEquals("Desk", result.single().label)
        assertTrue(availableMugs(emptyList(), listOf(paired), emptyList()).isEmpty())
    }

    @Test fun historyAloneNeverFabricatesAReachablePeer() {
        assertTrue(availableMugs(emptyList(), emptyList(), listOf(saved("absent", "Tea"))).isEmpty())
    }

    @Test fun unrelatedDevicesStayHiddenAndNewServiceOnlyMugsAreDiscoverable() {
        val newMug = bond("nearby").copy(paired = false, rssi = -64, services = setOf(EMBER_SERVICE))
        val scans = listOf(bond("headset", "September").copy(paired = false), newMug)
        val paired = listOf(bond("lamp", "Desk"), bond("unknown"), bond("old", "Ember Travel Mug"))
        val result = availableMugs(scans, paired, listOf(saved("absent", "Desk")))

        assertEquals(setOf("nearby", "old"), result.map { it.peer.id }.toSet())
    }
}
