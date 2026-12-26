package dev.jimmnext.android

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import dev.jimmnext.designsystem.JimmPalettes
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HH_MM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))

/**
 * Хранит живой MessengerStore на уровне Application, чтобы поворот экрана и сворачивание не рвали TLS-сессию.
 */
class JimmNextApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var store: MessengerStore
        private set

    override fun onCreate() {
        super.onCreate()
        val transportFactory = createPlatformOscarTransportFactory()
        store = MessengerStore(
            scope = appScope,
            timeLabelProvider = { LocalTime.now().format(HH_MM_FMT) },
            dateLabelProvider = { LocalDate.now().format(DATE_FMT) },
            soundLibrary = AndroidSoundEngine.uiList(),
            soundPlayer = { presetId, customPath, vol -> AndroidSoundEngine.play(this, presetId, customPath, vol) },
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
        AndroidPrefsStorage.loadInto(this, store)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as JimmNextApplication
        val store = app.store

        setContent {
            val state by store.state.collectAsState()
            var pendingAvatarCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
            var pendingWavCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }

            val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            // Автоматически запускаем ForegroundService при входе в живую сеть OSCAR
            LaunchedEffect(state.isLoggedIn, state.isDemoMode, state.selfUin, state.selfServerLabel) {
                if (state.isLoggedIn && !state.isDemoMode) {
                    OscarForegroundService.start(this@MainActivity, "${state.selfUin} · ${state.selfServerLabel}")
                } else {
                    OscarForegroundService.stop(this@MainActivity)
                }
            }

            // Автосохранение настроек, профиля, аватарки, звуков, папок и бан-листа
            LaunchedEffect(
                state.visualStyle, state.darkTheme, state.metrics, state.selfProfile,
                state.soundSettings, state.privacySettings, state.selfXStatus, state.folders,
            ) {
                AndroidPrefsStorage.save(this@MainActivity, state)
            }

            val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) {
                    val savedPath = copyUriToInternalFile(uri, "avatar_${System.currentTimeMillis()}.img")
                    if (savedPath != null) pendingAvatarCallback?.invoke(savedPath)
                }
                pendingAvatarCallback = null
            }

            val wavPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) {
                    val savedPath = copyUriToInternalFile(uri, "custom_sound_${System.currentTimeMillis()}.wav")
                    if (savedPath != null) pendingWavCallback?.invoke(savedPath)
                }
                pendingWavCallback = null
            }

            val bgColor = JimmPalettes.resolve(state.visualStyle, state.darkTheme).background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .systemBarsPadding()
                    .imePadding(),
            ) {
                CompositionLocalProvider(
                    LocalKolobokRenderer provides { kind, size, animate ->
                        AndroidAnimatedKolobok(kind, size, animate)
                    },
                ) {
                    JimmNextApp(
                        store = store,
                        avatarLoader = { path -> loadAndroidAvatarBitmap(this@MainActivity, path) },
                        onPickAvatarFile = { cb -> pendingAvatarCallback = cb; imagePicker.launch("image/*") },
                        onPickWavFile = { cb -> pendingWavCallback = cb; wavPicker.launch("audio/*") },
                    )
                }
            }
        }
    }

    private fun copyUriToInternalFile(uri: android.net.Uri, fileName: String): String? = runCatching {
        val target = File(filesDir, fileName)
        contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        target.absolutePath
    }.getOrNull()
}
