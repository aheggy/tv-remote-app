package com.aheggy.tvremote.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// isLocalIp guards the "only talk to TVs on the home network" rule.
class LocalNetworkTest {
    @Test
    fun homeAddressesAreLocal() {
        listOf("192.168.1.50", "10.0.0.7", "172.16.0.1", "172.31.255.254").forEach {
            assertTrue(it, isLocalIp(it))
        }
    }

    @Test
    fun internetAndBrokenAddressesAreNot() {
        listOf("8.8.8.8", "172.32.0.1", "192.169.1.1", "192.168.1.300", "192.168.1", "tv.example.com", "", " 192.168.1.50")
            .forEach { assertFalse(it, isLocalIp(it)) }
    }
}
