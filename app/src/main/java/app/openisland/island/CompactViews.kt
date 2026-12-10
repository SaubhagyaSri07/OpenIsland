package app.openisland.island

import android.media.AudioManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.openisland.core.ChargingActivity
import app.openisland.core.ChronoActivity
import app.openisland.core.FlashlightActivity
import app.openisland.core.Focus
import app.openisland.core.LiveActivity
import app.openisland.core.LiveUpdateActivity
import app.openisland.core.MediaActivity
import app.openisland.core.NavigationActivity
import app.openisland.core.NotificationItem
import app.openisland.core.ProgressActivity
import app.openisland.core.TransientEvent
import app.openisland.integrations.BatteryState
import app.openisland.settings.IdleMode
import app.openisland.settings.Integration
import app.openisland.settings.IslandSettings
import app.openisland.util.formatDuration
import app.openisland.util.formatElapsed
import java.text.DateFormat
import java.util.Date

/** Content of the collapsed island for the current focus. Each branch sets its own size. */
@Composable
fun CompactContent(focus: Focus, s: IslandSettings, colors: IslandColors) {
    val h = s.collapsedHeightDp.dp
    when (focus) {
        Focus.Idle -> IdleContent(s, colors, h)
        is Focus.Activity -> CompactActivity(focus.activity, s, colors, h)
        is Focus.Notification -> CompactNotification(focus.item, s, colors, h)
        is Focus.Transient -> CompactTransient(focus.event, s, colors, h)
    }
}

@Composable
private fun IdleContent(s: IslandSettings, colors: IslandColors, h: Dp) {
    when (s.idleMode) {
        IdleMode.PILL, IdleMode.HIDDEN -> Box(Modifier.width(s.collapsedWidthDp.dp).height(h))
        IdleMode.CLOCK, IdleMode.BATTERY, IdleMode.CLOCK_BATTERY -> {
            val now by rememberNow(15_000)
            val level by BatteryState.level.collectAsState()
            val charging by BatteryState.charging.collectAsState()
            SplitRow(s.compactActivityWidthDp.dp * 0.85f, h, left = {
                if (s.idleMode != IdleMode.BATTERY) {
                    IslandText(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now)), colors.text, 13, FontWeight.SemiBold)
                } else BatteryGlyph(level, charging, colors)
            }, right = {
                if (s.idleMode == IdleMode.CLOCK) {
                    IslandText(DateFormat.getDateInstance(DateFormat.SHORT).format(Date(now)), colors.textDim, 12)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IslandText("${level.coerceAtLeast(0)}%", if (charging) Green else colors.text, 13, FontWeight.SemiBold)
                        if (s.idleMode == IdleMode.CLOCK_BATTERY) { Spacer(Modifier.width(4.dp)); BatteryGlyph(level, charging, colors) }
                    }
                }
            })
        }
    }
}

