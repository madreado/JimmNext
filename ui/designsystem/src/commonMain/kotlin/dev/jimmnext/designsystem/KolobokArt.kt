package dev.jimmnext.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Платформенный рендерер настоящих анимированных WebP/GIF Колобков (Skia Codec на Desktop/iOS, ImageDecoder на Android).
 * Если возвращает true — отрисован настоящий анимированный WebP/GIF; иначе fallback на встроенный вектор.
 */
typealias PlatformKolobokRenderer = @Composable (kind: KolobokKind, size: Dp, animate: Boolean) -> Boolean

val LocalKolobokRenderer = staticCompositionLocalOf<PlatformKolobokRenderer?> { null }

enum class KolobokKind {
    SMILE, WINK, LAUGH, COOL, SURPRISED, THUMBS_UP,
    COFFEE, LOVE, CRY, ANGRY, TONGUE, ANGEL,
    THINK, PARTY, FIRE, HEART, ROFL, SLEEP,
    KISS, BLUSH, NERD, SHUSH, MIND_BLOWN, PLEADING,
    SMIRK, SWEAT_SMILE, HUGGING, SALUTE, CLAP, PRAY,
    OK_HAND, MUSCLE, SPARKLES, ROCKET, BEER, GHOST,
}

@Immutable
data class KolobokSpec(
    val kind: KolobokKind,
    val code: String,
    val title: String,
)

object KolobokCatalog {
    val all: List<KolobokSpec> = listOf(
        KolobokSpec(KolobokKind.SMILE, ":-)", "Улыбка"),
        KolobokSpec(KolobokKind.WINK, ";-)", "Подмигиваю"),
        KolobokSpec(KolobokKind.LAUGH, ":-D", "Смех"),
        KolobokSpec(KolobokKind.ROFL, "*ROFL*", "Ржу"),
        KolobokSpec(KolobokKind.COOL, "B-)", "Крутой"),
        KolobokSpec(KolobokKind.SURPRISED, "O_o", "О-оу!"),
        KolobokSpec(KolobokKind.LOVE, "*IN LOVE*", "Влюблён"),
        KolobokSpec(KolobokKind.KISS, ":-*", "Поцелуй"),
        KolobokSpec(KolobokKind.TONGUE, ":-P", "Язык"),
        KolobokSpec(KolobokKind.BLUSH, ":-$", "Смущён"),
        KolobokSpec(KolobokKind.SMIRK, ":]", "Хитрый"),
        KolobokSpec(KolobokKind.SWEAT_SMILE, "^^'", "Уф!"),
        KolobokSpec(KolobokKind.THINK, "*THINK*", "Думаю"),
        KolobokSpec(KolobokKind.SHUSH, ":-X", "Тсс!"),
        KolobokSpec(KolobokKind.NERD, "8-)", "Ботаник"),
        KolobokSpec(KolobokKind.ANGEL, "O:-)", "Ангел"),
        KolobokSpec(KolobokKind.HUGGING, "*HUG*", "Обнимаю"),
        KolobokSpec(KolobokKind.SALUTE, "*SALUTE*", "Так точно"),
        KolobokSpec(KolobokKind.PLEADING, ":-[", "Ну пожалста"),
        KolobokSpec(KolobokKind.CRY, ":'(", "Грущу"),
        KolobokSpec(KolobokKind.ANGRY, ">:-(", "Злой"),
        KolobokSpec(KolobokKind.MIND_BLOWN, "*BOOM*", "Шок!"),
        KolobokSpec(KolobokKind.SLEEP, "*SLEEP*", "Сплю"),
        KolobokSpec(KolobokKind.PARTY, "*YAHOO*", "Ура!"),
        KolobokSpec(KolobokKind.THUMBS_UP, "*THUMBS UP*", "Класс!"),
        KolobokSpec(KolobokKind.OK_HAND, "*OK*", "Окей"),
        KolobokSpec(KolobokKind.CLAP, "*BRAVO*", "Браво!"),
        KolobokSpec(KolobokKind.PRAY, "*PLEASE*", "Спасибо"),
        KolobokSpec(KolobokKind.MUSCLE, "*POWER*", "Сила"),
        KolobokSpec(KolobokKind.HEART, "<3", "Сердце"),
        KolobokSpec(KolobokKind.FIRE, "*FIRE*", "Огонь"),
        KolobokSpec(KolobokKind.SPARKLES, "*MAGIC*", "Магия"),
        KolobokSpec(KolobokKind.ROCKET, "*ROCKET*", "Ракета"),
        KolobokSpec(KolobokKind.COFFEE, "*DRINK*", "Кофе"),
        KolobokSpec(KolobokKind.BEER, "*BEER*", "Пиво"),
        KolobokSpec(KolobokKind.GHOST, "*GHOST*", "Призрак"),
    )

