package dev.jimmnext.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.jimmnext.designsystem.JimmTheme
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalKolobokRenderer
import dev.jimmnext.domain.AccountId
import dev.jimmnext.domain.OscarProtocolAdapter
import dev.jimmnext.oscar.session.OscarSession
import dev.jimmnext.oscar.transport.AuthMode
import dev.jimmnext.oscar.transport.RedactedPacketTap
import dev.jimmnext.oscar.transport.ServerProfile
import dev.jimmnext.platform.createPlatformOscarTransportFactory
import dev.jimmnext.sharedui.JimmNextApp
import dev.jimmnext.sharedui.MessengerStore
import dev.jimmnext.sharedui.SoundPresetUi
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
import javax.swing.JFileChooser

private val HH_MM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))

fun main() = application {
    val windowState = rememberWindowState(width = 1120.dp, height = 750.dp)
    val appScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    val transportFactory = remember { createPlatformOscarTransportFactory() }
    val soundItems = remember { DesktopSoundEngine.library.map { SoundPresetUi(it.id, it.label) } }

    val store = remember {
        MessengerStore(
            scope = appScope,
            timeLabelProvider = { LocalTime.now().format(HH_MM_FMT) },
            dateLabelProvider = { LocalDate.now().format(DATE_FMT) },
            soundLibrary = soundItems,
            soundPlayer = DesktopSoundEngine::playPresetOrFile,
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
        ).also { DesktopPrefsStorage.loadInto(it) }
    }

    DisposableEffect(Unit) {
        onDispose {
            DesktopPrefsStorage.save(store.state.value)
            store.disconnect()
            appScope.cancel()
        }
    }

    val appIconBitmap = remember { loadResourceImageBitmap("/jimmnext_icon.png") }

    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "JimmNext — Neo-Jimm Pro",
        icon = appIconBitmap?.let { BitmapPainter(it) },
        undecorated = true,
    ) {
        val state by store.state.collectAsState()
        LaunchedEffect(
            state.visualStyle,
            state.darkTheme,
            state.metrics,
            state.selfProfile,
            state.soundSettings,
            state.privacySettings,
            state.customKolobokDir,
            state.selfXStatus,
            state.folders,
        ) {
            DesktopPrefsStorage.save(state)
        }
        JimmTheme(style = state.visualStyle, darkTheme = state.darkTheme, metrics = state.metrics) {
            val palette = LocalJimmColors.current
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background)
                    .border(1.dp, palette.border),
            ) {
                // Единая бесшовная шапка окна в стиле Neo-Jimm Pro
                UnifiedTitleBar(
                    appIcon = appIconBitmap,
                    isMaximized = windowState.placement == WindowPlacement.Maximized,
                    subtitle = if (state.isLoggedIn) "${state.selfUin} · ${state.selfServerLabel}" else "OSCAR TLS Client",
                    onMinimize = { windowState.isMinimized = true },
                    onToggleMaximize = {
                        windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                            WindowPlacement.Floating
                        } else {
                            WindowPlacement.Maximized
                        }
                    },
                    onClose = ::exitApplication,
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    CompositionLocalProvider(
                        LocalKolobokRenderer provides { kind, size, animate ->
                            DesktopAnimatedKolobok(kind, size, animate, state.customKolobokDir)
                        },
                    ) {
                        JimmNextApp(
                            store = store,
                            avatarLoader = ::loadLocalImageBitmap,
                            onPickAvatarFile = { onSelected -> pickFile("Выберите аватарку (PNG/JPG)", "*.png;*.jpg;*.jpeg;*.webp", onSelected) },
                            onPickWavFile = { onSelected -> pickFile("Выберите звук (.wav)", "*.wav", onSelected) },
                            onPickKolobokFolder = { onSelected ->
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "Выберите папку с .gif-Колобками (QIP / Jimm)"
                                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                                }
                                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    DesktopKolobokEngine.clearCache()
                                    onSelected(chooser.selectedFile.absolutePath)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WindowScope.UnifiedTitleBar(
    appIcon: ImageBitmap?,
    isMaximized: Boolean,
    subtitle: String,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(palette.background)
            .padding(start = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Без combinedClickable внутри — WindowDraggableArea теперь перетаскивает окно свободно!
        WindowDraggableArea(modifier = Modifier.weight(1f).height(36.dp)) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (appIcon != null) {
                    Image(bitmap = appIcon, contentDescription = "JimmNext", modifier = Modifier.size(20.dp))
                } else {
                    Box(
                        modifier = Modifier.size(18.dp).clip(RoundedCornerShape(6.dp)).background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("✿", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("JimmNext", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("· $subtitle", color = palette.textSecondary, fontSize = 11.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            TitleBarButton("─", isDanger = false, onClick = onMinimize)
            TitleBarButton(if (isMaximized) "❐" else "□", isDanger = false, onClick = onToggleMaximize)
            TitleBarButton("✕", isDanger = true, onClick = onClose)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TitleBarButton(
    symbol: String,
    isDanger: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalJimmColors.current
    var hovered by remember { mutableStateOf(false) }
    val bg = when {
        hovered && isDanger -> Color(0xFFDC2626)
        hovered -> palette.surfaceVariant
        else -> Color.Transparent
    }
    val fg = if (hovered && isDanger) Color.White else palette.textSecondary
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    }
}

private fun pickFile(title: String, pattern: String, onSelected: (String) -> Unit) {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
    dialog.file = pattern
    dialog.isVisible = true
    val dir = dialog.directory
    val file = dialog.file
    if (dir != null && file != null) {
        onSelected(File(dir, file).absolutePath)
    }
}

private fun loadLocalImageBitmap(path: String): ImageBitmap? = runCatching {
    val bytes = File(path).readBytes()
    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

private fun loadResourceImageBitmap(resourcePath: String): ImageBitmap? = runCatching {
    val bytes = DesktopSoundEngine::class.java.getResourceAsStream(resourcePath)?.use { it.readBytes() } ?: return null
    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()