/** Left and right slots around the camera cut-out. */
@Composable
fun SplitRow(width: Dp, height: Dp, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    Row(
        modifier = Modifier.width(width).height(height).padding(horizontal = height * 0.28f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(contentAlignment = Alignment.CenterStart) { left() }
        Box(contentAlignment = Alignment.CenterEnd) { right() }
    }
}

@Composable
private fun CompactActivity(a: LiveActivity, s: IslandSettings, colors: IslandColors, h: Dp) {
    val w = s.compactActivityWidthDp.dp
    val icon = h * 0.62f
    when (a) {
        is MediaActivity -> SplitRow(w, h, left = {
            BitmapImage(a.art, icon, 6.dp, fallback = Icons.Rounded.MusicNote, tint = colors.accent)
        }, right = {
            if (a.isPlaying) VisualizerBars(true, s.visualizer, colors.accent, icon * 0.9f, bars = 4, barWidth = 3.dp)
            else Icon(Icons.Rounded.Pause, null, tint = colors.textDim, modifier = Modifier.size(icon))
        })
        is ChronoActivity -> {
            val now by rememberNow(1000, a.pausedValueMs == null)
            val (glyph, tint) = chronoGlyph(a)
            val value = a.valueMs(now)
            SplitRow(w, h, left = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (a.integration == Integration.RECORDER) { PulsingDot(Red); Spacer(Modifier.width(6.dp)) }
                    Icon(glyph, null, tint = tint, modifier = Modifier.size(icon))
                }
            }, right = {
                IslandText(
                    if (a.countDown) formatDuration(value) else formatElapsed(value),
                    if (a.pausedValueMs != null) colors.textDim else tint, 14, FontWeight.SemiBold, mono = true
                )
            })
        }
        is NavigationActivity -> SplitRow(w, h, left = {
            BitmapImage(a.maneuverIcon, icon, 4.dp, fallback = Icons.Rounded.Navigation, tint = Blue)
        }, right = {
            IslandText(a.distance.ifBlank { a.instruction }, colors.text, 13, FontWeight.SemiBold, modifier = Modifier.width(w * 0.42f))
        })
        is ProgressActivity -> SplitRow(w, h, left = {
            BitmapImage(a.appIcon, icon, 50.dp, fallback = Icons.Rounded.Download, tint = colors.accent)
        }, right = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!a.indeterminate) {
                    IslandText("${(a.fraction * 100).toInt()}%", colors.textDim, 12, FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp))
                }
                ProgressRing(if (a.indeterminate) null else a.fraction, colors.accent, colors.surface, icon)
            }
        })
        is LiveUpdateActivity -> SplitRow(w, h, left = {
            BitmapImage(a.largeIcon ?: a.appIcon, icon, 50.dp, fallback = Icons.Rounded.Sensors, tint = colors.accent)
        }, right = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IslandText(a.title.ifBlank { a.text }, colors.text, 13, FontWeight.SemiBold, modifier = Modifier.width(w * 0.48f))
            }
        })
        is ChargingActivity -> SplitRow(w, h, left = {
            Icon(Icons.Rounded.Bolt, null, tint = Green, modifier = Modifier.size(icon))
        }, right = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IslandText("${a.level}%", Green, 13, FontWeight.SemiBold)
                Spacer(Modifier.width(4.dp))
                BatteryGlyph(a.level, true, colors)
            }
        })
        is FlashlightActivity -> SplitRow(w, h, left = {
            Icon(Icons.Rounded.FlashlightOn, null, tint = Yellow, modifier = Modifier.size(icon))
        }, right = {
            IslandText(if (a.maxStrength > 1) "${a.strength}/${a.maxStrength}" else "On", Yellow, 13, FontWeight.SemiBold)
        })
    }
}

fun chronoGlyph(a: ChronoActivity): Pair<ImageVector, Color> = when (a.integration) {
    Integration.CALL -> Icons.Rounded.Call to Green
    Integration.RECORDER -> Icons.Rounded.Mic to Red
    Integration.STOPWATCH -> Icons.Rounded.AvTimer to Orange
    else -> Icons.Rounded.Timer to Orange
}

