package app.openisland.island

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openisland.core.ChargingActivity
import app.openisland.core.ChronoActivity
import app.openisland.core.FlashlightActivity
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.core.LiveActivity
import app.openisland.core.LiveUpdateActivity
import app.openisland.core.MediaActivity
import app.openisland.core.NavigationActivity
import app.openisland.core.NotifAction
import app.openisland.core.NotificationItem
import app.openisland.core.ProgressActivity
import app.openisland.settings.Integration
import app.openisland.settings.IslandSettings
import app.openisland.util.formatDuration
import app.openisland.util.formatElapsed

@Composable
fun CardColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(18.dp), content = content)
}

@Composable
fun ActivityCard(a: LiveActivity, s: IslandSettings, colors: IslandColors) {
    when (a) {
        is MediaActivity -> MediaCard(a, s, colors)
        is ChronoActivity -> ChronoCard(a, colors)
        is NavigationActivity -> NavigationCard(a, colors)
        is ProgressActivity -> ProgressCard(a, colors)
        is LiveUpdateActivity -> LiveUpdateCard(a, colors)
        is ChargingActivity -> ChargingCard(a, colors)
        is FlashlightActivity -> FlashlightCard(colors)
    }
}

// ---------------- media ----------------

@Composable
private fun MediaCard(m: MediaActivity, s: IslandSettings, colors: IslandColors) {
    val now = rememberElapsed(500, m.isPlaying)
    val live = if (m.isPlaying) m.positionMs + ((now - m.positionUpdatedAt) * m.speed).toLong() else m.positionMs
    val position = if (m.durationMs > 0) live.coerceIn(0, m.durationMs) else live.coerceAtLeast(0)
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val media = IslandController.media()

    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable { IslandController.openActivity(m) }) {
                BitmapImage(m.art, 60.dp, 14.dp, fallback = Icons.Rounded.MusicNote, tint = colors.accent)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                IslandText(m.title, colors.text, 16, FontWeight.SemiBold)
                IslandText(m.artist.ifBlank { m.appLabel }, colors.textDim, 13)
            }
            Spacer(Modifier.width(8.dp))
            VisualizerBars(m.isPlaying, s.visualizer, colors.accent, 24.dp, bars = 5, barWidth = 3.5.dp)
        }
        if (m.durationMs > 0) {
            Spacer(Modifier.height(10.dp))
            Slider(
                value = if (dragging) dragValue else position.toFloat() / m.durationMs,
                onValueChange = {
                    if (!m.canSeek) return@Slider
                    dragging = true
                    IslandStore.interacting = true
                    dragValue = it
                },
                onValueChangeFinished = {
                    if (dragging) media?.seekTo((dragValue * m.durationMs).toLong())
                    dragging = false
                    IslandStore.interacting = false
                },
                enabled = m.canSeek,
                colors = SliderDefaults.colors(
                    thumbColor = colors.text,
                    activeTrackColor = colors.accent,
                    inactiveTrackColor = colors.surface,
                    disabledThumbColor = Color.Transparent,
                    disabledActiveTrackColor = colors.accent,
                    disabledInactiveTrackColor = colors.surface,
                ),
                modifier = Modifier.height(24.dp)
            )
            Row(Modifier.fillMaxWidth()) {
                val shown = if (dragging) (dragValue * m.durationMs).toLong() else position
                IslandText(formatElapsed(shown), colors.textDim, 11, mono = true)
                Spacer(Modifier.weight(1f))
                IslandText("-" + formatElapsed((m.durationMs - shown).coerceAtLeast(0)), colors.textDim, 11, mono = true)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IslandIconButton(Icons.Rounded.SkipPrevious, { media?.previous() }, colors, filled = false, iconSize = 30.dp)
            IslandIconButton(
                if (m.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, { media?.playPause() }, colors,
                size = 58.dp, iconSize = 34.dp
            )
            IslandIconButton(Icons.Rounded.SkipNext, { media?.next() }, colors, filled = false, iconSize = 30.dp)
        }
    }
}

// ---------------- timers, calls, recorders ----------------

