package app.openisland.island

import androidx.compose.ui.graphics.toArgb
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openisland.core.IslandStore
import app.openisland.integrations.VisualizerManager
import app.openisland.settings.IslandSettings
import app.openisland.settings.IslandTheme
import app.openisland.settings.VisualizerMode
import kotlinx.coroutines.delay
import kotlin.math.sin

@Immutable
data class IslandColors(
    val background: Color,
    val surface: Color,
    val text: Color,
    val textDim: Color,
    val accent: Color,
    /** When set, drawn instead of [background] (album-tinted music card). */
    val backgroundBrush: androidx.compose.ui.graphics.Brush? = null,
)

/** Island text colour, provided by the overlay root so leaf composables can use it without plumbing. */
val LocalIslandText = androidx.compose.runtime.staticCompositionLocalOf { Color.White }

/** True when burn-in protection wants decorative animations (visualiser, pulses) to stop. */
val LocalReduceEffects = androidx.compose.runtime.staticCompositionLocalOf { false }

val Green = Color(0xFF34C759)
val Red = Color(0xFFFF453A)
val Orange = Color(0xFFFF9F0A)
val Yellow = Color(0xFFFFD60A)
val Blue = Color(0xFF0A84FF)

@Composable
fun rememberIslandColors(s: IslandSettings, artColor: Int?, tintFromArt: Boolean = false): IslandColors {
    val context = LocalContext.current
    val base = when (s.theme) {
        IslandTheme.DARK -> IslandColors(Color(0xFF000000), Color(0xFF1F1F25), Color.White, Color(0xFFA1A1AA), Color(s.accentColor))
        IslandTheme.AMOLED -> IslandColors(Color.Black, Color(0xFF141414), Color.White, Color(0xFF8E8E93), Color(s.accentColor))
        IslandTheme.LIGHT -> IslandColors(Color(0xFFF7F7FA), Color(0xFFE6E6EC), Color(0xFF0B0B0F), Color(0xFF5B5B66), Color(s.accentColor))
        IslandTheme.DYNAMIC -> if (Build.VERSION.SDK_INT >= 31) {
            val cs = dynamicDarkColorScheme(context)
            IslandColors(cs.surfaceContainerLowest, cs.surfaceContainerHigh, cs.onSurface, cs.onSurfaceVariant, cs.primary)
        } else IslandColors(Color.Black, Color(0xFF1F1F25), Color.White, Color(0xFFA1A1AA), Color(s.accentColor))
        IslandTheme.CUSTOM -> {
            val bg = Color(s.backgroundColor)
            val text = Color(s.textColor)
            IslandColors(bg, text.copy(alpha = 0.12f).compositeOver(bg), text, text.copy(alpha = 0.65f), Color(s.accentColor))
        }
    }
    val accent = if (s.useArtworkColors && artColor != null) Color(artColor) else base.accent
    // Open music card: tint the island with the cover's colour, fading down to the theme colour.
    val tinted = tintFromArt && s.useArtworkColors && artColor != null
    val tintTarget = if (tinted) deepTint(Color(artColor!!), s.theme == IslandTheme.LIGHT) else base.background
    val tint by androidx.compose.animation.animateColorAsState(tintTarget, androidx.compose.animation.core.tween(350), label = "tint")
    val bg = base.background.copy(alpha = s.opacity)
    if (tint == base.background) return base.copy(background = bg, accent = accent)
    val top = androidx.compose.ui.graphics.lerp(base.background, tint, 0.85f).copy(alpha = s.opacity)
    val bottom = androidx.compose.ui.graphics.lerp(base.background, tint, 0.35f).copy(alpha = s.opacity)
    return base.copy(
        background = androidx.compose.ui.graphics.lerp(base.background, tint, 0.6f).copy(alpha = s.opacity),
        surface = androidx.compose.ui.graphics.lerp(base.surface, tint, 0.5f).let { androidx.compose.ui.graphics.lerp(it, base.text, 0.12f) },
        accent = accent,
        backgroundBrush = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(top, bottom)),
    )
}

/** A cover colour made dark (or light, for the light theme) enough to sit behind white (or black) text. */
private fun deepTint(c: Color, light: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    if (light) { hsv[1] = hsv[1].coerceAtMost(0.35f); hsv[2] = 0.93f } else { hsv[1] = hsv[1].coerceAtMost(0.75f); hsv[2] = hsv[2].coerceIn(0.22f, 0.36f) }
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(
        red = red * a + bg.red * (1 - a),
        green = green * a + bg.green * (1 - a),
        blue = blue * a + bg.blue * (1 - a),
        alpha = 1f
    )
}

/** Spring that respects the user's animation speed and bounciness. */
fun <T> islandSpring(s: IslandSettings) = spring<T>(
    // Smooth, settles in about half a second at normal speed with only a hint of overshoot.
    dampingRatio = if (s.bouncyAnimations) 0.88f else Spring.DampingRatioNoBouncy,
    stiffness = (380f * s.animationSpeed * s.animationSpeed).coerceIn(40f, 3000f)
)