@Composable
private fun CompactNotification(n: NotificationItem, s: IslandSettings, colors: IslandColors, h: Dp) {
    val height = maxOf(h + 16.dp, 50.dp)
    Row(
        modifier = Modifier.width(minOf(s.expandedWidthDp.dp, 340.dp)).height(height).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            BitmapImage(n.largeIcon ?: n.appIcon, height - 16.dp, 50.dp, fallback = Icons.Rounded.NotificationsActive, tint = colors.accent)
            if (n.largeIcon != null && n.appIcon != null) {
                BitmapImage(
                    n.appIcon, 14.dp, 50.dp,
                    modifier = Modifier.align(Alignment.BottomEnd).border(1.5.dp, colors.background.copy(alpha = 1f), RoundedCornerShape(50))
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            val header = listOfNotNull(n.title.ifBlank { null }, n.conversationTitle).joinToString(" · ")
            IslandText(header.ifBlank { n.appLabel }, colors.text, 13, FontWeight.SemiBold)
            if (n.text.isNotBlank()) IslandText(n.text, colors.textDim, 12)
        }
        Spacer(Modifier.width(8.dp))
        IslandText(n.appLabel, colors.textDim, 10, modifier = Modifier.width(56.dp))
    }
}

@Composable
private fun CompactTransient(e: TransientEvent, s: IslandSettings, colors: IslandColors, h: Dp) {
    val w = minOf(s.expandedWidthDp.dp * 0.78f, 290.dp)
    val icon = h * 0.62f
    when (e) {
        is TransientEvent.ChargingStarted -> ChargingAnimation(e.level, e.plugLabel.ifBlank { "Charging" }, s, colors, h)
        is TransientEvent.ChargingStopped -> TransientRow(w, h, Icons.Rounded.BatteryFull, colors.textDim, "Not charging", "${e.level}%", colors.text, icon)
        is TransientEvent.FullyCharged -> TransientRow(w, h, Icons.Rounded.BatteryChargingFull, Green, "Fully charged", "${e.level}%", Green, icon)
        is TransientEvent.LowBattery -> TransientRow(w, h, Icons.Rounded.BatteryAlert, Red, "Low battery", "${e.level}%", Red, icon)
        is TransientEvent.SoundMode -> when (e.mode) {
            AudioManager.RINGER_MODE_SILENT -> TransientRow(w, h, Icons.Rounded.NotificationsOff, Red, "Silent", "", colors.text, icon)
            AudioManager.RINGER_MODE_VIBRATE -> TransientRow(w, h, Icons.Rounded.Vibration, Orange, "Vibrate", "", colors.text, icon)
            else -> TransientRow(w, h, Icons.Rounded.NotificationsActive, colors.accent, "Ring", "", colors.text, icon)
        }
        is TransientEvent.AudioDevice -> TransientRow(
            w, h, if (e.isBluetooth) Icons.Rounded.Bluetooth else Icons.Rounded.Headphones,
            if (e.connected) Blue else colors.textDim, e.name, if (e.connected) "Connected" else "Disconnected",
            if (e.connected) Blue else colors.textDim, icon
        )
        is TransientEvent.Flashlight -> TransientRow(
            w, h, if (e.on) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
            if (e.on) Yellow else colors.textDim, "Flashlight", if (e.on) "On" else "Off", colors.text, icon
        )
        is TransientEvent.Volume -> Row(
            Modifier.width(w).height(h).padding(horizontal = h * 0.3f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.VolumeUp, null, tint = colors.text, modifier = Modifier.size(icon))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)).background(colors.surface)) {
                Box(Modifier.fillMaxWidth(if (e.max > 0) e.level.toFloat() / e.max else 0f).fillMaxHeight().background(colors.text))
            }
        }
        is TransientEvent.TimerFinished -> {
            val t = rememberInfiniteTransition(label = "alarm")
            val scale by t.animateFloat(0.85f, 1.1f, infiniteRepeatable(tween(400), RepeatMode.Reverse), label = "s")
            Row(
                Modifier.width(w).height(h + 10.dp).padding(horizontal = h * 0.3f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Alarm, null, tint = Orange, modifier = Modifier.size(icon * scale))
                Spacer(Modifier.width(10.dp))
                IslandText(e.label, colors.text, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IslandText("Tap to stop", colors.textDim, 12)
            }
        }
        is TransientEvent.Message -> TransientRow(w, h, Icons.Rounded.Info, colors.accent, e.text, "", colors.text, icon, maxLines = 2)
    }
}

@Composable
private fun TransientRow(
    w: Dp, h: Dp, icon: ImageVector, iconTint: Color, label: String, value: String, valueColor: Color, iconSize: Dp,
    maxLines: Int = 1,
    labelColor: Color = LocalIslandText.current,
) {
    Row(
        Modifier.width(w).height(if (maxLines > 1) h + 14.dp else h).padding(horizontal = h * 0.3f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(iconSize))
        Spacer(Modifier.width(10.dp))
        IslandText(label, labelColor, 13, FontWeight.SemiBold, maxLines, Modifier.weight(1f))
        if (value.isNotBlank()) IslandText(value, valueColor, 13, FontWeight.SemiBold)
    }
}

