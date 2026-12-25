package dev.jimmnext.oscar.protocol

import dev.jimmnext.oscar.auth.BucpLoginResult
import dev.jimmnext.oscar.auth.BucpProtocol
import dev.jimmnext.oscar.auth.SnacFamily
import dev.jimmnext.oscar.codec.Cp1251Codec
import dev.jimmnext.oscar.codec.OscarCharset
import dev.jimmnext.oscar.codec.OscarTextCodec
import dev.jimmnext.oscar.codec.Utf16BeCodec
import dev.jimmnext.oscar.crypto.OscarCrypto
import dev.jimmnext.oscar.transport.FlapWriter
import dev.jimmnext.oscar.transport.OscarTransport
import dev.jimmnext.oscar.transport.PacketDirection
import dev.jimmnext.oscar.transport.RedactedPacketTap
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OscarProtocolTest {

    @Test
    fun `decodes live golden FLAP HELLO from icq_jimm_online`() {
        val raw = "2A 01 00 64 00 04 00 00 00 01".hexToByteArray()
        val parsed = assertIs<ParseResult.Ok<FlapFrame>>(FlapFrame.decode(raw)).value

        assertEquals(FlapChannel.NEW_CONNECTION, parsed.channel)
        assertEquals(100, parsed.sequence)
        assertContentEquals(FlapFrame.PROTOCOL_VERSION_1_PAYLOAD, parsed.payload)
        assertContentEquals(raw, parsed.encode())
    }

    @Test
    fun `decodes live golden BUCP challenge SNAC 0x0017_0x0007 from icq_jimm_online`() {
        val rawSnac = (
            "00 17 00 07 00 00 00 00 00 01 00 24 " +
                "64 35 65 62 65 39 39 35 2D 33 65 30 61 2D 34 35 " +
                "39 30 2D 39 65 61 38 2D 62 30 62 64 34 63 64 66 " +
                "30 65 37 35"
            ).hexToByteArray()

        val snac = assertIs<ParseResult.Ok<SnacPacket>>(SnacPacket.parse(rawSnac)).value
        assertEquals(SnacFamily.BUCP, snac.family)
        assertEquals(0x0007, snac.subtype)
        assertEquals(0, snac.flags)
        assertEquals(1L, snac.requestId)
        assertFalse(snac.hasOptionalTlvs)
        assertFalse(snac.hasMoreReplies)

        val key = assertIs<ParseResult.Ok<ByteArray>>(BucpProtocol.parseChallengeResponse(snac)).value
        assertEquals("d5ebe995-3e0a-4590-9ea8-b0bd4cdf0e75", key.decodeToString())
    }

    @Test
    fun `SNAC flag 0x0001 means MORE_REPLIES_FOLLOW and must NOT skip body bytes`() {
        val payload = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())
        val raw = SnacPacket(
            family = SnacFamily.SSI,
            subtype = 0x0006,
            flags = SnacPacket.FLAG_MORE_REPLIES_FOLLOW,
            requestId = 42L,
            data = payload,
        ).encode()

        val parsed = assertIs<ParseResult.Ok<SnacPacket>>(SnacPacket.parse(raw)).value
        assertTrue(parsed.hasMoreReplies)
        assertFalse(parsed.hasOptionalTlvs)
        assertTrue(parsed.optionalTlvs.isEmpty())
        assertContentEquals(payload, parsed.data)
    }

    @Test
    fun `SNAC flag 0x8000 parses optional LTLV block and preserves both optionalTlvs and body`() {
        val optTlv = Tlv.uShort(0x0001, 0x0004)
        val body = byteArrayOf(0x11, 0x22, 0x33)
        val packet = SnacPacket(
            family = SnacFamily.OSERVICE,
            subtype = 0x0003,
            flags = SnacPacket.FLAG_OPT_TLV_PRESENT or SnacPacket.FLAG_MORE_REPLIES_FOLLOW,
            requestId = 99L,
            data = body,
            optionalTlvs = listOf(optTlv),
        )

        val parsed = assertIs<ParseResult.Ok<SnacPacket>>(SnacPacket.parse(packet.encode())).value
        assertTrue(parsed.hasOptionalTlvs)
        assertTrue(parsed.hasMoreReplies)
        assertEquals(listOf(optTlv), parsed.optionalTlvs)
        assertContentEquals(body, parsed.data)
        assertEquals(packet, parsed)
    }

    @Test
    fun `rejects malformed FLAP, SNAC, and TLV packets safely without crashes`() {
        assertIs<ParseResult.Error>(FlapFrame.decode("2B 01 00 01 00 00".hexToByteArray()))
        assertIs<ParseResult.Error>(FlapFrame.decode("2A 01 00".hexToByteArray()))
        assertIs<ParseResult.Error>(FlapFrame.decode("2A 01 00 01 00 10 AA BB".hexToByteArray()))
        assertFailsWith<IllegalArgumentException> {
            FlapFrame(FlapChannel.SNAC_DATA, 1, ByteArray(FlapFrame.MAX_PAYLOAD_SIZE + 1))
        }

        // SNAC with 0x8000 claiming 20 bytes of LTLV when only 2 bytes follow
        assertIs<ParseResult.Error>(SnacPacket.parse("00 01 00 03 80 00 00 00 00 01 00 14 AA BB".hexToByteArray()))
        // Truncated TLV value
        assertIs<ParseResult.Error>(Tlv.parseAll("00 01 00 0A 41 42".hexToByteArray()))
        // Short TLV does not crash on uShort read
        assertEquals(null, Tlv(0x0001, byteArrayOf(0x01)).asUShortOrNull())
    }

    @Test
    fun `CP1251 and cascade OscarTextCodec handle Cyrillic identically on all platforms`() {
        val text = "Привет, Jimm! Ёё № «О-оу!»"
        val cp1251Bytes = Cp1251Codec.encode(text)
        assertEquals(text, Cp1251Codec.decode(cp1251Bytes))
        // Incoming CP1251 marked as ASCII/null must cascade UTF-8 (fails) -> CP1251 (succeeds)
        assertEquals(text, OscarTextCodec.decodeIncoming(cp1251Bytes, OscarCharset.ASCII))

        // Outgoing Cyrillic must use UTF-16BE (UCS-2BE)
        val (charset, utf16Bytes) = OscarTextCodec.encodeOutgoing(text)
        assertEquals(OscarCharset.UCS2_BE, charset)
        assertEquals(text, Utf16BeCodec.decode(utf16Bytes))
        assertEquals(text, OscarTextCodec.decodeIncoming(utf16Bytes, OscarCharset.UCS2_BE))

        // Incoming UTF-8 without explicit flag decodes cleanly
        assertEquals(text, OscarTextCodec.decodeIncoming(text.encodeToByteArray(), null))
    }

    @Test
    fun `OscarCrypto computes deterministic roasted password and BUCP MD5 digests`() {
        val roasted = OscarCrypto.roastPassword("pass")
        // 'p'(0x70)^0xF3=0x83, 'a'(0x61)^0x26=0x47, 's'(0x73)^0x81=0xF2, 's'(0x73)^0xC4=0xB7
        assertEquals("83 47 F2 B7", roasted.toHexString())

        val key = "1234567890".encodeToByteArray()
        val strong = OscarCrypto.bucpStrongMd5Digest(key, "secret")
        val weak = OscarCrypto.bucpWeakMd5Digest(key, "secret")
        assertEquals(16, strong.size)
        assertEquals(16, weak.size)
        assertFalse(strong.contentEquals(weak))
    }

    @Test
    fun `RedactedPacketTap masks passwords and auth cookies`() {
        val secretCookie = "SUPER_SECRET_COOKIE_VALUE"
        val secretPassword = "MY_SUPER_SECRET_PASSWORD"
        val tap = RedactedPacketTap()

        val loginSnac = BucpProtocol.buildLoginRequest(
            screenName = "100001",
            password = secretPassword,
            authKey = "challenge".encodeToByteArray(),
            requestId = 2L,
        )
        tap.onFrame(PacketDirection.OUTBOUND, FlapFrame(FlapChannel.SNAC_DATA, 2, loginSnac.encode()))

        val bosSignon = BucpProtocol.buildBosCookieSignonPayload(secretCookie.encodeToByteArray())
        tap.onFrame(PacketDirection.OUTBOUND, FlapFrame(FlapChannel.NEW_CONNECTION, 1, bosSignon))

        val combinedLogs = tap.events.joinToString("\n") { it.summary }
        assertFalse(combinedLogs.contains(secretCookie))
        assertFalse(combinedLogs.contains(secretPassword))
        assertTrue(combinedLogs.contains("REDACTED"))
    }

    @Test
    fun `BUCP login response parses BOS redirect and errors cleanly`() {
        val redirectSnac = SnacPacket(
            family = SnacFamily.BUCP,
            subtype = 0x0003,
            data = Tlv.encodeAll(
                listOf(
                    Tlv.utf8(0x0001, "100001"),
                    Tlv.utf8(0x0005, "icq.jimm.online:5193"),
                    Tlv.utf8(0x0006, "cookie-bytes"),
                )
            ),
        )
        val res = assertIs<ParseResult.Ok<BucpLoginResult>>(BucpProtocol.parseLoginResponse(redirectSnac)).value
        val redirect = assertIs<BucpLoginResult.RedirectToBos>(res)
        assertEquals("icq.jimm.online", redirect.bosHost)
        assertEquals(5193, redirect.bosPort)
        assertEquals("cookie-bytes", redirect.authCookie.decodeToString())
        assertFalse(redirect.toString().contains("cookie-bytes"))
    }

    @Test
    fun `FlapWriter wraps uint16 sequence numbers monotonically`() = runTest {
        val written = mutableListOf<FlapFrame>()
        val fakeTransport = object : OscarTransport {
            override val isOpen: Boolean = true
            override val remoteHost: String = "fake"
            override val remotePort: Int = 5193
            override val isTls: Boolean = true
            override suspend fun readFully(buffer: ByteArray, offset: Int, length: Int) = Unit
            override suspend fun writeAll(bytes: ByteArray) {
                val frame = assertIs<ParseResult.Ok<FlapFrame>>(FlapFrame.decode(bytes)).value
                written += frame
            }
            override suspend fun close() = Unit
        }

        val writer = FlapWriter(fakeTransport, this, initialSequence = 0xFFFE)
        writer.sendKeepAlive()
        writer.sendKeepAlive()
        writer.sendKeepAlive()
        writer.close()
        writer.writerJob.join()

        assertEquals(listOf(0xFFFE, 0xFFFF, 0x0000), written.map { it.sequence })
    }
}
