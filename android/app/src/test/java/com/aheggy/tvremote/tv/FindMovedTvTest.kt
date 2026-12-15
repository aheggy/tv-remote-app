package com.aheggy.tvremote.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Checks findMovedTv with made-up TVs (placeholder IPs and IDs).
class FindMovedTvTest {

    private val saved = SavedTv(
        name = "Living room",
        ipAddress = "192.168.1.50",       // the old IP
        uniqueId = "lg-living-room",
        pairingKey = "secret",
        lastUsedAt = 0,
        brand = TvBrand.LG,
    )

    @Test
    fun findsOurTvAtItsNewIp() {
        val moved = FoundTv("192.168.1.77", "lg-living-room", TvBrand.LG)
        val other = FoundTv("192.168.1.60", "lg-bedroom", TvBrand.LG)
        assertEquals(moved, findMovedTv(saved, listOf(other, moved)))
    }

    @Test
    fun ignoresOtherTvs() {
        val other = FoundTv("192.168.1.60", "lg-bedroom", TvBrand.LG)
        assertNull(findMovedTv(saved, listOf(other)))
    }

    @Test
    fun sameIpIsNotNewSoNothingToTry() {
        val sameIp = FoundTv("192.168.1.50", "lg-living-room", TvBrand.LG)
        assertNull(findMovedTv(saved, listOf(sameIp)))
    }

    @Test
    fun savedTvWithoutIdCannotBeMatched() {
        // TVs added by typing the IP before discovery existed have no unique ID.
        val noId = saved.copy(uniqueId = "")
        val blankFound = FoundTv("192.168.1.77", "", TvBrand.LG)
        assertNull(findMovedTv(noId, listOf(blankFound)))
    }

    @Test
    fun sameIdButOtherBrandIsNotOurs() {
        val samsung = FoundTv("192.168.1.77", "lg-living-room", TvBrand.SAMSUNG)
        assertNull(findMovedTv(saved, listOf(samsung)))
    }

    @Test
    fun emptyScanFindsNothing() {
        assertNull(findMovedTv(saved, emptyList()))
    }
}
