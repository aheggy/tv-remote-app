package com.aheggy.tvremote.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Checks parseSsdpReply with made-up replies, so it can be tested without a TV.
class SsdpReplyTest {

    // What an LG TV sends back (IP and ID are placeholders, not a real TV).
    private val lgReply =
        "HTTP/1.1 200 OK\r\n" +
            "CACHE-CONTROL: max-age=1800\r\n" +
            "EXT:\r\n" +
            "LOCATION: http://192.168.1.50:1786/\r\n" +
            "SERVER: WebOS/4.1.0 UPnP/1.0\r\n" +
            "ST: urn:lge-com:service:webos-second-screen:1\r\n" +
            "USN: uuid:12345678-abcd-ef00-1234-0123456789ab::urn:lge-com:service:webos-second-screen:1\r\n" +
            "\r\n"

    @Test
    fun readsAnLgTv() {
        val tv = parseSsdpReply(lgReply, "192.168.1.50")
        assertEquals(FoundTv("192.168.1.50", "12345678-abcd-ef00-1234-0123456789ab", TvBrand.LG), tv)
    }

    @Test
    fun headerNamesCanBeLowercase() {
        // Some devices write "usn:" instead of "USN:". Both mean the same.
        val tv = parseSsdpReply(lgReply.replace("USN:", "usn:").replace("ST:", "st:"), "192.168.1.50")
        assertEquals("12345678-abcd-ef00-1234-0123456789ab", tv?.uniqueId)
    }

    @Test
    fun ignoresDevicesThatAreNotTvs() {
        // A router answering a different search.
        val router = lgReply.replace("urn:lge-com:service:webos-second-screen:1", "urn:schemas-upnp-org:device:InternetGatewayDevice:1")
        assertNull(parseSsdpReply(router, "192.168.1.1"))
    }

    @Test
    fun readsASamsungTv() {
        // A Samsung reply to its own search. The scanner then confirms it at http://<ip>:8001/api/v2/.
        val samsung = lgReply
            .replace("urn:lge-com:service:webos-second-screen:1", "urn:samsung.com:device:RemoteControlReceiver:1")
        val tv = parseSsdpReply(samsung, "192.168.1.70")
        assertEquals(TvBrand.SAMSUNG, tv?.brand)
        assertEquals("12345678-abcd-ef00-1234-0123456789ab", tv?.uniqueId)
    }

    @Test
    fun ignoresRepliesWithoutAnId() {
        val noUsn = lgReply.lines().filterNot { it.startsWith("USN:") }.joinToString("\r\n")
        assertNull(parseSsdpReply(noUsn, "192.168.1.50"))
    }

    @Test
    fun ignoresAddressesOutsideTheHomeNetwork() {
        assertNull(parseSsdpReply(lgReply, "8.8.8.8"))
    }
}
