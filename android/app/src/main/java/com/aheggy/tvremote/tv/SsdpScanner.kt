package com.aheggy.tvremote.tv

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

private const val TAG = "SsdpScanner"

// SSDP: every device on the Wi-Fi listens on this "group" address and port.
private const val SSDP_ADDRESS = "239.255.255.250"
private const val SSDP_PORT = 1900

// The kind of device we ask for. LG TVs answer to this. (Samsung gets its own line later.)
const val LG_SEARCH_TARGET = "urn:lge-com:service:webos-second-screen:1"

// One TV that answered the search.
data class FoundTv(
    val ipAddress: String,
    val uniqueId: String,   // stays the same when the router gives the TV a new IP
    val brand: TvBrand,
)

class SsdpScanner(context: Context) {
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    // Shout "any TVs here?" and collect the answers for timeoutMs milliseconds.
    suspend fun scan(timeoutMs: Int = 3000): List<FoundTv> = withContext(Dispatchers.IO) {
        // Many phones drop group (multicast) messages to save battery. The lock turns that off while we scan.
        // This is what the CHANGE_WIFI_MULTICAST_STATE permission is for.
        val lock = wifi.createMulticastLock("tvremote-ssdp").apply {
            setReferenceCounted(false)
            acquire()
        }
        val found = LinkedHashMap<String, FoundTv>()  // keyed by unique ID: a TV that answers twice is listed once
        try {
            DatagramSocket().use { socket ->
                val message = searchMessage(LG_SEARCH_TARGET).toByteArray()
                val group = InetAddress.getByName(SSDP_ADDRESS)
                // UDP messages can get lost, so shout twice.
                repeat(2) { socket.send(DatagramPacket(message, message.size, group, SSDP_PORT)) }

                val deadline = System.currentTimeMillis() + timeoutMs
                val buffer = ByteArray(2048)
                while (true) {
                    val left = deadline - System.currentTimeMillis()
                    if (left <= 0) break
                    socket.soTimeout = left.toInt()           // wait at most until the deadline
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(packet)
                    } catch (e: SocketTimeoutException) {
                        break                                  // time's up
                    }
                    val reply = String(packet.data, 0, packet.length)
                    val fromIp = packet.address.hostAddress ?: continue
                    val tv = parseSsdpReply(reply, fromIp)
                    if (tv == null) {
                        Log.d(TAG, "Ignored a reply that isn't a TV we know")
                    } else {
                        found[tv.uniqueId] = tv
                    }
                }
            }
        } finally {
            lock.release()                                     // always give the battery saving back
        }
        Log.d(TAG, "Scan done: found ${found.size} TV(s)")
        found.values.toList()
    }
}

// The search message. SSDP looks like a tiny web request; every line ends with \r\n, and a blank line ends it.
private fun searchMessage(target: String) =
    "M-SEARCH * HTTP/1.1\r\n" +
        "HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n" +
        "MAN: \"ssdp:discover\"\r\n" +
        "MX: 2\r\n" +                                          // TVs answer within 2 seconds
        "ST: $target\r\n" +
        "\r\n"

// Reads one answer. Returns the TV if it's an LG TV on the home network, or null if not.
// `reply` is the text the device sent back, `fromIp` is the address it came from.
fun parseSsdpReply(reply: String, fromIp: String): FoundTv? {
    // Step 1: split the answer into lines
    val lines = reply.lines()

    // Step 2: helper that finds a header like "ST" and gives back its value
    fun header(name: String): String? =
        lines.firstOrNull { it.startsWith("$name:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()

    // Step 3: is this an LG TV?
    val st = header("ST") ?: return null
    if (!st.equals(LG_SEARCH_TARGET, ignoreCase = true)) return null

    // Step 4: take the ID between "uuid:" and "::"
    val usn = header("USN") ?: return null
    val id = usn.substringAfter("uuid:", "").substringBefore("::").trim()
    if (id.isEmpty()) return null

    // Step 5: only TVs on the home network
    if (!isLocalIp(fromIp)) return null

    // Step 6: we found one
    return FoundTv(fromIp, id, TvBrand.LG)
}