@Composable
private fun ChronoCard(c: ChronoActivity, colors: IslandColors) {
    val fast = c.integration == Integration.STOPWATCH && c.internal
    val now by rememberNow(if (fast) 100 else 1000, c.pausedValueMs == null)
    val value = c.valueMs(now)
    val (glyph, tint) = chronoGlyph(c)
    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (c.icon != null && !c.internal) BitmapImage(c.icon, 40.dp, 50.dp)
            else Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(glyph, null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                IslandText(c.title, colors.text, 15, FontWeight.SemiBold)
                IslandText(listOf(c.subtitle, c.appLabel).filter { it.isNotBlank() }.distinct().joinToString(" · "), colors.textDim, 12)
            }
            if (c.totalMs > 0 && c.countDown) {
                ProgressRing(value.toFloat() / c.totalMs, tint, colors.surface, 34.dp, 3.5.dp)
            }
        }
        Spacer(Modifier.height(10.dp))
        val text = when {
            c.countDown -> formatDuration(value)
            fast -> formatElapsed(value) + "." + ((value % 1000) / 100)
            else -> formatElapsed(value)
        }
        IslandText(text, if (c.pausedValueMs != null) colors.textDim else tint, 40, FontWeight.Light, mono = true)
        if (c.actions.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            ActionRow(c.actions, colors, c.notificationKey)
        }
        if (c.internal && c.integration == Integration.STOPWATCH) {
            val sw by app.openisland.integrations.Tools.stopwatch.collectAsState()
            sw.laps.take(3).forEachIndexed { i, lap ->
                IslandText("Lap ${sw.laps.size - i}   ${formatElapsed(lap)}", colors.textDim, 12, mono = true, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

// ---------------- navigation ----------------

@Composable
private fun NavigationCard(n: NavigationActivity, colors: IslandColors) {
    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Blue.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                BitmapImage(n.maneuverIcon, 40.dp, 4.dp, fallback = Icons.Rounded.Navigation, tint = Blue)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                IslandText(n.distance, colors.text, 24, FontWeight.Bold)
                IslandText(n.instruction, colors.text, 14, maxLines = 2)
            }
        }
        if (n.eta.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            IslandText(n.eta, colors.textDim, 13)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IslandChip("Open Maps", colors, { IslandController.openActivity(n) }, accent = true)
            Spacer(Modifier.width(8.dp))
            n.actions.take(2).forEach { a ->
                IslandChip(a.title, colors, { IslandController.runAction(a, null) })
                Spacer(Modifier.width(8.dp))
            }
        }
    }
}

// ---------------- progress ----------------

@Composable
private fun ProgressCard(p: ProgressActivity, colors: IslandColors) {
    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BitmapImage(p.appIcon, 40.dp, 50.dp, fallback = Icons.Rounded.Download, tint = colors.accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                IslandText(p.title, colors.text, 15, FontWeight.SemiBold)
                IslandText(p.text.ifBlank { p.appLabel }, colors.textDim, 12)
            }
            if (!p.indeterminate) IslandText("${(p.fraction * 100).toInt()}%", colors.text, 18, FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(colors.surface)) {
            if (p.indeterminate) {
                ProgressRing(null, colors.accent, Color.Transparent, 8.dp, 2.dp)
            } else {
                Box(Modifier.fillMaxWidth(p.fraction).fillMaxHeight().clip(RoundedCornerShape(50)).background(colors.accent))
            }
        }
        Spacer(Modifier.height(12.dp))
        IslandChip("Open ${p.appLabel}", colors, { IslandController.openActivity(p) })
    }
}

// ---------------- live updates (sports, deliveries, rides…) ----------------

@Composable
private fun LiveUpdateCard(l: LiveUpdateActivity, colors: IslandColors) {
    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BitmapImage(l.appIcon, 18.dp, 50.dp)
            Spacer(Modifier.width(8.dp))
            IslandText(l.appLabel, colors.textDim, 12, modifier = Modifier.weight(1f))
            PulsingDot(Red, 7.dp)
            Spacer(Modifier.width(6.dp))
            IslandText("LIVE", Red, 11, FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (l.largeIcon != null) {
                BitmapImage(l.largeIcon, 48.dp, 12.dp)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                IslandText(l.title, colors.text, 18, FontWeight.Bold, maxLines = 2)
                if (l.text.isNotBlank()) IslandText(l.text, colors.text, 14, maxLines = 3)
                if (l.subText.isNotBlank()) IslandText(l.subText, colors.textDim, 12)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IslandChip("Open", colors, { IslandController.openActivity(l) }, accent = true)
            Spacer(Modifier.width(8.dp))
            ActionRow(l.actions.take(2), colors, null, wrap = false)
        }
    }
}

// ---------------- charging ----------------

@Composable
private fun ChargingCard(c: ChargingActivity, colors: IslandColors) {
    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Bolt, null, tint = Green, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                IslandText(c.plugLabel.ifBlank { "Charging" }, colors.text, 15, FontWeight.SemiBold)
                c.chargeTimeRemainingMs?.let { IslandText("Full in about ${formatDuration(it, false)}", colors.textDim, 12) }
            }
            IslandText("${c.level}%", Green, 28, FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(50)).background(colors.surface)) {
            Box(Modifier.fillMaxWidth(c.level / 100f).fillMaxHeight().clip(RoundedCornerShape(50)).background(Green))
        }
        Spacer(Modifier.height(12.dp))
        Row {
            c.temperatureC?.let { StatPill("Temperature", "%.1f °C".format(it), colors, Modifier.weight(1f)) }
            Spacer(Modifier.width(8.dp))
            c.voltageMv?.let { StatPill("Voltage", "%.2f V".format(it / 1000f), colors, Modifier.weight(1f)) }
        }
    }
}