@Composable
private fun ChargingAnimation(level: Int, label: String, s: IslandSettings, colors: IslandColors, h: Dp) {
    val t = rememberInfiniteTransition(label = "charge")
    val shimmer by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Restart), label = "shimmer")
    val w = minOf(s.expandedWidthDp.dp * 0.82f, 300.dp)
    Row(
        Modifier.width(w).height(h + 14.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            IslandText(label, colors.textDim, 12)
            IslandText("$level%", Green, 18, FontWeight.Bold)
        }
        // Battery body with animated fill and a sweeping shine.
        Canvas(Modifier.width(52.dp).height(24.dp)) {
            val stroke = 2.dp.toPx()
            val bodyW = size.width - 5.dp.toPx()
            drawRoundRect(color = Green.copy(alpha = 0.5f), size = Size(bodyW, size.height), cornerRadius = CornerRadius(6.dp.toPx()), style = Stroke(stroke))
            drawRoundRect(
                color = Green.copy(alpha = 0.5f),
                topLeft = Offset(bodyW + 1.dp.toPx(), size.height * 0.3f),
                size = Size(3.dp.toPx(), size.height * 0.4f),
                cornerRadius = CornerRadius(2.dp.toPx())
            )
            val inner = stroke * 1.6f
            val fillW = (bodyW - inner * 2) * (level / 100f).coerceIn(0.04f, 1f)
            drawRoundRect(color = Green, topLeft = Offset(inner, inner), size = Size(fillW, size.height - inner * 2), cornerRadius = CornerRadius(3.dp.toPx()))
            val sx = inner + fillW * shimmer
            drawRect(color = Color.White.copy(alpha = 0.35f * (1 - shimmer)), topLeft = Offset(sx, inner), size = Size(4.dp.toPx().coerceAtMost(fillW), size.height - inner * 2))
        }
    }
}

@Composable
fun BatteryGlyph(level: Int, charging: Boolean, colors: IslandColors, width: Dp = 22.dp) {
    val color = when {
        charging -> Green
        level in 0..15 -> Red
        else -> colors.text
    }
    Canvas(Modifier.width(width).height(width * 0.5f)) {
        val stroke = 1.2.dp.toPx()
        val bodyW = size.width - 2.5.dp.toPx()
        drawRoundRect(color = color.copy(alpha = 0.45f), size = Size(bodyW, size.height), cornerRadius = CornerRadius(3.dp.toPx()), style = Stroke(stroke))
        drawRoundRect(color = color.copy(alpha = 0.45f), topLeft = Offset(bodyW + 0.8.dp.toPx(), size.height * 0.3f), size = Size(1.5.dp.toPx(), size.height * 0.4f))
        val inner = stroke * 1.5f
        drawRoundRect(
            color = color,
            topLeft = Offset(inner, inner),
            size = Size((bodyW - inner * 2) * (level.coerceIn(0, 100) / 100f), size.height - inner * 2),
            cornerRadius = CornerRadius(1.5.dp.toPx())
        )
    }
}

/** Circular progress; null = indeterminate spinner. */
@Composable
fun ProgressRing(fraction: Float?, color: Color, track: Color, size: Dp, stroke: Dp = 3.dp) {
    val t = rememberInfiniteTransition(label = "ring")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = androidx.compose.animation.core.LinearEasing)), label = "spin")
    Canvas(Modifier.size(size)) {
        val sw = stroke.toPx()
        val arcSize = Size(this.size.width - sw, this.size.height - sw)
        val tl = Offset(sw / 2, sw / 2)
        drawArc(track, 0f, 360f, false, tl, arcSize, style = Stroke(sw))
        if (fraction == null) drawArc(color, spin, 90f, false, tl, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
        else drawArc(color, -90f, 360f * fraction, false, tl, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
    }
}
