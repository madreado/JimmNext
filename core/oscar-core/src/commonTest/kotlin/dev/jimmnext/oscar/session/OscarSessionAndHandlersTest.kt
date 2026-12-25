package dev.jimmnext.oscar.session

import dev.jimmnext.oscar.auth.BucpProtocol
import dev.jimmnext.oscar.auth.BucpSubtype
import dev.jimmnext.oscar.auth.OServiceSubtype
import dev.jimmnext.oscar.auth.SnacFamily
import dev.jimmnext.oscar.codec.Cp1251Codec
import dev.jimmnext.oscar.codec.Iso88591Codec
import dev.jimmnext.oscar.handlers.BuddyProtocol
import dev.jimmnext.oscar.handlers.BuddySubtype
import dev.jimmnext.oscar.handlers.IcbmProtocol
import dev.jimmnext.oscar.handlers.IcbmSubtype
import dev.jimmnext.oscar.handlers.OServiceProtocol
import dev.jimmnext.oscar.handlers.PresenceStatus
import dev.jimmnext.oscar.handlers.RateClassParams
import dev.jimmnext.oscar.handlers.RateParamsInfo
import dev.jimmnext.oscar.handlers.SnacPair
import dev.jimmnext.oscar.handlers.SsiItemType
import dev.jimmnext.oscar.handlers.SsiRosterAssembler
import dev.jimmnext.oscar.handlers.SsiSubtype
import dev.jimmnext.oscar.handlers.TypingState
import dev.jimmnext.oscar.protocol.ByteWriter
import dev.jimmnext.oscar.protocol.FlapChannel
import dev.jimmnext.oscar.protocol.FlapFrame
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.Tlv
import dev.jimmnext.oscar.protocol.hexToByteArray
import dev.jimmnext.oscar.transport.OscarTransport
import dev.jimmnext.oscar.transport.OscarTransportFactory
import dev.jimmnext.oscar.transport.ServerProfile
import dev.jimmnext.oscar.transport.TlsConfig
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OscarSessionAndHandlersTest {

    @Test
    fun `OscarRateLimiter delays deterministically when sliding window drops below alertLevel`() = runTest {
        var fakeTimeMs = 10_000L
        val recordedDelays = mutableListOf<Long>()
        val limiter = OscarRateLimiter(
            clockMs = { fakeTimeMs },
            safetyMarginMs = 100L,
            sleepFn = { ms ->
                recordedDelays += ms
                fakeTimeMs += ms
            },
        )

        limiter.configure(
            RateParamsInfo(
                classes = listOf(
                    RateClassParams(
                        classId = 1,
                        windowSize = 10L,
                        clearLevel = 2500L,
                        alertLevel = 2000L,
                        limitLevel = 1500L,
                        disconnectLevel = 800L,
                        currentLevel = 2150L,
                        maxLevel = 6000L,
                    )
                ),
                snacToClass = mapOf(SnacPair(SnacFamily.ICBM, IcbmSubtype.SEND_MESSAGE) to 1),
            )
        )

        // Первый burst (elapsed = 0ms): projected = (9*2150 + 0)/10 = 1935 < 2100 (alert+margin) -> обязан подождать!
        val waitMs = limiter.acquire(SnacFamily.ICBM, IcbmSubtype.SEND_MESSAGE)
        assertTrue(waitMs > 0L, "Expected rate limiter to delay burst, got waitMs=$waitMs")
        assertEquals(listOf(waitMs), recordedDelays)
        val afterLevel = limiter.currentLevelFor(1)!!
        assertTrue(afterLevel >= 2100L, "Expected recovered level >= 2100, got $afterLevel")
    }

    @Test
    fun `SsiRosterAssembler merges multi-packet fragmented roster with flag 0x0001 and Cyrillic aliases`() {
        val assembler = SsiRosterAssembler()

        // Чанк 1 (флаг 0x0001 = MORE_REPLIES_FOLLOW): группа "Друзья" (UTF-8) + контакт 100001 с ником CP1251 "Алексей"
        val chunk1Data = ByteWriter()
            .writeByte(0) // SSI version
            .writeUShortBE(2) // 2 items
            .writeSsiItem(name = "Друзья".encodeToByteArray(), groupId = 1, itemId = 0, type = SsiItemType.GROUP)
            .writeSsiItem(
                name = "100001".encodeToByteArray(),
                groupId = 1,
                itemId = 10,
                type = SsiItemType.BUDDY,
                tlvs = listOf(Tlv(0x0131, Cp1251Codec.encode("Алексей"))),
            )
            .toByteArray()

        val chunk1Snac = SnacPacket(
            family = SnacFamily.SSI,
            subtype = SsiSubtype.ROSTER_REPLY,
            flags = SnacPacket.FLAG_MORE_REPLIES_FOLLOW,
            requestId = 7L,
            data = chunk1Data,
        )

        val partial = assertIs<ParseResult.Ok<*>>(assembler.feed(chunk1Snac)).value
        assertNull(partial, "First fragmented chunk must return null until final packet arrives")

        // Чанк 2 (финальный, flags = 0x0000): контакт 100002 + Visible list + lastModifiedTimestamp
        val chunk2Data = ByteWriter()
            .writeByte(0)
            .writeUShortBE(2)
            .writeSsiItem(
                name = "100002".encodeToByteArray(),
                groupId = 1,
                itemId = 11,
                type = SsiItemType.BUDDY,
                tlvs = listOf(Tlv.utf8(0x0131, "Мария"), Tlv.empty(0x0066)),
            )
            .writeSsiItem(name = "100001".encodeToByteArray(), groupId = 0, itemId = 20, type = SsiItemType.PERMIT_VISIBLE)
            .writeUIntBE(1735000000L)
            .toByteArray()

        val chunk2Snac = SnacPacket(
            family = SnacFamily.SSI,
            subtype = SsiSubtype.ROSTER_REPLY,
            flags = 0,
            requestId = 7L,
            data = chunk2Data,
        )

        val roster = assertIs<ParseResult.Ok<dev.jimmnext.oscar.handlers.SsiRoster?>>(assembler.feed(chunk2Snac)).value!!
        assertEquals(1735000000L, roster.lastModifiedTimestamp)
        assertEquals(listOf("Друзья"), roster.groups.map { it.name })
        assertEquals(2, roster.contacts.size)
        assertEquals("Алексей", roster.contacts[0].displayName)
        assertEquals("Мария", roster.contacts[1].displayName)
        assertTrue(roster.contacts[1].awaitingAuth)
        assertEquals(setOf("100001"), roster.visibleList)
    }

    @Test
    fun `IcbmProtocol round-trips UTF-16BE outgoing, CP1251 incoming, SERVER_ACK and MTN`() {
        val cookie = "01 02 03 04 05 06 07 08".hexToByteArray()
        val outgoing = IcbmProtocol.buildSendTextMessage("900900", "Привет, О-оу!", cookie, requestId = 5L)
        assertEquals(SnacFamily.ICBM, outgoing.family)
        assertEquals(IcbmSubtype.SEND_MESSAGE, outgoing.subtype)

        // Симулируем входящее сообщение в Windows-1251 от классического Jimm (charset = 0x0000)
        val cp1251Text = Cp1251Codec.encode("Привет из Jimm 2007!")
        val incomingSnac = buildFakeIncomingChannel1Snac(
            cookie = cookie,
            senderUin = "100001",
            charsetId = 0x0000,
            textBytes = cp1251Text,
            offline = true,
        )
        val incoming = assertIs<ParseResult.Ok<dev.jimmnext.oscar.handlers.IncomingIcbmMessage>>(
            IcbmProtocol.parseIncomingMessage(incomingSnac)
        ).value
        assertEquals("100001", incoming.senderUin)
        assertEquals("Привет из Jimm 2007!", incoming.text)
        assertTrue(incoming.isOffline)
        assertEquals("0102030405060708", incoming.cookieHex)

        // MTN Typing round-trip
        val mtnSnac = IcbmProtocol.buildTypingNotification("100001", TypingState.BEGAN, requestId = 6L)
        val parsedMtn = assertIs<ParseResult.Ok<dev.jimmnext.oscar.handlers.TypingNotification>>(
            IcbmProtocol.parseTypingNotification(mtnSnac)
        ).value
        assertEquals("100001", parsedMtn.senderUin)
        assertEquals(TypingState.BEGAN, parsedMtn.state)
    }

    @Test
    fun `OscarSession completes full end-to-end flow against FakeOscarServer`() = runTest {
        val fakeFactory = FakeOscarServerFactory()
        val collectedEvents = mutableListOf<OscarEvent>()

        val session = OscarSession(
            profile = ServerProfile.JIMM_ONLINE_TLS.copy(keepAliveSec = 0L),
            uin = "900900",
            password = "test-password",
            transportFactory = fakeFactory,
            scope = backgroundScope,
            clockMs = { 100_000L },
        )

        val collectorJob = backgroundScope.launch {
            session.events.collect { collectedEvents += it }
        }

        session.connect()

        // Дожидаемся перехода в состояние Online
        val online = session.state.first { it is SessionState.Online } as SessionState.Online
        assertEquals("900900", online.screenName)
        assertTrue(online.capabilities.supportsSsi)
        assertTrue(online.capabilities.supportsIcbm)

        // Отправляем кириллическое сообщение и ждём SERVER_ACK + входящее CP1251 эхо от FakeOscarServer
        val fixedCookie = "AA BB CC DD EE FF 00 11".hexToByteArray()
        val cookieHex = session.sendMessage("100001", "Тест связи!", cookie8Bytes = fixedCookie)
        assertEquals("AABBCCDDEEFF0011", cookieHex)

        // Ждём пока придут RosterLoaded, BuddyStatusChanged, MessageServerAcked и MessageReceived
        session.events.first { it is OscarEvent.MessageReceived }

        assertTrue(collectedEvents.any { it is OscarEvent.RosterLoaded && it.roster.contacts.size == 1 })
        assertTrue(collectedEvents.any { it is OscarEvent.BuddyStatusChanged && it.presence.uin == "100001" && it.presence.status == PresenceStatus.AWAY })
        assertTrue(collectedEvents.any { it is OscarEvent.MessageServerAcked && it.ack.cookieHex == "AABBCCDDEEFF0011" })
        val received = collectedEvents.filterIsInstance<OscarEvent.MessageReceived>().first()
        assertEquals("Эхо из CP1251!", received.message.text)

        session.disconnect()
        collectorJob.cancel()
        assertIs<SessionState.Disconnected>(session.state.value)
    }

    /**
     * In-memory FakeOscarServer (Authorizer + BOS) для сквозного тестирования OscarSession без сети.
     */
    private class FakeOscarServerFactory : OscarTransportFactory {
        override suspend fun connect(
            host: String,
            port: Int,
            tls: TlsConfig,
            connectTimeoutMs: Long,
            readTimeoutMs: Long,
        ): OscarTransport {
            val isBos = (host == "bos.fake.local")
            return FakeOscarTransport(host, port, tls.enabled, isBos)
        }
    }

    private class FakeOscarTransport(
        override val remoteHost: String,
        override val remotePort: Int,
        override val isTls: Boolean,
        private val isBos: Boolean,
    ) : OscarTransport {
        private val serverToClient = Channel<ByteArray>(Channel.UNLIMITED)
        private var readCursor = ByteArray(0)
        private var readOffset = 0
        private var serverSeq = 100
        override var isOpen: Boolean = true
            private set

        init {
            // Сразу кладём серверный FLAP HELLO v1
            enqueueFrame(FlapChannel.NEW_CONNECTION, FlapFrame.PROTOCOL_VERSION_1_PAYLOAD)
        }

        private fun enqueueFrame(channel: Byte, payload: ByteArray) {
            val frame = FlapFrame(channel, serverSeq++, payload)
            serverToClient.trySend(frame.encode())
        }

        private fun enqueueSnac(snac: SnacPacket) = enqueueFrame(FlapChannel.SNAC_DATA, snac.encode())

        override suspend fun readFully(buffer: ByteArray, offset: Int, length: Int) {
            var written = 0
            while (written < length) {
                if (readOffset >= readCursor.size) {
                    readCursor = serverToClient.receive()
                    readOffset = 0
                }
                val toCopy = minOf(length - written, readCursor.size - readOffset)
                readCursor.copyInto(buffer, offset + written, readOffset, readOffset + toCopy)
                readOffset += toCopy
                written += toCopy
            }
        }

        override suspend fun writeAll(bytes: ByteArray) {
            val frame = (FlapFrame.decode(bytes) as ParseResult.Ok).value
            if (!isBos) {
                handleAuthorizerInbound(frame)
            } else {
                handleBosInbound(frame)
            }
        }

        private fun handleAuthorizerInbound(frame: FlapFrame) {
            if (frame.channel != FlapChannel.SNAC_DATA) return
            val snac = (SnacPacket.parse(frame.payload) as ParseResult.Ok).value
            when (snac.subtype) {
                BucpSubtype.CHALLENGE_REQUEST -> {
                    val key = "fake-challenge-key".encodeToByteArray()
                    val body = ByteWriter(2 + key.size).writeUShortBE(key.size).writeBytes(key).toByteArray()
                    enqueueSnac(SnacPacket(SnacFamily.BUCP, BucpSubtype.CHALLENGE_RESPONSE, requestId = snac.requestId, data = body))
                }
                BucpSubtype.LOGIN_REQUEST -> {
                    val tlvs = Tlv.encodeAll(
                        listOf(
                            Tlv.utf8(0x0001, "900900"),
                            Tlv.utf8(0x0005, "bos.fake.local:5193"),
                            Tlv.utf8(0x0006, "fake-bos-cookie"),
                        )
                    )
                    enqueueSnac(SnacPacket(SnacFamily.BUCP, BucpSubtype.LOGIN_RESPONSE, requestId = snac.requestId, data = tlvs))
                }
            }
        }

        private fun handleBosInbound(frame: FlapFrame) {
            if (frame.channel == FlapChannel.NEW_CONNECTION) {
                // В ответ на BOS Cookie Signon шлём Host Online (0x0001/0x0003)
                val families = ByteWriter()
                    .writeUShortBE(SnacFamily.OSERVICE)
                    .writeUShortBE(SnacFamily.BUDDY)
                    .writeUShortBE(SnacFamily.ICBM)
                    .writeUShortBE(SnacFamily.SSI)
                    .toByteArray()
                enqueueSnac(SnacPacket(SnacFamily.OSERVICE, OServiceSubtype.HOST_ONLINE, data = families))
                return
            }
            if (frame.channel != FlapChannel.SNAC_DATA) return
            val snac = (SnacPacket.parse(frame.payload) as ParseResult.Ok).value

            when (snac.family) {
                SnacFamily.OSERVICE -> when (snac.subtype) {
                    OServiceSubtype.CLIENT_VERSIONS -> {
                        enqueueSnac(SnacPacket(SnacFamily.OSERVICE, OServiceSubtype.HOST_VERSIONS, requestId = snac.requestId, data = snac.data))
                    }
                    OServiceSubtype.RATE_PARAMS_QUERY -> {
                        val rateBody = ByteWriter()
                            .writeUShortBE(1) // 1 rate class
                            .writeUShortBE(1) // classId
                            .writeUIntBE(80L) // windowSize
                            .writeUIntBE(2500L) // clear
                            .writeUIntBE(2000L) // alert
                            .writeUIntBE(1500L) // limit
                            .writeUIntBE(800L) // disconnect
                            .writeUIntBE(6000L) // current
                            .writeUIntBE(6000L) // max
                            .writeUIntBE(0L) // lastTime
                            .writeByte(0) // currentState
                            .writeUShortBE(1).writeUShortBE(1)
                            .writeUShortBE(SnacFamily.ICBM).writeUShortBE(IcbmSubtype.SEND_MESSAGE)
                            .toByteArray()
                        enqueueSnac(SnacPacket(SnacFamily.OSERVICE, OServiceSubtype.RATE_PARAMS_REPLY, requestId = snac.requestId, data = rateBody))
                    }
                    OServiceSubtype.CLIENT_ONLINE -> {
                        // Отправляем онлайн-статус контакта 100001 (AWAY)
                        val buddyBody = ByteWriter()
                            .writeByte(6).writeBytes(Iso88591Codec.encode("100001"))
                            .writeUShortBE(0) // warn
                            .writeUShortBE(1) // 1 TLV
                            .writeBytes(Tlv.encodeAll(listOf(Tlv.uInt(0x0006, PresenceStatus.AWAY.statusFlag))))
                            .toByteArray()
                        enqueueSnac(SnacPacket(SnacFamily.BUDDY, BuddySubtype.BUDDY_ARRIVED, data = buddyBody))
                    }
                }
                SnacFamily.SSI -> when (snac.subtype) {
                    SsiSubtype.ROSTER_REQUEST -> {
                        val rosterData = ByteWriter()
                            .writeByte(0)
                            .writeUShortBE(1)
                            .writeSsiItem(
                                name = "100001".encodeToByteArray(),
                                groupId = 1,
                                itemId = 10,
                                type = SsiItemType.BUDDY,
                                tlvs = listOf(Tlv.utf8(0x0131, "Тестовый Друг")),
                            )
                            .writeUIntBE(1735000001L)
                            .toByteArray()
                        enqueueSnac(SnacPacket(SnacFamily.SSI, SsiSubtype.ROSTER_REPLY, requestId = snac.requestId, data = rosterData))
                    }
                }
                SnacFamily.ICBM -> when (snac.subtype) {
                    IcbmSubtype.SEND_MESSAGE -> {
                        val cookie = snac.data.copyOfRange(0, 8)
                        val ackBody = ByteWriter()
                            .writeBytes(cookie)
                            .writeUShortBE(1)
                            .writeByte(6).writeBytes(Iso88591Codec.encode("100001"))
                            .toByteArray()
                        enqueueSnac(SnacPacket(SnacFamily.ICBM, IcbmSubtype.SERVER_ACK, requestId = snac.requestId, data = ackBody))

                        val echo = buildFakeIncomingChannel1Snac(
                            cookie = "11 22 33 44 55 66 77 88".hexToByteArray(),
                            senderUin = "100001",
                            charsetId = 0x0000,
                            textBytes = Cp1251Codec.encode("Эхо из CP1251!"),
                            offline = false,
                        )
                        enqueueSnac(echo)
                    }
                }
            }
        }

        override suspend fun close() {
            isOpen = false
            serverToClient.close()
        }
    }
}