@Composable
fun StatPill(label: String, value: String, colors: IslandColors, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(colors.surface).padding(horizontal = 12.dp, vertical = 8.dp)) {
        IslandText(label, colors.textDim, 11)
        IslandText(value, colors.text, 15, FontWeight.SemiBold)
    }
}

// ---------------- notifications ----------------

@Composable
fun NotificationCard(n: NotificationItem, colors: IslandColors) {
    var replyAction by remember(n.key) { mutableStateOf<NotifAction?>(null) }
    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BitmapImage(n.appIcon, 18.dp, 50.dp, fallback = Icons.Rounded.NotificationsActive, tint = colors.accent)
            Spacer(Modifier.width(8.dp))
            IslandText(
                listOfNotNull(n.appLabel, n.conversationTitle).joinToString(" · "),
                colors.textDim, 12, modifier = Modifier.weight(1f)
            )
            IslandText(android.text.format.DateUtils.getRelativeTimeSpanString(n.postedAt, System.currentTimeMillis(), 60_000).toString(), colors.textDim, 11)
            Spacer(Modifier.width(6.dp))
            IslandIconButton(Icons.Rounded.Close, { IslandController.dismissNotification(n, clearFromShade = true) }, colors, size = 28.dp, iconSize = 16.dp)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { IslandController.openNotification(n) },
            verticalAlignment = Alignment.Top
        ) {
            if (n.largeIcon != null) {
                BitmapImage(n.largeIcon, 44.dp, 50.dp)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                IslandText(n.title, colors.text, 15, FontWeight.SemiBold, maxLines = 2)
                if (n.text.isNotBlank()) IslandText(n.text, colors.text.copy(alpha = 0.86f), 14, FontWeight.Normal, maxLines = 5)
            }
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.OpenInNew, null, tint = colors.textDim, modifier = Modifier.size(16.dp))
        }
        n.bigPicture?.let { pic ->
            Spacer(Modifier.height(10.dp))
            val img = remember(pic) { pic.asImageBitmapSafe() }
            if (img != null) {
                androidx.compose.foundation.Image(
                    img, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(RoundedCornerShape(14.dp))
                )
            }
        }
        val reply = replyAction
        if (reply != null) {
            Spacer(Modifier.height(12.dp))
            ReplyField(reply, n.key, colors) { replyAction = null }
        } else if (n.actions.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            ActionRow(n.actions, colors, n.key, onReply = { replyAction = it })
        }
    }
}

private fun android.graphics.Bitmap.asImageBitmapSafe() = runCatching { asImageBitmap() }.getOrNull()

@Composable
fun ActionRow(
    actions: List<NotifAction>,
    colors: IslandColors,
    notificationKey: String?,
    wrap: Boolean = true,
    onReply: ((NotifAction) -> Unit)? = null,
) {
    Row(
        modifier = if (wrap) Modifier.fillMaxWidth() else Modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        actions.forEachIndexed { i, a ->
            IslandChip(
                a.title, colors,
                onClick = {
                    if (a.isReply && onReply != null) onReply(a)
                    else IslandController.runAction(a, notificationKey)
                },
                modifier = if (wrap) Modifier.weight(1f) else Modifier,
                accent = i == 0 && a.isReply
            )
        }
    }
}

@Composable
private fun ReplyField(action: NotifAction, key: String, colors: IslandColors, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    DisposableEffect(Unit) {
        IslandController.setFocusable(true)
        IslandStore.interacting = true
        onDispose {
            IslandStore.interacting = false
            IslandController.setFocusable(false)
        }
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    fun send() {
        if (text.isBlank()) return
        IslandController.reply(action, key, text.trim())
        keyboard?.hide()
        onClose()
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(colors.surface).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
            if (text.isEmpty()) IslandText(action.title.ifBlank { "Reply" } + "…", colors.textDim, 14)
            BasicTextField(
                value = text,
                onValueChange = { text = it; IslandStore.touch() },
                textStyle = TextStyle(color = colors.text, fontSize = 14.sp),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
        }
        IslandIconButton(Icons.Rounded.Close, { keyboard?.hide(); onClose() }, colors, size = 36.dp, iconSize = 18.dp, filled = false)
        IslandIconButton(Icons.Rounded.Send, { send() }, colors, size = 40.dp, iconSize = 20.dp, active = true)
    }
}
