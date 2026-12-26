package dev.jimmnext.android

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.jimmnext.designsystem.KolobokKind
import dev.jimmnext.sharedui.SoundPresetUi
import java.io.File

object AndroidSoundEngine {
    data class SoundPreset(val id: String, val label: String, val assetPath: String)

    val library: List<SoundPreset> = listOf(
        SoundPreset("lyria_upward_1", "🎵 Lyria: Upward Tilt 1 (0.64с)", "sounds/lyria_the_upward_tilt_1.wav"),
        SoundPreset("lyria_upward_2", "🎵 Lyria: Upward Tilt 2 (0.58с)", "sounds/lyria_the_upward_tilt_2.wav"),
        SoundPreset("lyria_hello_2", "🎵 Lyria: Concise Hello (0.66с)", "sounds/lyria_a_concise_hello_2.wav"),
        SoundPreset("lyria_hello_1", "🎵 Lyria: Concise Hello Long (1.36с)", "sounds/lyria_a_concise_hello_1.wav"),
        SoundPreset("lyria_knotted_1", "🎵 Lyria: Knotted Grain 1 (0.38с)", "sounds/lyria_knotted_grain_1.wav"),
        SoundPreset("lyria_knotted_2", "🎵 Lyria: Knotted Grain 2 (0.24с)", "sounds/lyria_knotted_grain_2.wav"),
        SoundPreset("lyria_soft_1", "🎵 Lyria: Soft Ascent 1 (0.24с)", "sounds/lyria_soft_ascent_1.wav"),
        SoundPreset("lyria_soft_2", "🎵 Lyria: Soft Ascent 2 (0.22с)", "sounds/lyria_soft_ascent_2.wav"),
        SoundPreset("lyria_glass_1", "🎵 Lyria: Glass & Timber 1 (1.28с)", "sounds/lyria_glass_and_timber_1.wav"),
        SoundPreset("lyria_glass_2", "🎵 Lyria: Glass & Timber 2 (1.42с)", "sounds/lyria_glass_and_timber_2.wav"),
        SoundPreset("lyria_prompt_1", "🎵 Lyria: Pending Prompt 1 (1.46с)", "sounds/lyria_the_pending_prompt_1.wav"),
        SoundPreset("lyria_prompt_2", "🎵 Lyria: Pending Prompt 2 (1.46с)", "sounds/lyria_the_pending_prompt_2.wav"),
        SoundPreset("akx_calm", "🔔 Спокойный (akx Calm)", "sounds/akx_Calm.wav"),
        SoundPreset("akx_chord", "🔔 Аккорд (akx Chord)", "sounds/akx_Chord.wav"),
        SoundPreset("akx_chord2", "🔔 Нежный аккорд (akx Chord 2)", "sounds/akx_Chord2.wav"),
        SoundPreset("akx_alarmed", "🔔 Бодрый (akx Alarmed)", "sounds/akx_Alarmed.wav"),
        SoundPreset("akx_beeper", "🔔 Ретро-пейджер (akx Beeper)", "sounds/akx_Beeper.wav"),
        SoundPreset("kenney_confirm1", "🔔 Хрустальный динь (Kenney 1)", "sounds/kenney_confirmation_001.wav"),
        SoundPreset("kenney_confirm2", "🔔 Двойной динь (Kenney 2)", "sounds/kenney_confirmation_002.wav"),
        SoundPreset("kenney_drop", "🔔 Капля (Kenney Drop)", "sounds/kenney_drop_002.wav"),
        SoundPreset("kenney_glass", "🔔 Стекло (Kenney Glass)", "sounds/kenney_glass_001.wav"),
        SoundPreset("kenney_pluck", "🔔 Щипок / Поп (Kenney Pluck)", "sounds/kenney_pluck_002.wav"),
        SoundPreset("kenney_bong", "🔔 Мягкий клик (Kenney Bong)", "sounds/kenney_bong_001.wav"),
    )

    fun uiList(): List<SoundPresetUi> = library.map { SoundPresetUi(it.id, it.label) }

    fun play(context: Context, presetId: String, customPath: String?, volume: Float) {
        val vol = volume.coerceIn(0f, 1f)
        if (vol <= 0.01f) return
        runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            if (!customPath.isNullOrBlank() && File(customPath).isFile) {
                mp.setDataSource(customPath)
            } else if (!customPath.isNullOrBlank() && customPath.startsWith("content://")) {
                mp.setDataSource(context, Uri.parse(customPath))
            } else {
                val preset = library.firstOrNull { it.id == presetId } ?: library.first()
                context.assets.openFd(preset.assetPath).use { afd ->
                    mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
            }
            mp.setVolume(vol, vol)
            mp.setOnCompletionListener { it.release() }
            mp.setOnErrorListener { player, _, _ -> player.release(); true }
            mp.prepare()
            mp.start()
        }
    }
}

@Composable
fun AndroidAnimatedKolobok(
    kind: KolobokKind,
    size: Dp,
    animate: Boolean,
): Boolean {
    val context = LocalContext.current
    val assetPath = remember(kind) { "koloboks/${kind.name.lowercase()}.webp" }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val drawable = remember(assetPath) {
            runCatching {
                val src = ImageDecoder.createSource(context.assets, assetPath)
                ImageDecoder.decodeDrawable(src)
            }.getOrNull()
        } ?: return false

        AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(drawable)
                    if (animate && drawable is AnimatedImageDrawable) drawable.start()
                }
            },
            update = { view ->
                view.setImageDrawable(drawable)
                if (drawable is AnimatedImageDrawable) {
                    if (animate && !drawable.isRunning) drawable.start()
                    if (!animate && drawable.isRunning) drawable.stop()
                }
            },
            modifier = Modifier.size(size),
        )
        return true
    } else {
        val bmp = remember(assetPath) {
            runCatching {
                context.assets.open(assetPath).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        } ?: return false
        Image(bitmap = bmp, contentDescription = kind.name, modifier = Modifier.size(size))
        return true
    }
}

fun loadAndroidAvatarBitmap(context: Context, path: String): ImageBitmap? = runCatching {
    if (path.startsWith("content://")) {
        context.contentResolver.openInputStream(Uri.parse(path))?.use {
            BitmapFactory.decodeStream(it)?.asImageBitmap()
        }
    } else {
        BitmapFactory.decodeFile(path)?.asImageBitmap()
    }
}.getOrNull()