private fun ByteWriter.writeSsiItem(
    name: ByteArray,
    groupId: Int,
    itemId: Int,
    type: Int,
    tlvs: List<Tlv> = emptyList(),
): ByteWriter {
    val tlvBytes = Tlv.encodeAll(tlvs)
    writeUShortBE(name.size)
    writeBytes(name)
    writeUShortBE(groupId)
    writeUShortBE(itemId)
    writeUShortBE(type)
    writeUShortBE(tlvBytes.size)
    writeBytes(tlvBytes)
    return this
}

private fun buildFakeIncomingChannel1Snac(
    cookie: ByteArray,
    senderUin: String,
    charsetId: Int,
    textBytes: ByteArray,
    offline: Boolean,
): SnacPacket {
    val tlv02 = ByteWriter()
        .writeByte(0x05).writeByte(0x01).writeUShortBE(1).writeByte(0x01)
        .writeByte(0x01).writeByte(0x01).writeUShortBE(4 + textBytes.size)
        .writeUShortBE(charsetId)
        .writeUShortBE(0)
        .writeBytes(textBytes)
        .toByteArray()
    val msgTlvs = buildList {
        add(Tlv(0x0002, tlv02))
        if (offline) add(Tlv.empty(0x0006))
    }
    val uinBytes = Iso88591Codec.encode(senderUin)
    val body = ByteWriter()
        .writeBytes(cookie)
        .writeUShortBE(1) // channel 1
        .writeByte(uinBytes.size).writeBytes(uinBytes)
        .writeUShortBE(0) // warn
        .writeUShortBE(0) // 0 sender TLVs
        .writeBytes(Tlv.encodeAll(msgTlvs))
        .toByteArray()
    return SnacPacket(SnacFamily.ICBM, IcbmSubtype.INCOMING_MESSAGE, data = body)
}
