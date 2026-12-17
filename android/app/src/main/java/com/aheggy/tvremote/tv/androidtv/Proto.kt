package com.aheggy.tvremote.tv.androidtv

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

// A tiny protobuf reader and writer, just enough for Google TV's messages.
//
// Protobuf is a compact way to send structured data. Each field is sent as:
//   a "tag" (field number and kind), then the value.
// Kinds we need: 0 = a whole number ("varint"), 2 = bytes with their length first (text, bytes, or a message
// inside a message). Numbers are sent as "varints": 7 bits per byte, the top bit says "more bytes follow".
// The field numbers come from Google's .proto files (polo.proto and remotemessage.proto), see AndroidTvMessages.kt.

private const val VARINT = 0
private const val LENGTH_DELIMITED = 2

// Builds one message. Fields are written in the order you add them.
class ProtoWriter {
    private val out = ByteArrayOutputStream()

    fun int(field: Int, value: Long): ProtoWriter {
        writeVarint(out, (field.toLong() shl 3) or VARINT.toLong())
        writeVarint(out, value)
        return this
    }

    fun int(field: Int, value: Int) = int(field, value.toLong())

    fun bool(field: Int, value: Boolean) = int(field, if (value) 1L else 0L)

    fun bytes(field: Int, value: ByteArray): ProtoWriter {
        writeVarint(out, (field.toLong() shl 3) or LENGTH_DELIMITED.toLong())
        writeVarint(out, value.size.toLong())
        out.write(value)
        return this
    }

    fun string(field: Int, value: String) = bytes(field, value.toByteArray(Charsets.UTF_8))

    // A message inside this message (like a box inside a box).
    fun message(field: Int, build: ProtoWriter.() -> Unit) = bytes(field, ProtoWriter().apply(build).toBytes())

    fun toBytes(): ByteArray = out.toByteArray()
}

// Reads one message: field number → its values (a field can appear more than once).
// Whole numbers come back as Long, everything sent with a length as ByteArray.
class ProtoMessage(bytes: ByteArray) {
    private val fields = mutableMapOf<Int, MutableList<Any>>()

    init {
        var pos = 0
        fun next(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                if (pos >= bytes.size) throw IOException("Message ends in the middle of a number")
                val b = bytes[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
                if (shift > 63) throw IOException("Number too long")
            }
        }
        while (pos < bytes.size) {
            val tag = next()
            val field = (tag ushr 3).toInt()
            when ((tag and 7).toInt()) {
                VARINT -> fields.getOrPut(field) { mutableListOf() }.add(next())
                LENGTH_DELIMITED -> {
                    val len = next().toInt()
                    if (len < 0 || pos + len > bytes.size) throw IOException("Field longer than the message")
                    fields.getOrPut(field) { mutableListOf() }.add(bytes.copyOfRange(pos, pos + len))
                    pos += len
                }
                1 -> pos += 8      // 64-bit number: not used by these messages, skip it
                5 -> pos += 4      // 32-bit number: not used, skip it
                else -> throw IOException("Unknown field kind in tag $tag")
            }
        }
    }

    fun has(field: Int) = fields.containsKey(field)
    fun long(field: Int): Long? = fields[field]?.lastOrNull() as? Long
    fun int(field: Int): Int? = long(field)?.toInt()
    fun bytes(field: Int): ByteArray? = fields[field]?.lastOrNull() as? ByteArray
    fun string(field: Int): String? = bytes(field)?.toString(Charsets.UTF_8)
    fun message(field: Int): ProtoMessage? = bytes(field)?.let { ProtoMessage(it) }
}

// --- On the wire: each message is sent as its length (a varint), then the message bytes. ---

fun writeVarint(out: OutputStream, value: Long) {
    var v = value
    while (true) {
        if (v and 0x7FL.inv() == 0L) {
            out.write(v.toInt())
            return
        }
        out.write(((v and 0x7F) or 0x80).toInt())
        v = v ushr 7
    }
}

// Sends one message with its length in front.
fun writeFramed(out: OutputStream, message: ByteArray) {
    val buffer = ByteArrayOutputStream()
    writeVarint(buffer, message.size.toLong())
    buffer.write(message)
    out.write(buffer.toByteArray())     // one write, so two messages never get mixed up
    out.flush()
}

// Reads one message with its length in front. Waits until the whole message has arrived.
fun readFramed(input: InputStream, maxSize: Int = 64 * 1024): ByteArray {
    var length = 0L
    var shift = 0
    while (true) {
        val b = input.read()
        if (b < 0) throw EOFException("The TV closed the connection")
        length = length or ((b and 0x7F).toLong() shl shift)
        if (b and 0x80 == 0) break
        shift += 7
        if (shift > 28) throw IOException("Message length too long")
    }
    if (length > maxSize) throw IOException("Message too big: $length bytes")
    val message = ByteArray(length.toInt())
    var read = 0
    while (read < message.size) {
        val n = input.read(message, read, message.size - read)
        if (n < 0) throw EOFException("The TV closed the connection")
        read += n
    }
    return message
}
