package dev.jimmnext.cli

import dev.jimmnext.oscar.auth.BucpProtocol
import dev.jimmnext.oscar.handlers.PresenceStatus
import dev.jimmnext.oscar.protocol.FlapChannel
import dev.jimmnext.oscar.protocol.FlapFrame
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.toHexString
import dev.jimmnext.oscar.session.OscarEvent
import dev.jimmnext.oscar.session.OscarSession
import dev.jimmnext.oscar.session.SessionState
import dev.jimmnext.oscar.transport.AuthMode
import dev.jimmnext.oscar.transport.FlapWriter
import dev.jimmnext.oscar.transport.RedactedPacketTap
import dev.jimmnext.oscar.transport.ServerProfile
import dev.jimmnext.oscar.transport.TlsConfig
import dev.jimmnext.oscar.transport.readFlapFrame
import dev.jimmnext.platform.createPlatformOscarTransportFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Консольная утилита Protocol Discovery и отладки ядра oscar-core с ПК.
 *
 * Режимы:
 *   probe    [--host icq.jimm.online] [--port 5193] [--plain] [--uin 900900]
 *            Безопасный зонд без пароля: FLAP HELLO + BUCP Challenge Request.
 *   discover [--host icq.jimm.online] [--port 5193] [--plain] [--roasted]
 *            Полный вход через OscarSession: снятие BOS-семейств, Rate Params, SSI-ростера и онлайн-контактов.
 *   chat     [--host icq.jimm.online] [--port 5193] [--plain] [--roasted]
 *            Интерактивный консольный чат поверх OscarSession (/msg <uin> <text>, /status <online|away|dnd>, /quit).
 *
 * Для discover и chat учётные данные передаются ТОЛЬКО через env: OSCAR_UIN и OSCAR_PASSWORD.
 */
