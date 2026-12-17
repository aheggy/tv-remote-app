package com.aheggy.tvremote.tv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

// Wake-on-LAN: a TV that is off still listens for one special "magic packet" on the Wi-Fi.
// The packet is 6 bytes of FF, then the TV's MAC address 16 times. Every device on the network gets it
// (a "broadcast"), and only the TV with that MAC wakes up. The TV setting must be on
// (Samsung: "Power on with mobile" or "Network standby").

// "aa:bb:cc:dd:ee:ff" or "AA-BB-CC-DD-EE-FF" → the 6 bytes. Null if it isn't a MAC address.
fun macBytes(mac: String): ByteArray? {
    val parts = mac.trim().split(':', '-')
    if (parts.size != 6) return null
    return parts.map { it.toIntOrNull(16)?.takeIf { b -> it.length == 2 && b in 0..255 } ?: return null }
        .map { it.toByte() }.toByteArray()
}

// The magic packet for this MAC (102 bytes). Null if the MAC isn't valid.
fun magicPacket(mac: String): ByteArray? {
    val macPart = macBytes(mac) ?: return null
    return ByteArray(6) { 0xFF.toByte() } + ByteArray(16 * 6) { macPart[it % 6] }
}

// 192.168.1.50 → 192.168.1.255, the "everyone on this home network" address (for the usual /24 networks).
fun subnetBroadcast(ip: String): String? =
    if (isLocalIp(ip)) ip.substringBeforeLast('.') + ".255" else null

// Sends the magic packet a few times (UDP packets can get lost) to the whole network.
// Returns false if the MAC isn't valid.
suspend fun sendWakeOnLan(mac: String, lastIp: String): Boolean = withContext(Dispatchers.IO) {
    val packet = magicPacket(mac) ?: return@withContext false
    val targets = listOfNotNull("255.255.255.255", subnetBroadcast(lastIp)).map { InetAddress.getByName(it) }
    DatagramSocket().use { socket ->
        socket.broadcast = true
        repeat(3) {
            for (target in targets) for (port in listOf(9, 7)) {   // 9 and 7 are the usual Wake-on-LAN ports
                runCatching { socket.send(DatagramPacket(packet, packet.size, target, port)) }
            }
            delay(100)
        }
    }
    true
}
