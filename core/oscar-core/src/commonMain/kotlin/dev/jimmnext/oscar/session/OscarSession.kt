package dev.jimmnext.oscar.session

import dev.jimmnext.oscar.auth.BucpLoginResult
import dev.jimmnext.oscar.auth.BucpProtocol
import dev.jimmnext.oscar.auth.ClientIdentity
import dev.jimmnext.oscar.auth.FlapRoastedAuth
import dev.jimmnext.oscar.auth.OServiceSubtype
import dev.jimmnext.oscar.auth.SnacFamily
import dev.jimmnext.oscar.handlers.BuddyPresence
import dev.jimmnext.oscar.handlers.BuddyProtocol
import dev.jimmnext.oscar.handlers.BuddySubtype
import dev.jimmnext.oscar.handlers.FamilyVersion
import dev.jimmnext.oscar.handlers.IcbmProtocol
import dev.jimmnext.oscar.handlers.IcbmServerAck
import dev.jimmnext.oscar.handlers.IcbmSubtype
import dev.jimmnext.oscar.handlers.IncomingIcbmMessage
import dev.jimmnext.oscar.handlers.OServiceProtocol
import dev.jimmnext.oscar.handlers.PresenceStatus
import dev.jimmnext.oscar.handlers.RateChangeEvent
import dev.jimmnext.oscar.handlers.ServiceErrorEvent
import dev.jimmnext.oscar.handlers.SsiProtocol
import dev.jimmnext.oscar.handlers.SsiRoster
import dev.jimmnext.oscar.handlers.SsiRosterAssembler
import dev.jimmnext.oscar.handlers.SsiSubtype
import dev.jimmnext.oscar.handlers.TypingNotification
import dev.jimmnext.oscar.handlers.TypingState
import dev.jimmnext.oscar.protocol.FlapChannel
import dev.jimmnext.oscar.protocol.FlapFrame
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.toHexString
import dev.jimmnext.oscar.transport.AuthMode
import dev.jimmnext.oscar.transport.FlapWriter
import dev.jimmnext.oscar.transport.NoOpPacketTap
import dev.jimmnext.oscar.transport.OscarTransport
import dev.jimmnext.oscar.transport.OscarTransportFactory
import dev.jimmnext.oscar.transport.PacketTap
import dev.jimmnext.oscar.transport.ServerProfile
import dev.jimmnext.oscar.transport.TlsConfig
import dev.jimmnext.oscar.transport.TlsRedirectPolicy
import dev.jimmnext.oscar.transport.readFlapFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/**
 * Возможности, фактически подтверждённые сервером через SNAC 0x0001/0x0003 (AGENTS.md §4.2).
 */
data class ServerCapabilities(
    val families: Set<Int> = emptySet(),
    val versions: Map<Int, Int> = emptyMap(),
) {
    val supportsSsi: Boolean get() = SnacFamily.SSI in families
    val supportsBuddy: Boolean get() = SnacFamily.BUDDY in families
    val supportsIcbm: Boolean get() = SnacFamily.ICBM in families
    val supportsBart: Boolean get() = SnacFamily.BART in families
    val supportsMeta: Boolean get() = SnacFamily.ICQ_META in families
}

sealed class SessionState {
    data object Disconnected : SessionState()
    data object ConnectingAuthorizer : SessionState()
    data object Authenticating : SessionState()
    data class ConnectingBos(val host: String, val port: Int, val tls: Boolean) : SessionState()
    data object NegotiatingBos : SessionState()
    data class Online(val screenName: String, val capabilities: ServerCapabilities) : SessionState()
    data class Failed(val reason: String, val errorCode: Int? = null) : SessionState()
}

