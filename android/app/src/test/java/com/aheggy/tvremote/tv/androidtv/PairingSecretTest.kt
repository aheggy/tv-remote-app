package com.aheggy.tvremote.tv.androidtv

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.interfaces.RSAPublicKey

// Checks the pairing secret against a value worked out with the open-source androidtvremote2 formula
// (Python, see docs/learning/android-tv-pairing.md). The keys are made-up numbers, not real keys.
class PairingSecretTest {

    private fun key(modulus: BigInteger) = object : RSAPublicKey {
        override fun getModulus() = modulus
        override fun getPublicExponent(): BigInteger = BigInteger.valueOf(65537)
        override fun getAlgorithm() = "RSA"
        override fun getFormat() = "X.509"
        override fun getEncoded() = ByteArray(0)
    }

    private val client = key(BigInteger("C3".repeat(256), 16))
    private val server = key(BigInteger("9F".repeat(256), 16) + BigInteger.valueOf(12345))

    @Test
    fun matchesTheReferenceSecret() {
        val secret = pairingSecret(client, server, "52B2C3")
        assertArrayEquals(hex("529036fe46a2781d487e856d112adb4f51375a9002edcfdca6ef9bdf10cba050"), secret)
    }

    @Test
    fun aMistypedCodeFailsItsOwnCheck() {
        // Same last 4 characters, wrong first 2: the check catches it before we bother the TV.
        assertNull(pairingSecret(client, server, "53B2C3"))
    }

    @Test
    fun codesAreCleanedAndChecked() {
        assertEquals("A1B2C3", cleanPairingCode(" a1b2 c3 "))
        assertTrue(isPairingCodeShape("A1B2C3"))
        assertFalse(isPairingCodeShape("A1B2C"))           // too short
        assertFalse(isPairingCodeShape("G1B2C3"))          // G isn't hexadecimal
    }

    @Test
    fun bigNumbersLoseTheirSignByte() {
        // 0xFF as a BigInteger is stored as 00 FF; the protocol wants just FF.
        assertArrayEquals(hex("ff"), unsignedBytes(BigInteger.valueOf(255)))
        assertArrayEquals(hex("010001"), unsignedBytes(BigInteger.valueOf(65537)))
    }

    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
