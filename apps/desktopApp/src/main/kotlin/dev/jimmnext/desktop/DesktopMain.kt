package dev.jimmnext.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.jimmnext.domain.AccountId
import dev.jimmnext.domain.OscarProtocolAdapter
import dev.jimmnext.oscar.session.OscarSession
import dev.jimmnext.oscar.transport.AuthMode
import dev.jimmnext.oscar.transport.RedactedPacketTap
import dev.jimmnext.oscar.transport.ServerProfile
import dev.jimmnext.platform.createPlatformOscarTransportFactory
import dev.jimmnext.sharedui.JimmNextApp
import dev.jimmnext.sharedui.MessengerStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.jetbrains.skia.Image as SkiaImage
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HH_MM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))

fun main() = application {
    val windowState = rememberWindowState(width = 1100.dp, height = 740.dp)
    val appScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    val transportFactory = remember { createPlatformOscarTransportFactory() }

    val store = remember {
        MessengerStore(
            scope = appScope,
            timeLabelProvider = { LocalTime.now().format(HH_MM_FMT) },
            dateLabelProvider = { LocalDate.now().format(DATE_FMT) },
            soundPlayer = DesktopSoundEngine::play,
            adapterFactory = { req, onLabLine ->
                val tap = RedactedPacketTap { ev ->
                    val arrow = if (ev.direction.name == "OUTBOUND") "→" else "←"
                    onLabLine("$arrow FLAP ch=0x${(ev.channel.toInt() and 0xFF).toString(16)} seq=${ev.sequence} (${ev.totalBytes}B) ${ev.summary}")
                }
                val profile = ServerProfile(
                    name = "${req.host}:${req.port}",
                    host = req.host,
                    port = req.port,
                    useTls = req.useTls,
                    authMode = if (req.useRoastedAuth) AuthMode.FLAP_ROASTED else AuthMode.BUCP_MD5,
                )
                val session = OscarSession(
                    profile = profile,
                    uin = req.uin,
                    password = req.password,
                    transportFactory = transportFactory,
                    scope = appScope,
                    clockMs = { System.currentTimeMillis() },
                    tap = tap,
                )
                OscarProtocolAdapter(
                    accountId = AccountId("oscar-${req.uin}"),
                    session = session,
                    scope = appScope,
                )
            },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            store.disconnect()
            appScope.cancel()
        }
    }

    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "JimmNext — Neo-Jimm Pro",
    ) {
        JimmNextApp(
            store = store,
            avatarLoader = ::loadLocalImageBitmap,
            onPickAvatarFile = { onSelected ->
                val dialog = FileDialog(null as Frame?, "Выберите аватарку (PNG/JPG)", FileDialog.LOAD)
                dialog.file = "*.png;*.jpg;*.jpeg;*.webp"
                dialog.isVisible = true
                val dir = dialog.directory
                val file = dialog.file
                if (dir != null && file != null) {
                    onSelected(File(dir, file).absolutePath)
                }
            },
        )
    }
}

private fun loadLocalImageBitmap(path: String): ImageBitmap? = runCatching {
    val bytes = File(path).readBytes()
    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()
