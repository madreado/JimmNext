package dev.jimmnext.oscar.crypto

import dev.jimmnext.oscar.codec.Iso88591Codec
import org.kotlincrypto.hash.md.MD5

/**
 * Криптографические примитивы авторизации OSCAR (чистый KMP commonMain).
 * - FLAP Roasted (XOR по классической 16-байтной таблице) для legacy-серверов.
 * - BUCP Strong MD5 (с TLV 0x004C) и Weak MD5 для совместимости с Open OSCAR Server / ICQ / AIM.
 */
object OscarCrypto {
    private const val AIM_MD5_SALT = "AOL Instant Messenger (SM)"

    private val ROAST_TABLE: ByteArray = byteArrayOf(
        0xF3.toByte(), 0x26, 0x81.toByte(), 0xC4.toByte(),
        0x39, 0x86.toByte(), 0xDB.toByte(), 0x92.toByte(),
        0x71, 0xA3.toByte(), 0xB9.toByte(), 0xE6.toByte(),
        0x53, 0x7A, 0x95.toByte(), 0x7C,
    )

    fun md5(vararg chunks: ByteArray): ByteArray {
        val digest = MD5()
        for (chunk in chunks) {
            digest.update(chunk)
        }
        return digest.digest()
    }

    /**
     * Классическая XOR-обфускация пароля для FLAP Channel 1 (TLV 0x0002).
     * Внимание: не является криптографической защитой; без TLS передаётся практически открыто.
     */
    fun roastPassword(password: String): ByteArray {
        val raw = Iso88591Codec.encode(password)
        return ByteArray(raw.size) { i ->
            (raw[i].toInt() xor ROAST_TABLE[i % ROAST_TABLE.size].toInt()).toByte()
        }
    }

    /**
     * BUCP Strong MD5 (стандарт AIM 5.x/6.x / ICQ / Open OSCAR Server при наличии TLV 0x004C):
     * MD5(authKey + MD5(password) + "AOL Instant Messenger (SM)")
     */
    fun bucpStrongMd5Digest(authKey: ByteArray, password: String): ByteArray {
        val passMd5 = md5(password.encodeToByteArray())
        val salt = Iso88591Codec.encode(AIM_MD5_SALT)
        return md5(authKey, passMd5, salt)
    }

    /**
     * BUCP Weak MD5 (legacy клиенты без TLV 0x004C):
     * MD5(authKey + password + "AOL Instant Messenger (SM)")
     */
    fun bucpWeakMd5Digest(authKey: ByteArray, password: String): ByteArray {
        val passBytes = password.encodeToByteArray()
        val salt = Iso88591Codec.encode(AIM_MD5_SALT)
        return md5(authKey, passBytes, salt)
    }
}