    private val byCode: Map<String, KolobokSpec> = all.associateBy { it.code.lowercase() }

    fun findByExactText(text: String): KolobokSpec? = byCode[text.trim().lowercase()]
}

/**
 * Сверхлёгкий анимированный векторный Колобок (Compose Canvas + GPU graphicsLayer).
 * 0 растровых картинок в RAM, идеально чёткий на любом размере (22..56dp), уважает reducedMotion.
 */
@Composable
fun AnimatedKolobok(
    kind: KolobokKind,
    size: Dp = 32.dp,
    animate: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalJimmMetrics.current
    val runAnim = animate && metrics.animateKoloboks && !metrics.reducedMotion
    val customRenderer = LocalKolobokRenderer.current
    if (customRenderer != null && customRenderer(kind, size, runAnim)) {
        return
    }

    val phase = if (runAnim) {
        val transition = rememberInfiniteTransition(label = "kolobok_$kind")
        val v by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (kind == KolobokKind.ROFL || kind == KolobokKind.PARTY) 750 else 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        v
    } else 0f

    val wave = sin(phase * 2.0 * PI).toFloat()
    val bounceY = when (kind) {
        KolobokKind.LAUGH, KolobokKind.PARTY, KolobokKind.THUMBS_UP -> -kotlin.math.abs(wave) * 3.2f
        KolobokKind.ROFL -> -kotlin.math.abs(wave) * 2.5f
        KolobokKind.SLEEP -> wave * 1.4f
        else -> wave * 1.1f
    }
    val tiltDeg = when (kind) {
        KolobokKind.ROFL -> wave * 16f
        KolobokKind.ANGRY -> wave * 7f
        KolobokKind.WINK, KolobokKind.TONGUE, KolobokKind.COOL -> wave * 6f
        else -> wave * 3f
    }
    val pulseScale = when (kind) {
        KolobokKind.LOVE, KolobokKind.HEART, KolobokKind.FIRE -> 1f + wave * 0.08f
        else -> 1f
    }
    val blink = runAnim && (phase in 0.86f..0.93f)

    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationY = bounceY
                rotationZ = tiltDeg
                scaleX = pulseScale
                scaleY = pulseScale
            },
    ) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.44f
        val cx = w * 0.5f
        val cy = h * 0.52f
        val strokeW = (w * 0.06f).coerceAtLeast(1.4f)

        // Special full-glyph shapes (Heart / Fire)
        if (kind == KolobokKind.HEART) {
            val path = Path().apply {
                moveTo(cx, cy + r * 0.82f)
                cubicTo(cx - r * 1.25f, cy + r * 0.1f, cx - r * 0.95f, cy - r * 0.95f, cx, cy - r * 0.25f)
                cubicTo(cx + r * 0.95f, cy - r * 0.95f, cx + r * 1.25f, cy + r * 0.1f, cx, cy + r * 0.82f)
                close()
            }
            drawPath(path, Brush.radialGradient(listOf(Color(0xFFFF6B8A), Color(0xFFDC2626)), Offset(cx - r * 0.2f, cy - r * 0.2f), r * 1.3f))
            return@Canvas
        }
        if (kind == KolobokKind.FIRE) {
            val outer = Path().apply {
                moveTo(cx, cy - r * 1.05f)
                cubicTo(cx + r * 0.85f, cy - r * 0.2f, cx + r * 0.95f, cy + r * 0.85f, cx, cy + r * 0.95f)
                cubicTo(cx - r * 0.95f, cy + r * 0.85f, cx - r * 0.85f, cy - r * 0.2f, cx, cy - r * 1.05f)
                close()
            }
            drawPath(outer, Brush.verticalGradient(listOf(Color(0xFFFACC15), Color(0xFFEA580C))))
            drawCircle(Color(0xFFFEF08A), radius = r * 0.36f, center = Offset(cx, cy + r * 0.35f))
            return@Canvas
        }

        // 3D-shaded classic yellow/red/warm Kolobok sphere
        val bodyColors = when (kind) {
            KolobokKind.ANGRY -> listOf(Color(0xFFFCA5A5), Color(0xFFEF4444), Color(0xFFB91C1C))
            KolobokKind.ANGEL -> listOf(Color(0xFFFEF9C3), Color(0xFFFDE047), Color(0xFFEAB308))
            else -> listOf(Color(0xFFFEF08A), Color(0xFFFACC15), Color(0xFFCA8A04))
        }
        drawCircle(
            brush = Brush.radialGradient(bodyColors, center = Offset(cx - r * 0.28f, cy - r * 0.3f), radius = r * 1.35f),
            radius = r,
            center = Offset(cx, cy),
        )
        drawCircle(color = Color(0x55713F12), radius = r, center = Offset(cx, cy), style = Stroke(width = strokeW * 0.6f))
        // Specular highlight
        drawCircle(color = Color(0x66FFFFFF), radius = r * 0.22f, center = Offset(cx - r * 0.32f, cy - r * 0.34f))

        // Halo for Angel
        if (kind == KolobokKind.ANGEL) {
            drawOval(
                color = Color(0xFF38BDF8),
                topLeft = Offset(cx - r * 0.62f, cy - r * 1.24f),
                size = Size(r * 1.24f, r * 0.30f),
                style = Stroke(width = strokeW),
            )
        }

        val ink = Color(0xFF1E293B)
        val eyeY = cy - r * 0.16f
        val leftX = cx - r * 0.32f
        val rightX = cx + r * 0.32f
        val eyeR = r * 0.12f

        // Eyes
        when (kind) {
            KolobokKind.COOL -> {
                drawRoundRect(ink, Offset(cx - r * 0.72f, eyeY - r * 0.18f), Size(r * 0.64f, r * 0.36f), CornerRadius(r * 0.14f))
                drawRoundRect(ink, Offset(cx + r * 0.08f, eyeY - r * 0.18f), Size(r * 0.64f, r * 0.36f), CornerRadius(r * 0.14f))
                drawLine(ink, Offset(cx - r * 0.08f, eyeY - r * 0.04f), Offset(cx + r * 0.08f, eyeY - r * 0.04f), strokeW)
            }
            KolobokKind.LOVE -> {
                drawCircle(Color(0xFFEF4444), eyeR * 1.35f, Offset(leftX, eyeY))
                drawCircle(Color(0xFFEF4444), eyeR * 1.35f, Offset(rightX, eyeY))
            }
            KolobokKind.SLEEP -> {
                drawLine(ink, Offset(leftX - eyeR, eyeY), Offset(leftX + eyeR, eyeY), strokeW, StrokeCap.Round)
                drawLine(ink, Offset(rightX - eyeR, eyeY), Offset(rightX + eyeR, eyeY), strokeW, StrokeCap.Round)
            }
            KolobokKind.WINK -> {
                drawCircle(ink, eyeR, Offset(leftX, eyeY))
                drawLine(ink, Offset(rightX - eyeR * 1.2f, eyeY), Offset(rightX + eyeR * 1.2f, eyeY), strokeW, StrokeCap.Round)
            }
            KolobokKind.SURPRISED -> {
                drawCircle(Color.White, eyeR * 1.8f, Offset(leftX, eyeY))
                drawCircle(ink, eyeR * 0.85f, Offset(leftX, eyeY))
                drawCircle(Color.White, eyeR * 1.35f, Offset(rightX, eyeY))
                drawCircle(ink, eyeR * 0.7f, Offset(rightX, eyeY))
            }
            else -> {
                if (blink) {
                    drawLine(ink, Offset(leftX - eyeR, eyeY), Offset(leftX + eyeR, eyeY), strokeW, StrokeCap.Round)
                    drawLine(ink, Offset(rightX - eyeR, eyeY), Offset(rightX + eyeR, eyeY), strokeW, StrokeCap.Round)
                } else {
                    drawCircle(ink, eyeR, Offset(leftX, eyeY))
                    drawCircle(ink, eyeR, Offset(rightX, eyeY))
                }
                if (kind == KolobokKind.ANGRY) {
                    drawLine(ink, Offset(leftX - eyeR * 1.2f, eyeY - eyeR * 1.6f), Offset(leftX + eyeR, eyeY - eyeR * 0.6f), strokeW, StrokeCap.Round)
                    drawLine(ink, Offset(rightX + eyeR * 1.2f, eyeY - eyeR * 1.6f), Offset(rightX - eyeR, eyeY - eyeR * 0.6f), strokeW, StrokeCap.Round)
                }
                if (kind == KolobokKind.CRY) {
                    drawCircle(Color(0xFF38BDF8), eyeR * 0.9f, Offset(leftX, eyeY + eyeR * 2.1f + kotlin.math.abs(wave) * r * 0.14f))
                }
            }
        }

        // Mouth / accessory
        val mouthY = cy + r * 0.24f
        when (kind) {
            KolobokKind.LAUGH, KolobokKind.ROFL, KolobokKind.PARTY -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.44f, mouthY - r * 0.04f)
                    quadraticTo(cx, mouthY + r * 0.56f, cx + r * 0.44f, mouthY - r * 0.04f)
                    close()
                }
                drawPath(p, Color(0xFFB91C1C))
            }
            KolobokKind.SURPRISED, KolobokKind.SLEEP -> {
                drawCircle(ink, r * 0.18f, Offset(cx, mouthY + r * 0.1f))
            }
            KolobokKind.CRY, KolobokKind.ANGRY -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.34f, mouthY + r * 0.24f)
                    quadraticTo(cx, mouthY - r * 0.14f, cx + r * 0.34f, mouthY + r * 0.24f)
                }
                drawPath(p, ink, style = Stroke(width = strokeW, cap = StrokeCap.Round))
            }
            KolobokKind.THINK -> {
                drawLine(ink, Offset(cx - r * 0.26f, mouthY + r * 0.1f), Offset(cx + r * 0.28f, mouthY + r * 0.02f), strokeW, StrokeCap.Round)
            }
            KolobokKind.TONGUE -> {
                drawLine(ink, Offset(cx - r * 0.32f, mouthY), Offset(cx + r * 0.32f, mouthY), strokeW, StrokeCap.Round)
                drawRoundRect(Color(0xFFFB7185), Offset(cx - r * 0.15f, mouthY), Size(r * 0.30f, r * 0.36f), CornerRadius(r * 0.15f))
            }
            KolobokKind.COFFEE -> {
                drawRoundRect(Color(0xFF78350F), Offset(cx - r * 0.28f, mouthY - r * 0.06f), Size(r * 0.56f, r * 0.44f), CornerRadius(r * 0.12f))
                drawCircle(Color(0x99FFFFFF), r * 0.09f, Offset(cx, mouthY - r * 0.24f - kotlin.math.abs(wave) * r * 0.12f))
            }
            else -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.38f, mouthY)
                    quadraticTo(cx, mouthY + r * 0.38f, cx + r * 0.38f, mouthY)
                }
                drawPath(p, ink, style = Stroke(width = strokeW, cap = StrokeCap.Round))
            }
        }
    }
}