sealed class OscarEvent {
    data class ServerCapabilitiesNegotiated(val capabilities: ServerCapabilities) : OscarEvent()
    data class RosterLoaded(val roster: SsiRoster) : OscarEvent()
    data object RosterUpToDate : OscarEvent()
    data class BuddyStatusChanged(val presence: BuddyPresence) : OscarEvent()
    data class MessageReceived(val message: IncomingIcbmMessage) : OscarEvent()
    data class MessageServerAcked(val ack: IcbmServerAck) : OscarEvent()
    data class TypingChanged(val notification: TypingNotification) : OscarEvent()
    data class RateLimitChanged(val event: RateChangeEvent) : OscarEvent()
    data class ServiceError(val error: ServiceErrorEvent) : OscarEvent()
    data class ProtocolWarning(val message: String) : OscarEvent()
}

/**
 * Главная корутинная машина состояний OSCAR-сессии (чистый KMP commonMain).
 * - Поддерживает BUCP MD5 и FLAP Roasted.
 * - Выполняет BOS-редирект, Rate Limiter, SSI (включая фрагментацию 0x0001), Buddy и ICBM.
 * - Строго следует Structured Concurrency (никакого GlobalScope).
 */
class OscarSession(
    private val profile: ServerProfile,
    private val uin: String,
    private val password: String,
    private val transportFactory: OscarTransportFactory,
    private val scope: CoroutineScope,
    private val clockMs: () -> Long,
    private val tap: PacketTap = NoOpPacketTap,
    private val identity: ClientIdentity = ClientIdentity(),
    private val cachedSsiTimestamp: Long = 0L,
    private val cachedSsiItemCount: Int = 0,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Disconnected)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<OscarEvent>(extraBufferCapacity = 128)
    val events: SharedFlow<OscarEvent> = _events.asSharedFlow()

    val rateLimiter = OscarRateLimiter(clockMs = clockMs)

    private val lifecycleMutex = Mutex()
    private val reqIdMutex = Mutex()
    private var nextReqId: Long = 1L

    private var bosTransport: OscarTransport? = null
    private var bosWriter: FlapWriter? = null
    private var readerJob: Job? = null
    private var keepAliveJob: Job? = null

    private val ssiAssembler = SsiRosterAssembler()
    private var negotiatedCapabilities = ServerCapabilities()
    private var bosReadySent = false

    suspend fun connect() {
        lifecycleMutex.withLock {
            disconnectLocked()
            _state.value = SessionState.ConnectingAuthorizer
        }

        try {
            val redirect = authenticateOnAuthorizer() ?: return
            connectAndRunBos(redirect)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _state.value = SessionState.Failed(t.message ?: t::class.simpleName.orEmpty())
            disconnect()
        }
    }

    suspend fun disconnect() {
        lifecycleMutex.withLock {
            disconnectLocked()
            if (_state.value !is SessionState.Failed) {
                _state.value = SessionState.Disconnected
            }
        }
    }

    /**
     * Отправка текстового сообщения (канал 1) с возвратом 8-байтного icbmCookie в hex (для Outbox/ACK).
     */
    suspend fun sendMessage(
        recipientUin: String,
        text: String,
        cookie8Bytes: ByteArray = Random.nextBytes(8),
        storeIfOffline: Boolean = true,
    ): String {
        val reqId = nextRequestId()
        val snac = IcbmProtocol.buildSendTextMessage(recipientUin, text, cookie8Bytes, reqId, storeIfOffline)
        sendRateLimitedSnac(snac)
        return cookie8Bytes.toHexString(separator = "")
    }

    suspend fun sendTyping(recipientUin: String, typingState: TypingState) {
        val snac = IcbmProtocol.buildTypingNotification(recipientUin, typingState, nextRequestId())
        sendRateLimitedSnac(snac)
    }

    suspend fun setStatus(status: PresenceStatus) {
        val snac = OServiceProtocol.buildSetStatus(status.statusFlag, nextRequestId())
        sendRateLimitedSnac(snac)
    }

    private suspend fun sendRateLimitedSnac(packet: SnacPacket) {
        val writer = bosWriter ?: error("BOS session is not connected")
        rateLimiter.acquire(packet.family, packet.subtype)
        writer.sendSnac(packet)
    }

    private suspend fun authenticateOnAuthorizer(): BucpLoginResult.RedirectToBos? {
        val authTransport = transportFactory.connect(
            host = profile.host,
            port = profile.port,
            tls = TlsConfig(enabled = profile.useTls, serverName = profile.host),
            connectTimeoutMs = profile.connectTimeoutMs,
            readTimeoutMs = profile.readTimeoutMs,
        )
        val authWriter = FlapWriter(authTransport, scope, tap = tap)
        try {
            val hello = authTransport.readFlapFrame(tap)
            if (hello is ParseResult.Error) {
                _state.value = SessionState.Failed("Invalid Authorizer HELLO: ${hello.reason}")
                return null
            }

            _state.value = SessionState.Authenticating
            val loginResult: BucpLoginResult = when (profile.authMode) {
                AuthMode.BUCP_MD5 -> performBucpAuth(authTransport, authWriter) ?: return null
                AuthMode.FLAP_ROASTED -> performRoastedAuth(authTransport, authWriter) ?: return null
            }

            return when (loginResult) {
                is BucpLoginResult.AuthError -> {
                    _state.value = SessionState.Failed(
                        reason = "Auth rejected (code=0x${loginResult.errorCode.toString(16)})",
                        errorCode = loginResult.errorCode,
                    )
                    null
                }
                is BucpLoginResult.RedirectToBos -> loginResult
            }
        } finally {
            authWriter.close()
            authTransport.close()
        }
    }

    private suspend fun performBucpAuth(
        transport: OscarTransport,
        writer: FlapWriter,
    ): BucpLoginResult? {
        writer.send(FlapChannel.NEW_CONNECTION, FlapFrame.PROTOCOL_VERSION_1_PAYLOAD)
        writer.sendSnac(BucpProtocol.buildChallengeRequest(uin, nextRequestId()))

        val challengeFrame = transport.readFlapFrame(tap)
        if (challengeFrame !is ParseResult.Ok) {
            _state.value = SessionState.Failed("Failed to read BUCP challenge: $challengeFrame")
            return null
        }
        val challengeSnac = SnacPacket.parse(challengeFrame.value.payload)
        if (challengeSnac !is ParseResult.Ok) {
            _state.value = SessionState.Failed("Failed to parse BUCP challenge SNAC: $challengeSnac")
            return null
        }
        val authKeyRes = BucpProtocol.parseChallengeResponse(challengeSnac.value)
        if (authKeyRes !is ParseResult.Ok) {
            _state.value = SessionState.Failed("Invalid BUCP challenge key: $authKeyRes")
            return null
        }

        writer.sendSnac(
            BucpProtocol.buildLoginRequest(
                screenName = uin,
                password = password,
                authKey = authKeyRes.value,
                requestId = nextRequestId(),
                strongMd5 = true,
                identity = identity,
            )
        )

        val loginFrame = transport.readFlapFrame(tap)
        if (loginFrame !is ParseResult.Ok) {
            _state.value = SessionState.Failed("Failed to read BUCP login response: $loginFrame")
            return null
        }
        val loginSnac = SnacPacket.parse(loginFrame.value.payload)
        if (loginSnac !is ParseResult.Ok) {
            _state.value = SessionState.Failed("Failed to parse BUCP login response SNAC: $loginSnac")
            return null
        }
        val parsed = BucpProtocol.parseLoginResponse(loginSnac.value, defaultPort = profile.port)
        if (parsed !is ParseResult.Ok) {
            _state.value = SessionState.Failed("Invalid BUCP login response: $parsed")
            return null
        }
        return parsed.value
    }

    private suspend fun performRoastedAuth(
        transport: OscarTransport,
        writer: FlapWriter,
    ): BucpLoginResult? {
        val payload = FlapRoastedAuth.buildChannel1LoginPayload(uin, password, identity)
        writer.send(FlapChannel.NEW_CONNECTION, payload)
        val resp = transport.readFlapFrame(tap)
        if (resp !is ParseResult.Ok) {
            _state.value = SessionState.Failed("Failed to read FLAP Roasted response: $resp")
            return null
        }
        val parsed = FlapRoastedAuth.parseChannel4Response(resp.value, defaultPort = profile.port)
        if (parsed !is ParseResult.Ok) {
            _state.value = SessionState.Failed("Invalid FLAP Roasted response: $parsed")
            return null
        }
        return parsed.value
    }

    private suspend fun connectAndRunBos(redirect: BucpLoginResult.RedirectToBos) {
        val useBosTls = when (profile.tlsRedirectPolicy) {
            TlsRedirectPolicy.INHERIT_FROM_PROFILE -> profile.useTls
            TlsRedirectPolicy.PORT_HEURISTIC -> redirect.bosPort == 5193 || redirect.bosPort == 443
            TlsRedirectPolicy.FORCE_TLS -> true
        }
        _state.value = SessionState.ConnectingBos(redirect.bosHost, redirect.bosPort, useBosTls)

        val transport = transportFactory.connect(
            host = redirect.bosHost,
            port = redirect.bosPort,
            tls = TlsConfig(enabled = useBosTls, serverName = redirect.bosHost),
            connectTimeoutMs = profile.connectTimeoutMs,
            readTimeoutMs = profile.readTimeoutMs,
        )
        val writer = FlapWriter(
            transport = transport,
            scope = scope,
            tap = tap,
            onWriteError = { err ->
                _state.value = SessionState.Failed("BOS write failed: ${err.message}")
            },
        )
        lifecycleMutex.withLock {
            bosTransport = transport
            bosWriter = writer
            bosReadySent = false
            ssiAssembler.reset()
        }

        val bosHello = transport.readFlapFrame(tap)
        if (bosHello is ParseResult.Error) {
            _state.value = SessionState.Failed("Invalid BOS HELLO: ${bosHello.reason}")
            disconnect()
            return
        }

        _state.value = SessionState.NegotiatingBos
        writer.send(FlapChannel.NEW_CONNECTION, BucpProtocol.buildBosCookieSignonPayload(redirect.authCookie))

        val effectiveScreenName = redirect.screenName.ifBlank { uin }

        readerJob = scope.launch {
            try {
                while (isActive && transport.isOpen) {
                    val frameRes = transport.readFlapFrame(tap)
                    when (frameRes) {
                        is ParseResult.Error -> {
                            _events.tryEmit(OscarEvent.ProtocolWarning("Malformed FLAP frame: ${frameRes.reason}"))
                            _state.value = SessionState.Failed("FLAP framing error: ${frameRes.reason}")
                            break
                        }
                        is ParseResult.Ok -> handleBosFrame(frameRes.value, effectiveScreenName)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (_state.value !is SessionState.Disconnected) {
                    _state.value = SessionState.Failed("BOS connection closed: ${t.message}")
                }
            }
        }

        if (profile.keepAliveSec > 0L) {
            keepAliveJob = scope.launch {
                while (isActive) {
                    delay(profile.keepAliveSec * 1000L)
                    writer.sendKeepAlive()
                }
            }
        }
    }

    private suspend fun handleBosFrame(frame: FlapFrame, screenName: String) {
        when (frame.channel) {
            FlapChannel.SNAC_DATA -> {
                when (val snacRes = SnacPacket.parse(frame.payload)) {
                    is ParseResult.Error -> _events.tryEmit(OscarEvent.ProtocolWarning("SNAC parse error: ${snacRes.reason}"))
                    is ParseResult.Ok -> handleBosSnac(snacRes.value, screenName)
                }
            }
            FlapChannel.CLOSE_CONNECTION -> {
                _state.value = SessionState.Failed("Server closed BOS connection (FLAP channel 0x04)")
            }
            FlapChannel.KEEP_ALIVE -> Unit
            else -> Unit
        }
    }

    private suspend fun handleBosSnac(snac: SnacPacket, screenName: String) {
        if (snac.subtype == OServiceSubtype.ERROR) {
            when (val err = OServiceProtocol.parseServiceError(snac)) {
                is ParseResult.Ok -> _events.tryEmit(OscarEvent.ServiceError(err.value))
                is ParseResult.Error -> _events.tryEmit(OscarEvent.ProtocolWarning(err.reason))
            }
            return
        }

        when (snac.family) {
            SnacFamily.OSERVICE -> handleOServiceSnac(snac, screenName)
            SnacFamily.SSI -> handleSsiSnac(snac)
            SnacFamily.BUDDY -> handleBuddySnac(snac)
            SnacFamily.ICBM -> handleIcbmSnac(snac)
        }
    }

    private suspend fun handleOServiceSnac(snac: SnacPacket, screenName: String) {
        val writer = bosWriter ?: return
        when (snac.subtype) {
            OServiceSubtype.HOST_ONLINE -> {
                val famRes = BucpProtocol.parseHostOnlineFamilies(snac)
                if (famRes is ParseResult.Ok) {
                    negotiatedCapabilities = negotiatedCapabilities.copy(families = famRes.value.toSet())
                    writer.sendSnac(OServiceProtocol.buildClientVersions(famRes.value, nextRequestId()))
                } else if (famRes is ParseResult.Error) {
                    _events.tryEmit(OscarEvent.ProtocolWarning(famRes.reason))
                }
            }
            OServiceSubtype.HOST_VERSIONS -> {
                val verRes = OServiceProtocol.parseHostVersions(snac)
                if (verRes is ParseResult.Ok) {
                    negotiatedCapabilities = negotiatedCapabilities.copy(versions = verRes.value)
                    _events.tryEmit(OscarEvent.ServerCapabilitiesNegotiated(negotiatedCapabilities))
                    writer.sendSnac(OServiceProtocol.buildRateParamsQuery(nextRequestId()))
                } else if (verRes is ParseResult.Error) {
                    _events.tryEmit(OscarEvent.ProtocolWarning(verRes.reason))
                }
            }
            OServiceSubtype.RATE_PARAMS_REPLY -> {
                val rateRes = OServiceProtocol.parseRateParamsReply(snac)
                if (rateRes is ParseResult.Ok) {
                    val info = rateRes.value
                    rateLimiter.configure(info)
                    writer.sendSnac(OServiceProtocol.buildRateAck(info.classes.map { it.classId }, nextRequestId()))
                    completeBosNegotiation(screenName)
                } else if (rateRes is ParseResult.Error) {
                    _events.tryEmit(OscarEvent.ProtocolWarning(rateRes.reason))
                    completeBosNegotiation(screenName)
                }
            }
            OServiceSubtype.RATE_PARAM_CHANGE -> {
                val chRes = OServiceProtocol.parseRateParamChange(snac)
                if (chRes is ParseResult.Ok) {
                    rateLimiter.updateClass(chRes.value.params)
                    _events.tryEmit(OscarEvent.RateLimitChanged(chRes.value))
                }
            }
        }
    }

    private suspend fun completeBosNegotiation(screenName: String) {
        if (bosReadySent) return
        bosReadySent = true

        // 1. Запрашиваем права и ростер SSI (если поддержано сервером)
        if (negotiatedCapabilities.supportsSsi) {
            sendRateLimitedSnac(SsiProtocol.buildRightsQuery(nextRequestId()))
            if (cachedSsiTimestamp > 0L && cachedSsiItemCount > 0) {
                sendRateLimitedSnac(
                    SsiProtocol.buildRosterCheckout(cachedSsiTimestamp, cachedSsiItemCount, nextRequestId())
                )
            } else {
                sendRateLimitedSnac(SsiProtocol.buildRosterRequest(nextRequestId()))
            }
            sendRateLimitedSnac(SsiProtocol.buildActivate(nextRequestId()))
        }

        // 2. Buddy rights + ICBM params
        if (negotiatedCapabilities.supportsBuddy) {
            sendRateLimitedSnac(BuddyProtocol.buildRightsQuery(nextRequestId()))
        }
        if (negotiatedCapabilities.supportsIcbm) {
            sendRateLimitedSnac(IcbmProtocol.buildParamsQuery(nextRequestId()))
            sendRateLimitedSnac(IcbmProtocol.buildSetParams(nextRequestId()))
        }

        // 3. Сообщаем серверу ClientOnline (Client Ready) по согласованным семействам
        val readyFamilies = negotiatedCapabilities.families.mapNotNull { fam ->
            val ver = negotiatedCapabilities.versions[fam] ?: OServiceProtocol.SUPPORTED_CLIENT_VERSIONS[fam]
            ver?.let { FamilyVersion(fam, it) }
        }
        sendRateLimitedSnac(OServiceProtocol.buildClientOnline(readyFamilies, nextRequestId()))

        // 4. Забираем оффлайн-сообщения
        if (negotiatedCapabilities.supportsIcbm) {
            sendRateLimitedSnac(IcbmProtocol.buildRetrieveOfflineMessages(nextRequestId()))
        }

        _state.value = SessionState.Online(screenName, negotiatedCapabilities)
    }

    private fun handleSsiSnac(snac: SnacPacket) {
        when (snac.subtype) {
            SsiSubtype.ROSTER_REPLY -> {
                when (val assembled = ssiAssembler.feed(snac)) {
                    is ParseResult.Ok -> assembled.value?.let { roster ->
                        _events.tryEmit(OscarEvent.RosterLoaded(roster))
                    }
                    is ParseResult.Error -> _events.tryEmit(OscarEvent.ProtocolWarning(assembled.reason))
                }
            }
            SsiSubtype.ROSTER_UP_TO_DATE -> _events.tryEmit(OscarEvent.RosterUpToDate)
        }
    }

    private fun handleBuddySnac(snac: SnacPacket) {
        when (snac.subtype) {
            BuddySubtype.BUDDY_ARRIVED -> {
                when (val res = BuddyProtocol.parseBuddyArrived(snac)) {
                    is ParseResult.Ok -> _events.tryEmit(OscarEvent.BuddyStatusChanged(res.value))
                    is ParseResult.Error -> _events.tryEmit(OscarEvent.ProtocolWarning(res.reason))
                }
            }
            BuddySubtype.BUDDY_DEPARTED -> {
                when (val res = BuddyProtocol.parseBuddyDeparted(snac)) {
                    is ParseResult.Ok -> _events.tryEmit(OscarEvent.BuddyStatusChanged(res.value))
                    is ParseResult.Error -> _events.tryEmit(OscarEvent.ProtocolWarning(res.reason))
                }
            }
        }
    }

    private fun handleIcbmSnac(snac: SnacPacket) {
        when (snac.subtype) {
            IcbmSubtype.INCOMING_MESSAGE -> {
                when (val res = IcbmProtocol.parseIncomingMessage(snac)) {
                    is ParseResult.Ok -> _events.tryEmit(OscarEvent.MessageReceived(res.value))
                    is ParseResult.Error -> _events.tryEmit(OscarEvent.ProtocolWarning(res.reason))
                }
            }
            IcbmSubtype.SERVER_ACK -> {
                when (val res = IcbmProtocol.parseServerAck(snac)) {
                    is ParseResult.Ok -> _events.tryEmit(OscarEvent.MessageServerAcked(res.value))
                    is ParseResult.Error -> _events.tryEmit(OscarEvent.ProtocolWarning(res.reason))
                }
            }
            IcbmSubtype.CLIENT_EVENT_MTN -> {
                when (val res = IcbmProtocol.parseTypingNotification(snac)) {
                    is ParseResult.Ok -> _events.tryEmit(OscarEvent.TypingChanged(res.value))
                    is ParseResult.Error -> _events.tryEmit(OscarEvent.ProtocolWarning(res.reason))
                }
            }
        }
    }

    private suspend fun nextRequestId(): Long = reqIdMutex.withLock {
        val current = nextReqId
        nextReqId = (nextReqId + 1L) and 0xFFFF_FFFFL
        if (nextReqId == 0L) nextReqId = 1L
        current
    }

    private suspend fun disconnectLocked() {
        keepAliveJob?.cancel()
        keepAliveJob = null
        readerJob?.cancel()
        readerJob = null
        bosWriter?.close()
        bosWriter = null
        bosTransport?.close()
        bosTransport = null
    }
}
