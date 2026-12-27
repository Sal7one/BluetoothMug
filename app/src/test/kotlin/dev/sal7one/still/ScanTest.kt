package dev.sal7one.still

import dev.sal7one.ble.android.Peer
import dev.sal7one.mug.*
import org.junit.Assert.*
import org.junit.Test

class ScanTest {
    @Test fun scanFiltersNamesButAcceptsAllKnownServicesAndManufacturer() {
        val peer = Peer("test", "September", -60, emptySet(), emptyMap(), false)
        assertNull(peer.asNearbyMug())
        assertNotNull(peer.copy(name = "EmberMug").asNearbyMug())
        for (service in EMBER_SERVICES) {
            assertNotNull(peer.copy(name = null, services = setOf(service)).asNearbyMug())
        }
        val known = peer.copy(name = null, manufacturerData = mapOf(EMBER_MANUFACTURER to byteArrayOf(0, 2)))
        assertEquals("Ember Mug 2 · 10 oz", known.asNearbyMug()?.label)
    }
}
