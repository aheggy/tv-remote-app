package com.aheggy.tvremote.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Checks the Wake-on-LAN "magic packet" with a placeholder MAC address.
class WakeOnLanTest {

    @Test
    fun magicPacketIsSixFFsThenTheMacSixteenTimes() {
        val packet = magicPacket("aa:bb:cc:dd:ee:ff")!!
        assertEquals(102, packet.size)
        assertEquals(List(6) { 0xFF.toByte() }, packet.take(6))
        val mac = listOf(0xAA, 0xBB, 0xCC, 0xDD, 0xEE, 0xFF).map { it.toByte() }
        for (i in 0 until 16) assertEquals(mac, packet.drop(6 + i * 6).take(6))
    }

    @Test
    fun acceptsDashesAndCapitals() {
        assertEquals(magicPacket("aa:bb:cc:dd:ee:ff")!!.toList(), magicPacket("AA-BB-CC-DD-EE-FF")!!.toList())
    }

    @Test
    fun rejectsThingsThatAreNotMacs() {
        assertNull(magicPacket(""))
        assertNull(magicPacket("aa:bb:cc:dd:ee"))
        assertNull(magicPacket("aa:bb:cc:dd:ee:zz"))
        assertNull(magicPacket("aaa:bb:cc:dd:ee:ff"))
    }

    @Test
    fun broadcastAddressIsTheHomeNetworkWithDot255() {
        assertEquals("192.168.1.255", subnetBroadcast("192.168.1.50"))
        assertNull(subnetBroadcast("8.8.8.8"))
    }
}
