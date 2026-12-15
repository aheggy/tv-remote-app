package com.aheggy.tvremote.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Checks the "is this the same TV?" rule used by the saved TVs list (placeholder IPs and IDs).
class SameTvTest {

    private val livingRoom = SavedTv("Living room", "192.168.1.50", "lg-living-room", "secret", 0, TvBrand.LG)

    @Test
    fun sameIdIsSameTvEvenAtANewIp() {
        assertTrue(livingRoom.isSameTvAs(livingRoom.copy(ipAddress = "192.168.1.77", name = "Renamed")))
    }

    @Test
    fun differentIdIsAnotherTvEvenAtTheSameIp() {
        assertFalse(livingRoom.isSameTvAs(livingRoom.copy(uniqueId = "lg-bedroom")))
    }

    @Test
    fun withoutIdSameBrandAndIpIsSameTv() {
        val noId = livingRoom.copy(uniqueId = "")
        assertTrue(noId.isSameTvAs(livingRoom))
        assertFalse(noId.isSameTvAs(livingRoom.copy(ipAddress = "192.168.1.77")))
    }

    @Test
    fun foundTvAlreadySavedIsRecognised() {
        val saved = listOf(livingRoom)
        assertTrue(FoundTv("192.168.1.77", "lg-living-room", TvBrand.LG).isSaved(saved))   // moved, same ID
        assertFalse(FoundTv("192.168.1.60", "lg-bedroom", TvBrand.LG).isSaved(saved))      // a new TV
    }

    @Test
    fun foundTvMatchesOldSaveWithoutIdByIp() {
        val saved = listOf(livingRoom.copy(uniqueId = ""))
        assertTrue(FoundTv("192.168.1.50", "lg-living-room", TvBrand.LG).isSaved(saved))
    }
}
