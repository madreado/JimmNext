package dev.jimmnext.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import dev.jimmnext.designsystem.KolobokKind
import kotlinx.coroutines.delay
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.ImageInfo
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class DecodedAnimation(
    val frames: List<ImageBitmap>,
    val durationsMs: List<Long>,
)

/**
 * Нативный Skia-декодер анимированных .webp (встроенные Google Noto Animated Emoji, Apache 2.0)
 * и пользовательских паков оригинальных .gif-Колобков (QIP / Miranda / Jimm).
 */
object DesktopKolobokEngine {
    private val cache = ConcurrentHashMap<String, DecodedAnimation>()

    private val resourceFileNames: Map<KolobokKind, String> = mapOf(
        KolobokKind.SMILE to "smile",
        KolobokKind.WINK to "wink",
        KolobokKind.LAUGH to "laugh",
        KolobokKind.COOL to "cool",
        KolobokKind.SURPRISED to "surprised",
        KolobokKind.THUMBS_UP to "thumbs_up",
        KolobokKind.COFFEE to "coffee",
        KolobokKind.LOVE to "love",
        KolobokKind.CRY to "cry",
        KolobokKind.ANGRY to "angry",
        KolobokKind.TONGUE to "tongue",
        KolobokKind.ANGEL to "angel",
        KolobokKind.THINK to "think",
        KolobokKind.PARTY to "party",
        KolobokKind.FIRE to "fire",
        KolobokKind.HEART to "heart",
        KolobokKind.ROFL to "rofl",
        KolobokKind.SLEEP to "sleep",
    )

    // Альтернативные имена файлов в классических паках Колобков (kolobok.us / QIP)
    private val classicAliases: Map<KolobokKind, List<String>> = mapOf(
        KolobokKind.SMILE to listOf("smile", "ab", "01", "happy"),
        KolobokKind.WINK to listOf("wink", "ad", "02"),
        KolobokKind.LAUGH to listOf("biggrin", "laugh", "ac", "03", "lol"),
        KolobokKind.COOL to listOf("cool", "dirol", "af", "04"),
        KolobokKind.SURPRISED to listOf("shok", "shock", "surprised", "ai", "05"),
        KolobokKind.THUMBS_UP to listOf("good", "thumbs_up", "ok", "ay"),
        KolobokKind.COFFEE to listOf("coffee", "drink", "drinks", "tea"),
        KolobokKind.LOVE to listOf("give_heart", "in_love", "love", "aj"),
        KolobokKind.CRY to listOf("cray", "cry", "sad", "ak"),
        KolobokKind.ANGRY to listOf("angry", "mad", "aq"),
        KolobokKind.TONGUE to listOf("blum", "tongue", "ae"),
        KolobokKind.ANGEL to listOf("angel", "aa"),
        KolobokKind.THINK to listOf("scratch_one-s_head", "think", "unknown"),
        KolobokKind.PARTY to listOf("yahoo", "party", "dance"),
        KolobokKind.FIRE to listOf("fire", "bomb", "super"),
        KolobokKind.HEART to listOf("heart", "kiss", "air_kiss"),
        KolobokKind.ROFL to listOf("rofl", "mocking", "haha"),
        KolobokKind.SLEEP to listOf("lazy", "sleep", "tired"),
    )

    fun clearCache() = cache.clear()

    fun load(kind: KolobokKind, customPackDir: String?): DecodedAnimation? {
        val cacheKey = "${customPackDir.orEmpty()}|${kind.name}"
        cache[cacheKey]?.let { return it }

        val bytes = loadCustomPackBytes(kind, customPackDir) ?: loadBundledNotoBytes(kind) ?: return null
        val decoded = decodeAnimatedBytes(bytes) ?: return null
        cache[cacheKey] = decoded
        return decoded
    }

    private fun loadCustomPackBytes(kind: KolobokKind, dirPath: String?): ByteArray? {
        if (dirPath.isNullOrBlank()) return null
        val dir = File(dirPath)
        if (!dir.isDirectory) return null
        val files = dir.listFiles()?.filter { it.isFile && it.extension.lowercase() in setOf("gif", "webp", "png") }.orEmpty()
        if (files.isEmpty()) return null
        val aliases = classicAliases[kind].orEmpty()
        val matched = aliases.firstNotNullOfOrNull { alias ->
            files.firstOrNull { it.nameWithoutExtension.equals(alias, ignoreCase = true) }
        } ?: aliases.firstNotNullOfOrNull { alias ->
            files.firstOrNull { it.nameWithoutExtension.contains(alias, ignoreCase = true) }
        } ?: files.getOrNull(kind.ordinal % files.size)
        return runCatching { matched?.readBytes() }.getOrNull()
    }

    private fun loadBundledNotoBytes(kind: KolobokKind): ByteArray? {
        val name = resourceFileNames[kind] ?: return null
        return runCatching {
            javaClass.getResourceAsStream("/koloboks/$name.webp")?.use { it.readBytes() }
        }.getOrNull()
    }

    private fun decodeAnimatedBytes(bytes: ByteArray): DecodedAnimation? = runCatching {
        val data = Data.makeFromBytes(bytes)
        val codec = Codec.makeFromData(data)
        val total = codec.frameCount.coerceAtLeast(1)
        // Ограничиваем шаг до <= 36 кадров для минимального расхода RAM (ADR-004)
        val step = if (total > 36) (total + 35) / 36 else 1
        val info = ImageInfo.makeN32Premul(codec.width, codec.height)
        val frames = ArrayList<ImageBitmap>(total / step + 1)
        val durations = ArrayList<Long>(total / step + 1)
        var i = 0
        while (i < total) {
            val bmp = Bitmap().apply { allocPixels(info) }
            codec.readPixels(bmp, i)
            frames += bmp.asComposeImageBitmap()
            val frameMs = runCatching { codec.getFrameInfo(i).duration.toLong() }.getOrDefault(70L)
            durations += (frameMs.coerceIn(30L, 400L) * step)
            i += step
        }
        DecodedAnimation(frames, durations)
    }.getOrNull()
}

@Composable
fun DesktopAnimatedKolobok(
    kind: KolobokKind,
    size: Dp,
    animate: Boolean,
    customPackDir: String?,
): Boolean {
    val anim = remember(kind, customPackDir) { DesktopKolobokEngine.load(kind, customPackDir) } ?: return false
    var frameIndex by remember(kind, customPackDir) { mutableIntStateOf(0) }

    LaunchedEffect(anim, animate) {
        if (!animate || anim.frames.size <= 1) {
            frameIndex = 0
            return@LaunchedEffect
        }
        while (true) {
            val delayMs = anim.durationsMs.getOrElse(frameIndex) { 80L }
            delay(delayMs)
            frameIndex = (frameIndex + 1) % anim.frames.size
        }
    }

    Image(
        bitmap = anim.frames[frameIndex.coerceIn(0, anim.frames.lastIndex)],
        contentDescription = kind.name,
        contentScale = ContentScale.Fit,
        modifier = Modifier.size(size),
    )
    return true
}
