package dev.jimmnext.oscar.codec

/**
 * Pure-Kotlin кодеки кодировок для OSCAR (commonMain: Android / Desktop / iOS).
 * Обеспечивает побитово идентичное декодирование кириллицы без зависимостей от java.nio.charset.
 */
object Cp1251Codec {
    // Официальная таблица отображения байтов 0x80..0xFF кодировки Windows-1251 в Unicode
    private val HIGH_BYTES_TO_CHAR: CharArray = charArrayOf(
        // 0x80..0x8F
        '\u0402', '\u0403', '\u201A', '\u0453', '\u201E', '\u2026', '\u2020', '\u2021',
        '\u20AC', '\u2030', '\u0409', '\u2039', '\u040A', '\u040C', '\u040B', '\u040F',
        // 0x90..0x9F
        '\u0452', '\u2018', '\u2019', '\u201C', '\u201D', '\u2022', '\u2013', '\u2014',
        '\uFFFD', '\u2122', '\u0459', '\u203A', '\u045A', '\u045C', '\u045B', '\u045F',
        // 0xA0..0xAF
        '\u00A0', '\u040E', '\u045E', '\u0408', '\u00A4', '\u0490', '\u00A6', '\u00A7',
        '\u0401', '\u00A9', '\u0404', '\u00AB', '\u00AC', '\u00AD', '\u00AE', '\u0407',
        // 0xB0..0xBF
        '\u00B0', '\u00B1', '\u0406', '\u0456', '\u0491', '\u00B5', '\u00B6', '\u00B7',
        '\u0451', '\u2116', '\u0454', '\u00BB', '\u0458', '\u0405', '\u0455', '\u0457',
        // 0xC0..0xCF (А..П)
        '\u0410', '\u0411', '\u0412', '\u0413', '\u0414', '\u0415', '\u0416', '\u0417',
        '\u0418', '\u0419', '\u041A', '\u041B', '\u041C', '\u041D', '\u041E', '\u041F',
        // 0xD0..0xDF (Р..Я)
        '\u0420', '\u0421', '\u0422', '\u0423', '\u0424', '\u0425', '\u0426', '\u0427',
        '\u0428', '\u0429', '\u042A', '\u042B', '\u042C', '\u042D', '\u042E', '\u042F',
        // 0xE0..0xEF (а..п)
        '\u0430', '\u0431', '\u0432', '\u0433', '\u0434', '\u0435', '\u0436', '\u0437',
        '\u0438', '\u0439', '\u043A', '\u043B', '\u043C', '\u043D', '\u043E', '\u043F',
        // 0xF0..0xFF (р..я)
        '\u0440', '\u0441', '\u0442', '\u0443', '\u0444', '\u0445', '\u0446', '\u0447',
        '\u0448', '\u0449', '\u044A', '\u044B', '\u044C', '\u044D', '\u044E', '\u044F',
    )

    private val CHAR_TO_HIGH_BYTE: Map<Char, Byte> = buildMap(128) {
        for (i in HIGH_BYTES_TO_CHAR.indices) {
            val ch = HIGH_BYTES_TO_CHAR[i]
            if (ch != '\uFFFD') {
                put(ch, (0x80 + i).toByte())
            }
        }
    }

    fun decode(bytes: ByteArray): String {
        val chars = CharArray(bytes.size) { i ->
            val b = bytes[i].toInt() and 0xFF
            if (b < 0x80) b.toChar() else HIGH_BYTES_TO_CHAR[b - 0x80]
        }
        return chars.concatToString()
    }

    fun encode(text: String): ByteArray = ByteArray(text.length) { i ->
        val ch = text[i]
        val code = ch.code
        when {
            code < 0x80 -> code.toByte()
            else -> CHAR_TO_HIGH_BYTE[ch] ?: '?'.code.toByte()
        }
    }
}

object Utf16BeCodec {
    fun encode(text: String): ByteArray {
        val out = ByteArray(text.length * 2)
        for (i in text.indices) {
            val code = text[i].code
            out[i * 2] = ((code ushr 8) and 0xFF).toByte()
            out[i * 2 + 1] = (code and 0xFF).toByte()
        }
        return out
    }

    fun decode(bytes: ByteArray): String {
        val charCount = bytes.size / 2
        val chars = CharArray(charCount) { i ->
            val hi = bytes[i * 2].toInt() and 0xFF
            val lo = bytes[i * 2 + 1].toInt() and 0xFF
            ((hi shl 8) or lo).toChar()
        }
        return chars.concatToString()
    }
}

object Iso88591Codec {
    fun encode(text: String): ByteArray = ByteArray(text.length) { i ->
        val code = text[i].code
        if (code <= 0xFF) code.toByte() else '?'.code.toByte()
    }

    fun decode(bytes: ByteArray): String =
        CharArray(bytes.size) { i -> (bytes[i].toInt() and 0xFF).toChar() }.concatToString()
}

/**
 * Кодировки сообщений ICBM (charset field in TLV 0x0101).
 */
object OscarCharset {
    const val ASCII: Int = 0x0000
    const val UCS2_BE: Int = 0x0002
    const val ISO_8859_1: Int = 0x0003
}

/**
 * Каскадный декодер входящего текста (UTF-16BE -> UTF-8 -> Windows-1251),
 * гарантирующий корректное отображение кириллицы от старых Jimm/QIP и современных клиентов.
 */
object OscarTextCodec {
    fun encodeOutgoing(text: String): Pair<Int, ByteArray> {
        val isPureAscii = text.all { it.code in 0x00..0x7F }
        return if (isPureAscii) {
            OscarCharset.ASCII to Iso88591Codec.encode(text)
        } else {
            OscarCharset.UCS2_BE to Utf16BeCodec.encode(text)
        }
    }

    fun decodeIncoming(bytes: ByteArray, charsetId: Int? = null): String {
        if (bytes.isEmpty()) return ""
        if (charsetId == OscarCharset.UCS2_BE) {
            return Utf16BeCodec.decode(bytes)
        }
        // Если пришёл чистый ASCII — возвращаем сразу
        if (bytes.all { (it.toInt() and 0x80) == 0 }) {
            return Iso88591Codec.decode(bytes)
        }
        // Каскад для charsetId == ASCII / ISO_8859_1 / null: сначала строгий UTF-8, затем fallback на CP1251
        return try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            Cp1251Codec.decode(bytes)
        }
    }
}
