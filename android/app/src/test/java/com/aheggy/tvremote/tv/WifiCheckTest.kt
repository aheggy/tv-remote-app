package com.aheggy.tvremote.tv

import org.junit.Assert.assertEquals
import org.junit.Test

// Checks wifiCheckFrom for every mix of Wi-Fi and VPN.
class WifiCheckTest {

    @Test
    fun wifiWithoutVpnIsGood() {
        assertEquals(WifiCheck.ON_WIFI, wifiCheckFrom(hasWifi = true, hasVpn = false))
    }

    @Test
    fun vpnOnTopOfWifiHidesTheTv() {
        assertEquals(WifiCheck.VPN_ON, wifiCheckFrom(hasWifi = true, hasVpn = true))
    }

    @Test
    fun vpnOnMobileDataIsAlsoAVpnProblem() {
        // Tell the user about the VPN first: it's the one they might not know about.
        assertEquals(WifiCheck.VPN_ON, wifiCheckFrom(hasWifi = false, hasVpn = true))
    }

    @Test
    fun mobileDataIsNotWifi() {
        assertEquals(WifiCheck.NOT_ON_WIFI, wifiCheckFrom(hasWifi = false, hasVpn = false))
    }
}