fun main(args: Array<String>) = runBlocking {
    val mode = args.firstOrNull() ?: "probe"
    var host = ServerProfile.JIMM_ONLINE_TLS.host
    var port = ServerProfile.JIMM_ONLINE_TLS.port
    var useTls = true
    var authMode = AuthMode.BUCP_MD5
    var probeUin = "123456789"

    var i = 1
    while (i < args.size) {
        when (args[i]) {
            "--host" -> host = args.getOrNull(++i) ?: host
            "--port" -> port = args.getOrNull(++i)?.toIntOrNull() ?: port
            "--plain" -> useTls = false
            "--tls" -> useTls = true
            "--roasted" -> authMode = AuthMode.FLAP_ROASTED
            "--bucp" -> authMode = AuthMode.BUCP_MD5
            "--uin" -> probeUin = args.getOrNull(++i) ?: probeUin
        }
        i++
    }

    val profile = ServerProfile(
        name = "CLI",
        host = host,
        port = port,
        useTls = useTls,
        authMode = authMode,
    )
    val factory = createPlatformOscarTransportFactory()
    val tap = RedactedPacketTap { ev ->
        println("[${ev.direction}] ch=0x${(ev.channel.toInt() and 0xFF).toString(16)} seq=${ev.sequence} (${ev.totalBytes}B) ${ev.summary}")
    }

    println("=== JimmNext oscar-cli ($mode) -> ${profile.host}:${profile.port} tls=${profile.useTls} auth=${profile.authMode} ===")

    if (mode == "probe") {
        runProbe(profile, probeUin, factory, tap)
        return@runBlocking
    }

    val uin = System.getenv("OSCAR_UIN")?.takeIf { it.isNotBlank() }
        ?: error("Set OSCAR_UIN and OSCAR_PASSWORD environment variables for '$mode' mode")
    val password = System.getenv("OSCAR_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: error("Set OSCAR_PASSWORD environment variable for '$mode' mode")

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val session = OscarSession(
        profile = profile,
        uin = uin,
        password = password,
        transportFactory = factory,
        scope = scope,
        clockMs = { System.currentTimeMillis() },
        tap = tap,
    )

    val stateJob = scope.launch {
        session.state.collect { st -> println("[STATE] $st") }
    }
    val eventsJob = scope.launch {
        session.events.collect { ev ->
            when (ev) {
                is OscarEvent.ServerCapabilitiesNegotiated -> {
                    val fams = ev.capabilities.families.sorted().joinToString(", ") {
                        "0x${it.toString(16).uppercase().padStart(4, '0')}"
                    }
                    println("[CAPS] Families: $fams")
                    println("[CAPS] Versions: ${ev.capabilities.versions}")
                }
                is OscarEvent.RosterLoaded -> {
                    println("[SSI] Loaded ${ev.roster.groups.size} groups, ${ev.roster.contacts.size} contacts (ts=${ev.roster.lastModifiedTimestamp})")
                    ev.roster.groups.forEach { g -> println("  Group #${g.groupId}: ${g.name}") }
                    ev.roster.contacts.forEach { c -> println("  Contact ${c.uin} (${c.displayName}) in group #${c.groupId}") }
                }
                is OscarEvent.BuddyStatusChanged -> {
                    println("[BUDDY] ${ev.presence.uin} -> ${ev.presence.status} caps=${ev.presence.capabilitiesHex.size} bart=${ev.presence.bartIconHashHex ?: "-"}")
                }
                is OscarEvent.MessageReceived -> {
                    val prefix = if (ev.message.isOffline) "[OFFLINE MSG]" else "[MSG]"
                    println("$prefix from ${ev.message.senderUin} (ch=${ev.message.channel}): ${ev.message.text}")
                }
                is OscarEvent.MessageServerAcked -> {
                    println("[ACK] Delivered to server for ${ev.ack.recipientUin} cookie=${ev.ack.cookieHex}")
                }
                is OscarEvent.TypingChanged -> {
                    println("[MTN] ${ev.notification.senderUin} -> ${ev.notification.state}")
                }
                else -> println("[EVENT] $ev")
            }
        }
    }

    try {
        session.connect()
        if (mode == "discover") {
            delay(6_000L)
        } else if (mode == "chat") {
            println("Commands: /msg <uin> <text> | /status <online|away|dnd|invisible> | /quit")
            while (true) {
                val line = readlnOrNull() ?: break
                when {
                    line == "/quit" -> break
                    line.startsWith("/msg ") -> {
                        val rest = line.removePrefix("/msg ").trim()
                        val space = rest.indexOf(' ')
                        if (space > 0) {
                            val target = rest.substring(0, space)
                            val text = rest.substring(space + 1)
                            val cookie = session.sendMessage(target, text)
                            println("[SENT] -> $target (cookie=$cookie)")
                        }
                    }
                    line.startsWith("/status ") -> {
                        val st = when (line.removePrefix("/status ").trim().lowercase()) {
                            "away" -> PresenceStatus.AWAY
                            "dnd" -> PresenceStatus.DND
                            "na" -> PresenceStatus.NA
                            "invisible" -> PresenceStatus.INVISIBLE
                            else -> PresenceStatus.ONLINE
                        }
                        session.setStatus(st)
                        println("[STATUS] Requested $st")
                    }
                }
            }
        }
    } finally {
        session.disconnect()
        stateJob.cancel()
        eventsJob.cancel()
        scope.cancel()
    }
}

private suspend fun runProbe(
    profile: ServerProfile,
    probeUin: String,
    factory: dev.jimmnext.oscar.transport.OscarTransportFactory,
    tap: RedactedPacketTap,
) {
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
        writer.sendSnac(BucpProtocol.buildChallengeRequest(probeUin, requestId = 1L))

        val challengeFrame = transport.readFlapFrame(tap) as? ParseResult.Ok
            ?: error("Failed to read BUCP challenge frame")
        val challengeSnac = SnacPacket.parse(challengeFrame.value.payload) as? ParseResult.Ok
            ?: error("Failed to parse BUCP challenge SNAC")
        val authKey = BucpProtocol.parseChallengeResponse(challengeSnac.value) as? ParseResult.Ok
            ?: error("Failed to parse BUCP auth key")

        println("BUCP Challenge OK for UIN=$probeUin: keyLen=${authKey.value.size}B, hex=${authKey.value.toHexString()}")
        println("Probe completed successfully (no credentials sent).")
        writer.close()
    } finally {
        scope.cancel()
        transport.close()
    }
}
