package com.aheggy.tvremote.tv.androidtv

import java.math.BigInteger
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey

// The messages of the Android TV Remote protocol v2, built with ProtoWriter.
// Field numbers come from Google's polo.proto (pairing) and remotemessage.proto (remote control),
// as used by the open-source androidtvremote2 project (Apache-2.0), which we studied. See docs/learning.

// ---------- Pairing (port 6467): "polo" messages ----------
// Every pairing message is an OuterMessage: protocol_version (1) = 2, status (2) = 200 for OK, plus one of:
object Polo {
    const val PROTOCOL_VERSION = 1
    const val STATUS = 2
    const val PAIRING_REQUEST = 10
    const val PAIRING_REQUEST_ACK = 11
    const val OPTIONS = 20
    const val CONFIGURATION = 30
    const val CONFIGURATION_ACK = 31
    const val SECRET = 40
    const val SECRET_ACK = 41

    const val STATUS_OK = 200
    const val STATUS_BAD_SECRET = 402

    private const val ROLE_INPUT = 1            // we type the code (the TV shows it)
    private const val ENCODING_HEX = 3          // the code is hexadecimal: 0-9 and A-F
    private const val CODE_LENGTH = 6

    private fun outer(body: ProtoWriter.() -> Unit) =
        ProtoWriter().int(PROTOCOL_VERSION, 2).int(STATUS, STATUS_OK).apply(body).toBytes()

    // "Hello, I want to pair." client_name is what the TV may show.
    fun pairingRequest(clientName: String) = outer {
        message(PAIRING_REQUEST) {
            string(1, "atvremote")      // service_name
            string(2, clientName)       // client_name
        }
    }

    // "I can type a 6-character hex code."
    fun options() = outer {
        message(OPTIONS) {
            message(1) { int(1, ENCODING_HEX); int(2, CODE_LENGTH) }   // input_encodings
            int(3, ROLE_INPUT)                                          // preferred_role
        }
    }

    // "Let's use that: you show the code, I type it." After the TV acks this, the code appears on the TV.
    fun configuration() = outer {
        message(CONFIGURATION) {
            message(1) { int(1, ENCODING_HEX); int(2, CODE_LENGTH) }   // encoding
            int(2, ROLE_INPUT)                                          // client_role
        }
    }

    // The proof that we saw the code (see pairingSecret).
    fun secret(secret: ByteArray) = outer { message(SECRET) { bytes(1, secret) } }
}

// ---------- Remote control (port 6466): RemoteMessage ----------
object RemoteMsg {
    const val CONFIGURE = 1
    const val SET_ACTIVE = 2
    const val ERROR = 3
    const val PING_REQUEST = 8
    const val PING_RESPONSE = 9
    const val KEY_INJECT = 10
    const val IME_KEY_INJECT = 20
    const val IME_BATCH_EDIT = 21
    const val IME_SHOW_REQUEST = 22
    const val START = 40
    const val APP_LINK_LAUNCH = 90

    // What we can do, as bits. The TV says what it supports; we answer with the bits we both have.
    const val FEATURE_PING = 1
    const val FEATURE_KEY = 2
    const val FEATURE_IME = 4             // typing text
    const val FEATURE_POWER = 32
    const val FEATURE_VOLUME = 64
    const val FEATURE_APP_LINK = 512      // open apps
    const val OUR_FEATURES = FEATURE_PING or FEATURE_KEY or FEATURE_IME or FEATURE_POWER or FEATURE_VOLUME or FEATURE_APP_LINK

    private const val DIRECTION_SHORT = 3 // a normal short press

    // Our answer to the TV's "configure": which features we use, and a little about us.
    fun configure(features: Int): ByteArray = ProtoWriter().message(CONFIGURE) {
        int(1, features)
        message(2) {                       // device_info
            int(3, 1)
            string(4, "1")
            string(5, "atvremote")         // package name the TV knows remotes by
            string(6, "1.0.0")
        }
    }.toBytes()

