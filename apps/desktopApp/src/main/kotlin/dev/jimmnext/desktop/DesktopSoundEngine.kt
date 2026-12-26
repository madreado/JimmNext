package dev.jimmnext.desktop

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.FloatControl
import kotlin.math.log10

/**
 * Проигрыватель настоящих студийных WAV-звуков для Desktop:
 * - встроенная библиотека из 12 CC0 WAV (Kenney + akx/Notifications) + нарезки Lyria;
 * - любой пользовательский .wav файл с диска (например, локальный uhoh.wav или трек из Lyria).
 */
object DesktopSoundEngine {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "jimmnext-wav").apply { isDaemon = true }
    }

    data class SoundPreset(
        val id: String,
        val label: String,
        val resourcePath: String,
    )

    val library: List<SoundPreset> = listOf(
        SoundPreset("lyria_upward_1", "🎵 Lyria: Upward Tilt 1 (0.64с)", "/sounds/lyria_the_upward_tilt_1.wav"),
        SoundPreset("lyria_upward_2", "🎵 Lyria: Upward Tilt 2 (0.58с)", "/sounds/lyria_the_upward_tilt_2.wav"),
        SoundPreset("lyria_hello_2", "🎵 Lyria: Concise Hello (0.66с)", "/sounds/lyria_a_concise_hello_2.wav"),
        SoundPreset("lyria_hello_1", "🎵 Lyria: Concise Hello Long (1.36с)", "/sounds/lyria_a_concise_hello_1.wav"),
        SoundPreset("lyria_knotted_1", "🎵 Lyria: Knotted Grain 1 (0.38с)", "/sounds/lyria_knotted_grain_1.wav"),
        SoundPreset("lyria_knotted_2", "🎵 Lyria: Knotted Grain 2 (0.24с)", "/sounds/lyria_knotted_grain_2.wav"),
        SoundPreset("lyria_soft_1", "🎵 Lyria: Soft Ascent 1 (0.24с)", "/sounds/lyria_soft_ascent_1.wav"),
        SoundPreset("lyria_soft_2", "🎵 Lyria: Soft Ascent 2 (0.22с)", "/sounds/lyria_soft_ascent_2.wav"),
        SoundPreset("lyria_glass_1", "🎵 Lyria: Glass & Timber 1 (1.28с)", "/sounds/lyria_glass_and_timber_1.wav"),
        SoundPreset("lyria_glass_2", "🎵 Lyria: Glass & Timber 2 (1.42с)", "/sounds/lyria_glass_and_timber_2.wav"),
        SoundPreset("lyria_prompt_1", "🎵 Lyria: Pending Prompt 1 (1.46с)", "/sounds/lyria_the_pending_prompt_1.wav"),
        SoundPreset("lyria_prompt_2", "🎵 Lyria: Pending Prompt 2 (1.46с)", "/sounds/lyria_the_pending_prompt_2.wav"),
        SoundPreset("akx_calm", "🔔 Спокойный (akx Calm)", "/sounds/akx_Calm.wav"),
        SoundPreset("akx_chord", "🔔 Аккорд (akx Chord)", "/sounds/akx_Chord.wav"),
        SoundPreset("akx_chord2", "🔔 Нежный аккорд (akx Chord 2)", "/sounds/akx_Chord2.wav"),
        SoundPreset("akx_alarmed", "🔔 Бодрый (akx Alarmed)", "/sounds/akx_Alarmed.wav"),
        SoundPreset("akx_beeper", "🔔 Ретро-пейджер (akx Beeper)", "/sounds/akx_Beeper.wav"),
        SoundPreset("kenney_confirm1", "🔔 Хрустальный динь (Kenney 1)", "/sounds/kenney_confirmation_001.wav"),
        SoundPreset("kenney_confirm2", "🔔 Двойной динь (Kenney 2)", "/sounds/kenney_confirmation_002.wav"),
        SoundPreset("kenney_drop", "🔔 Капля (Kenney Drop)", "/sounds/kenney_drop_002.wav"),
        SoundPreset("kenney_glass", "🔔 Стекло (Kenney Glass)", "/sounds/kenney_glass_001.wav"),
        SoundPreset("kenney_pluck", "🔔 Щипок / Поп (Kenney Pluck)", "/sounds/kenney_pluck_002.wav"),
        SoundPreset("kenney_bong", "🔔 Мягкий клик (Kenney Bong)", "/sounds/kenney_bong_001.wav"),
    )

    fun playPresetOrFile(presetId: String, customFilePath: String?, volume: Float) {
        val vol = volume.coerceIn(0f, 1f)
        if (vol <= 0.01f) return
        executor.submit {
            runCatching {
                val stream = openWavStream(presetId, customFilePath) ?: return@submit
                stream.use { rawIn ->
                    val base = rawIn.format
                    val decodedFormat = AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        base.sampleRate,
                        16,
                        base.channels,
                        base.channels * 2,
                        base.sampleRate,
                        false,
                    )
                    val pcmStream = if (base.encoding == AudioFormat.Encoding.PCM_SIGNED && base.sampleSizeInBits == 16) {
                        rawIn
                    } else {
                        AudioSystem.getAudioInputStream(decodedFormat, rawIn)
                    }
                    pcmStream.use { playPcmStream(it, vol) }
                }
            }
        }
    }

    private fun openWavStream(presetId: String, customFilePath: String?): AudioInputStream? {
        if (!customFilePath.isNullOrBlank()) {
            val file = File(customFilePath)
            if (file.isFile) {
                return AudioSystem.getAudioInputStream(BufferedInputStream(file.inputStream()))
            }
        }
        val preset = library.firstOrNull { it.id == presetId } ?: library.first()
        val bytes = javaClass.getResourceAsStream(preset.resourcePath)?.use { it.readBytes() } ?: return null
        return AudioSystem.getAudioInputStream(BufferedInputStream(ByteArrayInputStream(bytes)))
    }

    private fun playPcmStream(stream: AudioInputStream, volume: Float) {
        val format = stream.format
        AudioSystem.getSourceDataLine(format).use { line ->
            line.open(format)
            if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                val gain = line.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
                val db = (20.0 * log10(volume.toDouble().coerceAtLeast(0.001))).toFloat()
                gain.value = db.coerceIn(gain.minimum, gain.maximum)
            }
            line.start()
            val buf = ByteArray(4096)
            var read = stream.read(buf)
            while (read != -1) {
                line.write(buf, 0, read)
                read = stream.read(buf)
            }
            line.drain()
        }
    }
}
