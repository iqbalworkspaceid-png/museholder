package com.museholder.app.data

/**
 * Minimal protobuf wire-format codec, hand-rolled so the app needs no
 * protobuf dependency. Only what the Noise envelopes use: varint,
 * length-delimited bytes/strings, bool, int32/int64, uint32 and enum
 * (all varint), plus skipping unknown fields.
 *
 * Wire types: 0 = varint, 1 = 64-bit, 2 = length-delimited, 5 = 32-bit.
 * Field tags are (fieldNumber << 3) | wireType. Negative int64/int32
 * values encode as 10-byte varints (sign-extended to 64 bits), exactly
 * like protobuf.
 */
object ProtoWire {

    /** Appends a varint (unsigned 64-bit) to [out]. Negative longs take 10 bytes. */
    fun writeVarint(out: MutableList<Byte>, value: Long) {
        var v = value
        while (true) {
            val b = (v and 0x7FL).toByte()
            v = v ushr 7
            if (v == 0L) {
                out.add(b)
                return
            }
            out.add((b.toInt() or 0x80).toByte())
        }
    }

    /** Appends a tag (field number + wire type) to [out]. */
    fun writeTag(out: MutableList<Byte>, fieldNumber: Int, wireType: Int) {
        writeVarint(out, ((fieldNumber shl 3) or wireType).toLong())
    }

    /** Appends a length-delimited field (bytes or string) to [out]. */
    fun writeBytes(out: MutableList<Byte>, fieldNumber: Int, value: ByteArray) {
        writeTag(out, fieldNumber, 2)
        writeVarint(out, value.size.toLong())
        value.forEach { out.add(it) }
    }

    /** Appends a string field (UTF-8) to [out]. */
    fun writeString(out: MutableList<Byte>, fieldNumber: Int, value: String) {
        writeBytes(out, fieldNumber, value.toByteArray(Charsets.UTF_8))
    }

    /** Appends a varint field (int32/int64/uint32/enum) to [out]. */
    fun writeVarintField(out: MutableList<Byte>, fieldNumber: Int, value: Long) {
        writeTag(out, fieldNumber, 0)
        writeVarint(out, value)
    }

    /** Appends a bool field to [out]. */
    fun writeBool(out: MutableList<Byte>, fieldNumber: Int, value: Boolean) {
        writeVarintField(out, fieldNumber, if (value) 1L else 0L)
    }

    fun List<Byte>.toByteArray(): ByteArray {
        val out = ByteArray(size)
        forEachIndexed { i, b -> out[i] = b }
        return out
    }

    /**
     * Sequential reader over a protobuf-encoded byte array.
     * [readTag] returns 0 at the end of the buffer.
     */
    class Reader(private val data: ByteArray) {
        var pos = 0
            private set

        val atEnd: Boolean get() = pos >= data.size

        fun readTag(): Int {
            if (atEnd) return 0
            return readVarint().toInt()
        }

        fun readVarint(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                if (pos >= data.size) throw IllegalArgumentException("varint terpotong")
                val b = data[pos++].toLong() and 0xFFL
                result = result or ((b and 0x7FL) shl shift)
                if (b and 0x80L == 0L) return result
                shift += 7
                if (shift >= 70) throw IllegalArgumentException("varint terlalu panjang")
            }
        }

        fun readBytes(): ByteArray {
            val len = readVarint().toInt()
            if (len < 0 || pos + len > data.size) {
                throw IllegalArgumentException("panjang bytes tidak valid: $len")
            }
            val out = data.copyOfRange(pos, pos + len)
            pos += len
            return out
        }

        fun readString(): String = readBytes().toString(Charsets.UTF_8)

        fun readBool(): Boolean = readVarint() != 0L

        /** Skips one field of the given wire type. */
        fun skipField(wireType: Int) {
            when (wireType) {
                0 -> readVarint()
                1 -> pos += 8
                2 -> pos += readVarint().toInt()
                5 -> pos += 4
                else -> throw IllegalArgumentException("wire type tidak dikenal: $wireType")
            }
            if (pos > data.size) throw IllegalArgumentException("field melampaui buffer")
        }
    }
}
