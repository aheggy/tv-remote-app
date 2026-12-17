package com.aheggy.tvremote.tv.androidtv

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

// Checks the tiny protobuf reader/writer with known bytes (from the protobuf rules).
class ProtoTest {

    @Test
    fun writesNumbersAsVarints() {
        // Field 1, number 150 → 08 96 01 (the example from Google's protobuf guide).
        assertArrayEquals(bytes(0x08, 0x96, 0x01), ProtoWriter().int(1, 150).toBytes())
    }

    @Test
    fun readsBackWhatItWrites() {
        val bytes = ProtoWriter()
            .int(1, 2)
            .int(2, 200)
            .message(10) { string(1, "atvremote"); string(2, "Steady Remote") }
            .toBytes()
        val m = ProtoMessage(bytes)
        assertEquals(2, m.int(1))
        assertEquals(200, m.int(2))
        assertEquals("Steady Remote", m.message(10)?.string(2))
        assertFalse(m.has(11))
    }

    @Test
    fun anEmptyMessageInsideStillCounts() {
        // remote_start with started = false is sent as an empty message; "has" must still see it.
        val m = ProtoMessage(ProtoWriter().message(40) {}.toBytes())
        assertTrue(m.has(40))
    }

    @Test
    fun framesHaveTheirLengthInFront() {
        val out = ByteArrayOutputStream()
        val message = ByteArray(300) { it.toByte() }        // longer than 127: the length takes 2 bytes
        writeFramed(out, message)
        val sent = out.toByteArray()
        assertEquals(302, sent.size)
        assertArrayEquals(message, readFramed(ByteArrayInputStream(sent)))
    }

    @Test
    fun pairingRequestMatchesTheProtocol() {
        // OuterMessage { protocol_version: 2, status: 200, pairing_request { service_name, client_name } }
        val m = ProtoMessage(Polo.pairingRequest("Steady Remote"))
        assertEquals(2, m.int(Polo.PROTOCOL_VERSION))
        assertEquals(Polo.STATUS_OK, m.int(Polo.STATUS))
        assertEquals("atvremote", m.message(Polo.PAIRING_REQUEST)?.string(1))
        assertEquals("Steady Remote", m.message(Polo.PAIRING_REQUEST)?.string(2))
    }

    @Test
    fun keyPressIsAShortPress() {
        val inject = ProtoMessage(RemoteMsg.key(AndroidKeyCode.DPAD_CENTER)).message(RemoteMsg.KEY_INJECT)
        assertEquals(23, inject?.int(1))
        assertEquals(3, inject?.int(2))                     // SHORT
    }

    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
}
