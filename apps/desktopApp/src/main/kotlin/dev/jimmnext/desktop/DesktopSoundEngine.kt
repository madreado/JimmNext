package dev.jimmnext.desktop

import dev.jimmnext.sharedui.SoundEffect
import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Сверхлёгкий синтезатор звуков для Desktop (0 внешних файлов, фоновый поток).
 * Реализует узнаваемый двутоновый мотив «О-оу!» (Uh-Oh!), тик отправки и мягкий звук онлайна.
 */
object DesktopSoundEngine {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "jimmnext-audio").apply { isDaemon = true }
    }
    private const val SAMPLE_RATE = 44100f

    fun play(effect: SoundEffect, volume: Float) {
        val vol = volume.coerceIn(0f, 1f)
        if (vol <= 0.01f) return
        executor.submit {
            runCatching {
                val pcm = when (effect) {
                    SoundEffect.INCOMING_UH_OH -> synthesizeUhOh(vol)
                    SoundEffect.OUTGOING_SEND -> synthesizeSendTick(vol)
                    SoundEffect.BUDDY_ONLINE -> synthesizeOnlineChime(vol)
                }
                val format = AudioFormat(SAMPLE_RATE, 16, 1, true, false)
                AudioSystem.getSourceDataLine(format).use { line ->
                    line.open(format)
                    line.start()
                    line.write(pcm, 0, pcm.size)
                    line.drain()
                }
            }
        }
    }

    // Классический двусложный мотив «О-оу!»: короткий восходящий слог + выразительный нисходящий второй слог
    private fun synthesizeUhOh(volume: Float): ByteArray {
        val totalMs = 360
        val count = (SAMPLE_RATE * totalMs / 1000f).toInt()
        val out = ByteArray(count * 2)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i / SAMPLE_RATE
            val sample = when {
                // Слог 1: "О-" (0..115 ms, мягкий подъем 540 -> 680 Hz)
                t < 0.115f -> {
                    val u = t / 0.115f
                    val freq = 540.0 + 140.0 * u
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val env = sin(PI * u) * exp(-1.5 * u)
                    (sin(phase) + 0.35 * sin(2.0 * phase) + 0.12 * sin(3.0 * phase)) * env
                }
                // Микропауза (115..155 ms)
                t < 0.155f -> 0.0
                // Слог 2: "-оу!" (155..355 ms, выразительный спад 780 -> 430 Hz)
                else -> {
                    val u = ((t - 0.155f) / 0.200f).coerceIn(0f, 1f)
                    val freq = 780.0 - 350.0 * (u * u * 0.7 + u * 0.3)
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val env = sin(PI * u.coerceAtMost(0.99f)) * exp(-1.2 * u)
                    (sin(phase) + 0.38 * sin(2.0 * phase) + 0.14 * sin(3.0 * phase)) * env
                }
            }
            writePcm16(out, i, sample * volume * 0.65)
        }
        return out
    }

    private fun synthesizeSendTick(volume: Float): ByteArray {
        val count = (SAMPLE_RATE * 0.045f).toInt()
        val out = ByteArray(count * 2)
        var phase = 0.0
        for (i in 0 until count) {
            val u = i.toDouble() / count
            val freq = 920.0 - 420.0 * u
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = exp(-9.0 * u) * sin(PI * u.coerceAtMost(0.5) * 2.0)
            writePcm16(out, i, sin(phase) * env * volume * 0.35)
        }
        return out
    }

    private fun synthesizeOnlineChime(volume: Float): ByteArray {
        val count = (SAMPLE_RATE * 0.22f).toInt()
        val out = ByteArray(count * 2)
        for (i in 0 until count) {
            val t = i / SAMPLE_RATE
            val u = i.toDouble() / count
            val f = if (t < 0.10f) 523.25 else 783.99
            val env = exp(-4.5 * u)
            writePcm16(out, i, sin(2.0 * PI * f * t) * env * volume * 0.4)
        }
        return out
    }

    private fun writePcm16(buf: ByteArray, index: Int, normalized: Double) {
        val v = (normalized.coerceIn(-1.0, 1.0) * 32767.0).toInt()
        buf[index * 2] = (v and 0xFF).toByte()
        buf[index * 2 + 1] = ((v shr 8) and 0xFF).toByte()
    }
}