    fun setActive(features: Int): ByteArray = ProtoWriter().message(SET_ACTIVE) { int(1, features) }.toBytes()

    // The TV asks "are you there?" every few seconds; we answer with the same number.
    fun pingResponse(value: Long): ByteArray = ProtoWriter().message(PING_RESPONSE) { int(1, value) }.toBytes()

    fun key(keyCode: Int): ByteArray = ProtoWriter().message(KEY_INJECT) {
        int(1, keyCode)
        int(2, DIRECTION_SHORT)
    }.toBytes()

    // Opens an app with a link, like "https://www.youtube.com". The TV picks the app for that link.
    fun appLink(link: String): ByteArray = ProtoWriter().message(APP_LINK_LAUNCH) { string(1, link) }.toBytes()

    // Puts text in the text box open on the TV. The counters come from the TV's own messages.
    fun typeText(text: String, imeCounter: Int, fieldCounter: Int): ByteArray =
        ProtoWriter().message(IME_BATCH_EDIT) {
            int(1, imeCounter)
            int(2, fieldCounter)
            message(3) {                   // edit_info
                int(1, 1)                  // insert
                message(2) {               // the new text, with the cursor after it
                    int(1, text.length)
                    int(2, text.length)
                    string(3, text)
                }
            }
        }.toBytes()
}

// Android key codes (the same numbers Android uses inside the TV).
object AndroidKeyCode {
    const val HOME = 3
    const val BACK = 4
    const val DPAD_UP = 19
    const val DPAD_DOWN = 20
    const val DPAD_LEFT = 21
    const val DPAD_RIGHT = 22
    const val DPAD_CENTER = 23
    const val VOLUME_UP = 24
    const val VOLUME_DOWN = 25
    const val POWER = 26
    const val MEDIA_PLAY_PAUSE = 85
    const val MEDIA_STOP = 86
    const val MEDIA_REWIND = 89
    const val MEDIA_FAST_FORWARD = 90
    const val VOLUME_MUTE = 164
    const val CHANNEL_UP = 166
    const val CHANNEL_DOWN = 167
    const val SETTINGS = 176
    const val TV_INPUT = 178
    const val PROG_RED = 183
    const val PROG_GREEN = 184
    const val PROG_YELLOW = 185
    const val PROG_BLUE = 186
}

// ---------- The pairing secret ----------

// The code the TV shows: 6 characters, 0-9 and A-F. Cleans up what the person typed ("a1 b2c3" → "A1B2C3").
fun cleanPairingCode(typed: String): String = typed.filter { !it.isWhitespace() }.uppercase()

fun isPairingCodeShape(code: String) = code.length == 6 && code.all { it in '0'..'9' || it in 'A'..'F' }

// The proof that we saw the code on the TV screen.
// SHA-256 of: our key's modulus and exponent, the TV's key's modulus and exponent, and the last 4 code characters.
// The first 2 code characters are a check: they must equal the first byte of the result.
// Returns null if the code doesn't pass that check (the person mistyped it).
fun pairingSecret(client: RSAPublicKey, server: RSAPublicKey, code: String): ByteArray? {
    if (!isPairingCodeShape(code)) return null
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(unsignedBytes(client.modulus))
    digest.update(unsignedBytes(client.publicExponent))
    digest.update(unsignedBytes(server.modulus))
    digest.update(unsignedBytes(server.publicExponent))
    digest.update(hexBytes(code.substring(2)))
    val result = digest.digest()
    val check = code.substring(0, 2).toInt(16)
    return if ((result[0].toInt() and 0xFF) == check) result else null
}

// A big positive number as bytes, without the extra 0 byte Java adds for the +/- sign.
fun unsignedBytes(n: BigInteger): ByteArray {
    val bytes = n.toByteArray()
    return if (bytes.size > 1 && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
}

private fun hexBytes(hex: String): ByteArray = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
