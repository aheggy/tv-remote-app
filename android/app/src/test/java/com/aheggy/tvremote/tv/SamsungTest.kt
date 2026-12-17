package com.aheggy.tvremote.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Checks the Samsung address and key names (no TV needed). The IP and token are placeholders.
class SamsungTest {

    @Test
    fun firstConnectHasTheAppNameInBase64AndNoToken() {
        assertEquals(
            "wss://192.168.1.50:8002/api/v2/channels/samsung.remote.control?name=U3RlYWR5IFJlbW90ZQ==",
            samsungRemoteUrl("192.168.1.50", "Steady Remote", null),
        )
    }

    @Test
    fun laterConnectsAddTheSavedToken() {
        assertTrue(samsungRemoteUrl("192.168.1.50", "Steady Remote", "12345678").endsWith("&token=12345678"))
    }

    @Test
    fun keysMapToSamsungNames() {
        assertEquals("KEY_ENTER", samsungKeyFor(RemoteKey.OK, playing = false))
        assertEquals("KEY_RETURN", samsungKeyFor(RemoteKey.BACK, playing = false))
        assertEquals("KEY_SOURCE", samsungKeyFor(RemoteKey.INPUT, playing = false))
        assertEquals("KEY_PAUSE", samsungKeyFor(RemoteKey.PLAY_PAUSE, playing = true))
        assertEquals("KEY_PLAY", samsungKeyFor(RemoteKey.PLAY_PAUSE, playing = false))
        assertNull(samsungKeyFor(RemoteKey.YOUTUBE, playing = false))   // apps open another way
    }

    @Test
    fun everyKeyButTheAppsHasASamsungName() {
        val apps = setOf(RemoteKey.YOUTUBE, RemoteKey.NETFLIX)
        for (key in RemoteKey.entries - apps) {
            assertTrue("$key", samsungKeyFor(key, playing = false)!!.startsWith("KEY_"))
        }
    }
}
