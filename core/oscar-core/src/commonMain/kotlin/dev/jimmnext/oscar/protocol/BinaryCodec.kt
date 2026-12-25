package dev.jimmnext.oscar.protocol

/**
 * Типизированный результат парсинга бинарных структур OSCAR.
 * Гарантирует устойчивость к битым/недоверенным пакетам без падения всей сессии.
 */
sealed class ParseResult<out T> {
    data class Ok<T>(val value: T) : ParseResult<T>()
    data class Error(val reason: String, val offset: Int = -1) : ParseResult<Nothing>()

    fun getOrNull(): T? = (this as? Ok)?.value
}

/**
 * Чистый KMP бинарный ридер без зависимостей от java.nio / java.io.
 * Поддерживает Big-Endian (основной OSCAR) и Little-Endian (ICQ Meta 0x0015).
 */
class ByteReader(
    private val data: ByteArray,
    startOffset: Int = 0,
    endOffset: Int = data.size,
) {
    private val limit: Int
    var position: Int
        private set

    init {
        require(startOffset in 0..data.size) { "Invalid startOffset=$startOffset for size=${data.size}" }
        require(endOffset in startOffset..data.size) { "Invalid endOffset=$endOffset for start=$startOffset, size=${data.size}" }
        position = startOffset
        limit = endOffset
    }

    val remaining: Int get() = limit - position

    fun hasRemaining(count: Int = 1): Boolean = count >= 0 && remaining >= count

    fun readUByte(): Int {
        checkRemaining(1)
        return data[position++].toInt() and 0xFF
    }

    fun readByte(): Byte {
        checkRemaining(1)
        return data[position++]
    }

    fun readUShortBE(): Int {
        checkRemaining(2)
        val b0 = data[position++].toInt() and 0xFF
        val b1 = data[position++].toInt() and 0xFF
        return (b0 shl 8) or b1
    }

    fun readUShortLE(): Int {
        checkRemaining(2)
        val b0 = data[position++].toInt() and 0xFF
        val b1 = data[position++].toInt() and 0xFF
        return b0 or (b1 shl 8)
    }

    fun readUIntBE(): Long {
        checkRemaining(4)
        val b0 = (data[position++].toInt() and 0xFF).toLong()
        val b1 = (data[position++].toInt() and 0xFF).toLong()
        val b2 = (data[position++].toInt() and 0xFF).toLong()
        val b3 = (data[position++].toInt() and 0xFF).toLong()
        return (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
    }

    fun readUIntLE(): Long {
        checkRemaining(4)
        val b0 = (data[position++].toInt() and 0xFF).toLong()
        val b1 = (data[position++].toInt() and 0xFF).toLong()
        val b2 = (data[position++].toInt() and 0xFF).toLong()
        val b3 = (data[position++].toInt() and 0xFF).toLong()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    fun readBytes(count: Int): ByteArray {
        require(count >= 0) { "Negative byte count: $count" }
        checkRemaining(count)
        val out = data.copyOfRange(position, position + count)
        position += count
        return out
    }

    fun readRemainingBytes(): ByteArray = readBytes(remaining)

    fun skip(count: Int) {
        require(count >= 0) { "Negative skip count: $count" }
        checkRemaining(count)
        position += count
    }

    private fun checkRemaining(needed: Int) {
        if (remaining < needed) {
            throw BufferBoundsException("Need $needed bytes at offset $position, but only $remaining remaining")
        }
    }
}

class BufferBoundsException(message: String) : RuntimeException(message)

/**
 * Чистый KMP бинарный буфер записи (Big-Endian / Little-Endian).
 */
class ByteWriter(initialCapacity: Int = 64) {
    private var buf = ByteArray(initialCapacity.coerceAtLeast(16))
    var size: Int = 0
        private set

    fun writeByte(value: Int): ByteWriter {
        ensureCapacity(1)
        buf[size++] = (value and 0xFF).toByte()
        return this
    }

    fun writeByte(value: Byte): ByteWriter = writeByte(value.toInt())

    fun writeUShortBE(value: Int): ByteWriter {
        require(value in 0..0xFFFF) { "UShort out of range: $value" }
        ensureCapacity(2)
        buf[size++] = ((value ushr 8) and 0xFF).toByte()
        buf[size++] = (value and 0xFF).toByte()
        return this
    }

    fun writeUShortLE(value: Int): ByteWriter {
        require(value in 0..0xFFFF) { "UShort out of range: $value" }
        ensureCapacity(2)
        buf[size++] = (value and 0xFF).toByte()
        buf[size++] = ((value ushr 8) and 0xFF).toByte()
        return this
    }

    fun writeUIntBE(value: Long): ByteWriter {
        require(value in 0L..0xFFFF_FFFFL) { "UInt out of range: $value" }
        ensureCapacity(4)
        buf[size++] = ((value ushr 24) and 0xFF).toByte()
        buf[size++] = ((value ushr 16) and 0xFF).toByte()
        buf[size++] = ((value ushr 8) and 0xFF).toByte()
        buf[size++] = (value and 0xFF).toByte()
        return this
    }

    fun writeUIntLE(value: Long): ByteWriter {
        require(value in 0L..0xFFFF_FFFFL) { "UInt out of range: $value" }
        ensureCapacity(4)
        buf[size++] = (value and 0xFF).toByte()
        buf[size++] = ((value ushr 8) and 0xFF).toByte()
        buf[size++] = ((value ushr 16) and 0xFF).toByte()
        buf[size++] = ((value ushr 24) and 0xFF).toByte()
        return this
    }

    fun writeBytes(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset): ByteWriter {
        require(offset >= 0 && length >= 0 && offset + length <= bytes.size) {
            "Invalid slice offset=$offset, length=$length for size=${bytes.size}"
        }
        if (length == 0) return this
        ensureCapacity(length)
        bytes.copyInto(buf, destinationOffset = size, startIndex = offset, endIndex = offset + length)
        size += length
        return this
    }

    fun toByteArray(): ByteArray = buf.copyOf(size)

    private fun ensureCapacity(extra: Int) {
        val required = size + extra
        if (required <= buf.size) return
        var newCap = buf.size * 2
        while (newCap < required) newCap *= 2
        buf = buf.copyOf(newCap)
    }
}

fun ByteArray.toHexString(separator: String = " "): String {
    if (isEmpty()) return ""
    val hexChars = "0123456789ABCDEF"
    val sb = StringBuilder(size * (2 + separator.length))
    for (i in indices) {
        if (i > 0 && separator.isNotEmpty()) sb.append(separator)
        val v = this[i].toInt() and 0xFF
        sb.append(hexChars[v ushr 4])
        sb.append(hexChars[v and 0x0F])
    }
    return sb.toString()
}

fun String.hexToByteArray(): ByteArray {
    val clean = replace(" ", "").replace("\n", "").replace("\r", "").replace("\t", "")
    require(clean.length % 2 == 0) { "Hex string must have even length: ${clean.length}" }
    return ByteArray(clean.length / 2) { i ->
        val hi = clean[i * 2].digitToInt(16)
        val lo = clean[i * 2 + 1].digitToInt(16)
        ((hi shl 4) or lo).toByte()
    }
}
