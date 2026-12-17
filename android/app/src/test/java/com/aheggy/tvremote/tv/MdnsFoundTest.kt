package com.aheggy.tvremote.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Checks how a Google TV found by mDNS becomes a FoundTv. Names and addresses are placeholders.
class MdnsFoundTest {

    @Test
    fun usesTheBluetoothAddressAsTheUniqueId() {
        val tv = androidTvFromMdns("Living Room TV", "192.168.1.60", "AA:BB:CC:DD:EE:FF")
        assertEquals(FoundTv("192.168.1.60", "AA:BB:CC:DD:EE:FF", TvBrand.GOOGLE_TV, name = "Living Room TV"), tv)
    }

    @Test
    fun withoutBluetoothUsesTheName() {
        assertEquals("Chromecast", androidTvFromMdns("Chromecast", "192.168.1.61", null)?.uniqueId)
    }

    @Test
    fun ignoresAddressesOutsideTheHomeNetwork() {
        assertNull(androidTvFromMdns("TV", "8.8.8.8", "AA:BB:CC:DD:EE:FF"))
    }
}
