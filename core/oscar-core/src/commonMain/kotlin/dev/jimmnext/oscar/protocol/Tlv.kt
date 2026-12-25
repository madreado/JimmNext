package dev.jimmnext.oscar.protocol

/**
 * Универсальный блок Type-Length-Value (TLV) протокола OSCAR.
 * Переопределяет equals/hashCode для ByteArray (AGENTS.md §5).
 */
data class Tlv(
    val type: Int,
    val value: ByteArray,
) {
    init {
        require(type in 0..0xFFFF) { "TLV type out of uint16 range: $type" }
        require(value.size <= MAX_TLV_VALUE_SIZE) {
            "TLV value size ${value.size} exceeds max $MAX_TLV_VALUE_SIZE"
        }
    }

    fun asUByteOrNull(): Int? = if (value.size >= 1) value[0].toInt() and 0xFF else null

    fun asUShortOrNull(): Int? {
        if (value.size < 2) return null
        return ByteReader(value).readUShortBE()
    }

    fun asUIntOrNull(): Long? {
        if (value.size < 4) return null
        return ByteReader(value).readUIntBE()
    }

    fun asUtf8String(): String = value.decodeToString()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Tlv) return false
        return type == other.type && value.contentEquals(other.value)
    }

    override fun hashCode(): Int {
        var result = type
        result = 31 * result + value.contentHashCode()
        return result
    }

    override fun toString(): String {
        val hexType = "0x${type.toString(16).uppercase().padStart(4, '0')}"
        return if (type in SENSITIVE_TLV_TYPES) {
            "Tlv(type=$hexType, value=[REDACTED:${value.size}B])"
        } else {
            "Tlv(type=$hexType, len=${value.size})"
        }
    }

    companion object {
        const val MAX_TLV_VALUE_SIZE: Int = 0xFFFF

        /**
         * Чувствительные TLV-теги (пароли, MD5-хэши, auth cookies),
         * которые ОБЯЗАТЕЛЬНО маскируются в логах и сниффере (AGENTS.md §4.3).
         */
        val SENSITIVE_TLV_TYPES: Set<Int> = setOf(
            0x0002, // Roasted password (FLAP Channel 1)
            0x0006, // Auth / BOS / Service cookie
            0x0025, // BUCP MD5 password digest
        )

        fun empty(type: Int): Tlv = Tlv(type, ByteArray(0))

        fun utf8(type: Int, text: String): Tlv = Tlv(type, text.encodeToByteArray())

        fun uByte(type: Int, number: Int): Tlv {
            require(number in 0..0xFF) { "UByte out of range: $number" }
            return Tlv(type, byteArrayOf(number.toByte()))
        }

        fun uShort(type: Int, number: Int): Tlv =
            Tlv(type, ByteWriter(2).writeUShortBE(number).toByteArray())

        fun uInt(type: Int, number: Long): Tlv =
            Tlv(type, ByteWriter(4).writeUIntBE(number).toByteArray())

        fun encodeAll(tlvs: List<Tlv>): ByteArray {
            val totalSize = tlvs.sumOf { 4 + it.value.size }
            val writer = ByteWriter(totalSize)
            for (tlv in tlvs) {
                writer.writeUShortBE(tlv.type)
                writer.writeUShortBE(tlv.value.size)
                writer.writeBytes(tlv.value)
            }
            return writer.toByteArray()
        }

        /**
         * Безопасный парсинг последовательности TLV до конца среза.
         * При обрыве буфера возвращает ParseResult.Error (без исключений).
         */
        fun parseAll(
            bytes: ByteArray,
            offset: Int = 0,
            length: Int = bytes.size - offset,
            maxItems: Int = 1024,
        ): ParseResult<List<Tlv>> {
            if (offset < 0 || length < 0 || offset + length > bytes.size) {
                return ParseResult.Error("Invalid TLV slice offset=$offset length=$length size=${bytes.size}", offset)
            }
            val reader = ByteReader(bytes, offset, offset + length)
            val result = mutableListOf<Tlv>()
            while (reader.remaining > 0) {
                if (result.size >= maxItems) {
                    return ParseResult.Error("TLV count exceeded safety limit $maxItems", reader.position)
                }
                if (reader.remaining < 4) {
                    return ParseResult.Error("Truncated TLV header (${reader.remaining} bytes left)", reader.position)
                }
                val type = reader.readUShortBE()
                val len = reader.readUShortBE()
                if (len > reader.remaining) {
                    return ParseResult.Error(
                        "Truncated TLV 0x${type.toString(16)}: declared len=$len, remaining=${reader.remaining}",
                        reader.position,
                    )
                }
                val value = reader.readBytes(len)
                result += Tlv(type, value)
            }
            return ParseResult.Ok(result)
        }
    }
}

fun List<Tlv>.firstValue(type: Int): ByteArray? = firstOrNull { it.type == type }?.value
fun List<Tlv>.firstUtf8(type: Int): String? = firstOrNull { it.type == type }?.asUtf8String()
fun List<Tlv>.firstUShort(type: Int): Int? = firstOrNull { it.type == type }?.asUShortOrNull()
fun List<Tlv>.firstUInt(type: Int): Long? = firstOrNull { it.type == type }?.asUIntOrNull()
