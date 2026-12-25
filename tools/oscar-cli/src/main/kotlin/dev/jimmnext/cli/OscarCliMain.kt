package dev.jimmnext.cli

import dev.jimmnext.oscar.auth.BucpLoginResult
import dev.jimmnext.oscar.auth.BucpProtocol
import dev.jimmnext.oscar.protocol.FlapChannel
import dev.jimmnext.oscar.protocol.FlapFrame
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.toHexString
import dev.jimmnext.oscar.transport.FlapWriter
import dev.jimmnext.oscar.transport.RedactedPacketTap
import dev.jimmnext.oscar.transport.ServerProfile
import dev.jimmnext.oscar.transport.TlsConfig
import dev.jimmnext.oscar.transport.TlsRedirectPolicy
import dev.jimmnext.oscar.transport.readFlapFrame
import dev.jimmnext.platform.createPlatformOscarTransportFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking

/**
 * Консольная утилита Protocol Discovery и отладки ядра oscar-core с ПК.
 *
 * Режимы:
 *   probe    [--host icq.jimm.online] [--port 5193] [--plain]
 *            Безопасный зонд без реального логина: FLAP HELLO + BUCP Challenge Request.
 *   discover [--host icq.jimm.online] [--port 5193] [--plain]
 *            Полный BUCP вход и снятие SNAC 0x0001/0x0003 (Host Online families).
 *            Учётные данные передаются ТОЛЬКО через переменные окружения OSCAR_UIN и OSCAR_PASSWORD.
 */
fun main(args: Array<String>) = runBlocking {
    val mode = args.firstOrNull() ?: "probe"
    var host = ServerProfile.JIMM_ONLINE_TLS.host
    var port = ServerProfile.JIMM_ONLINE_TLS.port
    var useTls = true

    var i = 1
    while (i < args.size) {
        when (args[i]) {
            "--host" -> host = args.getOrNull(++i) ?: host
            "--port" -> port = args.getOrNull(++i)?.toIntOrNull() ?: port
            "--plain" -> useTls = false
            "--tls" -> useTls = true
        }
        i++
    }

    val profile = ServerProfile(name = "CLI", host = host, port = port, useTls = useTls)
    val factory = createPlatformOscarTransportFactory()
    val tap = RedactedPacketTap { ev ->
        println("[${ev.direction}] ch=0x${(ev.channel.toInt() and 0xFF).toString(16)} seq=${ev.sequence} (${ev.totalBytes}B) ${ev.summary}")
    }

    println("=== JimmNext oscar-cli ($mode) -> ${profile.host}:${profile.port} tls=${profile.useTls} ===")

    val transport = factory.connect(
        host = profile.host,
        port = profile.port,
        tls = TlsConfig(enabled = profile.useTls, serverName = profile.host),
        connectTimeoutMs = profile.connectTimeoutMs,
        readTimeoutMs = 10_000L,
    )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    try {
        val hello = transport.readFlapFrame(tap)
        println("Authorizer HELLO: $hello")

        val writer = FlapWriter(transport, scope, tap = tap)
        writer.send(FlapChannel.NEW_CONNECTION, FlapFrame.PROTOCOL_VERSION_1_PAYLOAD)

        val uin = if (mode == "discover") {
            System.getenv("OSCAR_UIN")?.takeIf { it.isNotBlank() }
                ?: error("Set OSCAR_UIN and OSCAR_PASSWORD environment variables for 'discover' mode")
        } else {
            "123456789"
        }

        writer.sendSnac(BucpProtocol.buildChallengeRequest(uin, requestId = 1L))
        val challengeFrame = transport.readFlapFrame(tap)
        if (challengeFrame !is ParseResult.Ok) {
            error("Failed to read challenge frame: $challengeFrame")
        }
        val challengeSnac = SnacPacket.parse(challengeFrame.value.payload)
        if (challengeSnac !is ParseResult.Ok) {
            error("Failed to parse challenge SNAC: $challengeSnac")
        }
        val authKeyResult = BucpProtocol.parseChallengeResponse(challengeSnac.value)
        if (authKeyResult !is ParseResult.Ok) {
            error("Failed to parse BUCP auth key: $authKeyResult")
        }
        val authKey = authKeyResult.value
        println("BUCP Challenge OK: keyLen=${authKey.size} bytes, hex=${authKey.toHexString()}")

        if (mode != "discover") {
            println("Probe completed successfully (no credentials sent).")
            writer.close()
            return@runBlocking
        }

        val password = System.getenv("OSCAR_PASSWORD")?.takeIf { it.isNotBlank() }
            ?: error("Set OSCAR_PASSWORD environment variable for 'discover' mode")

        writer.sendSnac(BucpProtocol.buildLoginRequest(uin, password, authKey, requestId = 2L))
        val loginFrame = transport.readFlapFrame(tap) as? ParseResult.Ok
            ?: error("Failed to read login response frame")
        val loginSnac = SnacPacket.parse(loginFrame.value.payload) as? ParseResult.Ok
            ?: error("Failed to parse login response SNAC")
        val loginResult = BucpProtocol.parseLoginResponse(loginSnac.value, defaultPort = profile.port) as? ParseResult.Ok
            ?: error("Failed to parse BUCP login response")

        writer.close()
        transport.close()

        when (val res = loginResult.value) {
            is BucpLoginResult.AuthError -> {
                println("Auth error code=0x${res.errorCode.toString(16)} url=${res.errorUrl}")
                return@runBlocking
            }
            is BucpLoginResult.RedirectToBos -> {
                println("BOS Redirect received: ${res.bosHost}:${res.bosPort} (cookie redacted)")
                val bosTls = when (profile.tlsRedirectPolicy) {
                    TlsRedirectPolicy.INHERIT_FROM_PROFILE -> profile.useTls
                    TlsRedirectPolicy.PORT_HEURISTIC -> res.bosPort == 5193 || res.bosPort == 443
                    TlsRedirectPolicy.FORCE_TLS -> true
                }
                val bosTransport = factory.connect(
                    host = res.bosHost,
                    port = res.bosPort,
                    tls = TlsConfig(enabled = bosTls, serverName = res.bosHost),
                    connectTimeoutMs = profile.connectTimeoutMs,
                    readTimeoutMs = 10_000L,
                )
                try {
                    val bosHello = bosTransport.readFlapFrame(tap)
                    println("BOS HELLO: $bosHello")
                    val bosWriter = FlapWriter(bosTransport, scope, tap = tap)
                    bosWriter.send(FlapChannel.NEW_CONNECTION, BucpProtocol.buildBosCookieSignonPayload(res.authCookie))
                    val hostOnlineFrame = bosTransport.readFlapFrame(tap) as? ParseResult.Ok
                        ?: error("Failed to read BOS Host Online")
                    val hostOnlineSnac = SnacPacket.parse(hostOnlineFrame.value.payload) as? ParseResult.Ok
                        ?: error("Failed to parse BOS Host Online SNAC")
                    val families = BucpProtocol.parseHostOnlineFamilies(hostOnlineSnac.value)
                    println("BOS Host Online families: $families")
                    if (families is ParseResult.Ok) {
                        println("Hex families: " + families.value.joinToString(", ") {
                            "0x${it.toString(16).uppercase().padStart(4, '0')}"
                        })
                    }
                    bosWriter.close()
                } finally {
                    bosTransport.close()
                }
            }
        }
    } finally {
        scope.cancel()
        transport.close()
    }
}