fun durationMs(s: IslandSettings, base: Int) = (base / s.animationSpeed).toInt().coerceIn(40, 2000)

/** Current wall time, refreshed every [periodMs] while [active]. */
@Composable
fun rememberNow(periodMs: Long = 1000, active: Boolean = true): State<Long> = produceState(System.currentTimeMillis(), periodMs, active) {
    value = System.currentTimeMillis()
    while (active) {
        val now = System.currentTimeMillis()
        delay(periodMs - now % periodMs + 5)
        value = System.currentTimeMillis()
    }
}

/** elapsedRealtime ticker for media progress. */
@Composable
fun rememberElapsed(periodMs: Long, active: Boolean): Long {
    val state = remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(active, periodMs) {
        state.longValue = android.os.SystemClock.elapsedRealtime()
        while (active) {
            delay(periodMs)
            state.longValue = android.os.SystemClock.elapsedRealtime()
        }
    }
    return state.longValue
}

@Composable
fun BitmapImage(bitmap: Bitmap?, size: Dp, corner: Dp, modifier: Modifier = Modifier, fallback: ImageVector? = null, tint: Color = Color.White) {
    if (bitmap != null) {
        val img = remember(bitmap) { bitmap.asImageBitmap() }
        Image(
            bitmap = img,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(RoundedCornerShape(corner))
        )
    } else if (fallback != null) {
        Icon(fallback, null, tint = tint, modifier = modifier.size(size))
    }
}

@Composable
fun IslandText(
    text: String,
    color: Color,
    size: Int = 14,
    weight: FontWeight = FontWeight.Medium,
    maxLines: Int = 1,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
) {
    Text(
        text = text,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
        style = TextStyle(
            fontSize = size.sp,
            fontWeight = weight,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            letterSpacing = if (mono) 0.sp else 0.1.sp,
            lineHeight = (size + 4).sp,
        )
    )
}

/** Visualiser bars: real FFT levels when available, otherwise a smooth pseudo-random dance. */
@Composable
fun VisualizerBars(
    playing: Boolean,
    mode: VisualizerMode,
    color: Color,
    height: Dp,
    modifier: Modifier = Modifier,
    bars: Int = 5,
    barWidth: Dp = 3.dp,
) {
    if (mode == VisualizerMode.OFF) return
    val reduce = LocalReduceEffects.current
    val real = mode == VisualizerMode.REAL && !VisualizerManager.failed
    val levels by IslandStore.visualizer.collectAsState()
    val transition = rememberInfiniteTransition(label = "viz")
    val phase by transition.animateFloat(
        0f, (2 * Math.PI).toFloat(),
        infiniteRepeatable(tween(1400, easing = androidx.compose.animation.core.LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    Row(
        modifier = modifier.height(height),
        horizontalArrangement = Arrangement.spacedBy(barWidth * 0.8f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until bars) {
            val f = when {
                !playing -> 0.18f
                reduce -> 0.3f + 0.1f * (i % 2)
                real && levels.any { it > 0.02f } -> levels.getOrElse(i % levels.size) { 0f }.coerceIn(0.12f, 1f)
                else -> {
                    val v = 0.55f + 0.45f * sin(phase * (1.0f + i * 0.37f) + i * 1.3f) * sin(phase * 0.5f + i)
                    v.coerceIn(0.15f, 1f)
                }
            }
            Box(
                Modifier
                    .width(barWidth)
                    .fillMaxHeight(f)
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
        }
    }
}

/** Round icon button used throughout the cards. */
@Composable
fun IslandIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    colors: IslandColors,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp,
    filled: Boolean = true,
    active: Boolean = false,
    tint: Color? = null,
    contentDescription: String? = null,
) {
    val bg = when {
        active -> colors.accent
        filled -> colors.surface
        else -> Color.Transparent
    }
    val fg = tint ?: if (active) Color.Black else colors.text
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.text),
                onClick = {
                    IslandStore.touch()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = fg, modifier = Modifier.size(iconSize))
    }
}

/** Pill-shaped text button (notification actions, timer presets). */
@Composable
fun IslandChip(text: String, colors: IslandColors, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Boolean = false) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (accent) colors.accent else colors.surface)
            .clickable {
                IslandStore.touch()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        IslandText(text, if (accent) Color.Black else colors.text, size = 13, weight = FontWeight.SemiBold)
    }
}

fun Color.luminanceApprox(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** Pulsing dot for recording / live indicators. */
@Composable
fun PulsingDot(color: Color, size: Dp = 8.dp) {
    if (LocalReduceEffects.current) {
        Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.6f)))
        return
    }
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(1f, 0.3f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = a)))
}
