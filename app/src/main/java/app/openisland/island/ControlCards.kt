package app.openisland.island

import android.content.Intent
import android.media.AudioManager
import androidx.compose.foundation.background
import app.openisland.util.AppInfo
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.KeyboardVoice
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.openisland.core.Expanded
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.core.WidgetHostManager
import app.openisland.integrations.BatteryState
import app.openisland.integrations.Brightness
import app.openisland.integrations.Flashlight
import app.openisland.integrations.SoundControls
import app.openisland.integrations.Tools
import app.openisland.settings.GestureAction
import app.openisland.settings.GestureBinding
import app.openisland.settings.IslandSettings
import app.openisland.util.Permissions
import app.openisland.util.formatDuration
import app.openisland.util.formatElapsed
import java.text.DateFormat
import java.util.Date

@Composable
private fun sliderColors(colors: IslandColors) = SliderDefaults.colors(
    thumbColor = colors.text,
    activeTrackColor = colors.accent,
    inactiveTrackColor = colors.surface,
)

@Composable
private fun Tile(icon: ImageVector, label: String, colors: IslandColors, active: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
        IslandIconButton(icon, onClick, colors, size = 52.dp, iconSize = 24.dp, active = active)
        Spacer(Modifier.height(6.dp))
        IslandText(label, colors.textDim, 11)
    }
}

// ---------------- shortcuts page ----------------

/** A built-in shortcut tile. App shortcuts are stored as "app:<package>". */
data class ShortcutSpec(val id: String, val label: String, val icon: ImageVector, val needsAccessibility: Boolean = false)

fun builtInShortcut(id: String): ShortcutSpec? = when (id) {
    "torch" -> ShortcutSpec(id, "Torch", Icons.Rounded.FlashlightOn)
    "sound" -> ShortcutSpec(id, "Sound mode", Icons.Rounded.NotificationsActive)
    "volume" -> ShortcutSpec(id, "Volume", Icons.Rounded.VolumeUp)
    "brightness" -> ShortcutSpec(id, "Brightness", Icons.Rounded.Brightness6)
    "timer" -> ShortcutSpec(id, "Timer", Icons.Rounded.Timer)
    "screenshot" -> ShortcutSpec(id, "Screenshot", Icons.Rounded.Screenshot, needsAccessibility = true)
    "widget" -> ShortcutSpec(id, "Widget", Icons.Rounded.Widgets)
    "assistant" -> ShortcutSpec(id, "Assistant", Icons.Rounded.KeyboardVoice)
    "lock" -> ShortcutSpec(id, "Lock", Icons.Rounded.Lock, needsAccessibility = true)
    "shade" -> ShortcutSpec(id, "Notifications", Icons.Rounded.Notifications, needsAccessibility = true)
    "recents" -> ShortcutSpec(id, "Recent apps", Icons.Rounded.Apps, needsAccessibility = true)
    "hide" -> ShortcutSpec(id, "Hide island", Icons.Rounded.VisibilityOff)
    else -> null
}

@Composable
private fun AppTile(pkg: String, colors: IslandColors) {
    val context = LocalContext.current
    val icon = remember(pkg) { AppInfo.icon(context, pkg, 128)?.asImageBitmap() }
    val label = remember(pkg) { AppInfo.label(context, pkg) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(colors.surface).clickable {
                IslandStore.touch()
                IslandStore.collapse()
                if (!AppInfo.launch(context, pkg)) IslandController.message("$label isn't installed")
            },
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) androidx.compose.foundation.Image(icon, label, Modifier.size(34.dp).clip(CircleShape))
            else Icon(Icons.Rounded.Apps, label, tint = colors.text, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(6.dp))
        IslandText(label, colors.textDim, 11)
    }
}

@Composable
private fun BuiltInTile(spec: ShortcutSpec, colors: IslandColors) {
    val context = LocalContext.current
    val torch by Flashlight.isOn.collectAsState()
    var ringer by remember { mutableIntStateOf(SoundControls.ringerMode(context)) }
    fun run(action: GestureAction) = IslandController.perform(GestureBinding(action))
    when (spec.id) {
        "torch" -> Tile(if (torch) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff, spec.label, colors, torch) {
            if (!Flashlight.toggle(context)) IslandController.message("No flashlight on this device")
        }
        "sound" -> Tile(ringerIcon(ringer), ringerLabel(ringer), colors) {
            run(GestureAction.CYCLE_SOUND_MODE)
            ringer = SoundControls.ringerMode(context)
        }
        "volume" -> Tile(spec.icon, spec.label, colors) { IslandStore.expand(Expanded.Volume) }
        "brightness" -> Tile(spec.icon, spec.label, colors) { IslandStore.expand(Expanded.Brightness) }
        "timer" -> Tile(spec.icon, spec.label, colors) { IslandStore.expand(Expanded.Timer) }
        "screenshot" -> Tile(spec.icon, spec.label, colors) { run(GestureAction.SCREENSHOT) }
        "widget" -> Tile(spec.icon, spec.label, colors) { run(GestureAction.WIDGET_CARD) }
        "assistant" -> Tile(spec.icon, spec.label, colors) { IslandStore.collapse(); run(GestureAction.ASSISTANT) }
        "lock" -> Tile(spec.icon, spec.label, colors) { run(GestureAction.LOCK_SCREEN) }
        "shade" -> Tile(spec.icon, spec.label, colors) { run(GestureAction.NOTIFICATION_SHADE) }
        "recents" -> Tile(spec.icon, spec.label, colors) { run(GestureAction.RECENTS) }
        "hide" -> Tile(spec.icon, spec.label, colors) { run(GestureAction.HIDE_TEMPORARILY) }
    }
}

/** The shortcuts page: clock, battery and the user's own grid of shortcuts (built-in and apps). */
@Composable
fun QuickPanel(s: IslandSettings, colors: IslandColors) {
    val context = LocalContext.current
    val now by rememberNow(15_000)
    val level by BatteryState.level.collectAsState()
    val charging by BatteryState.charging.collectAsState()

    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                IslandText(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now)), colors.text, 26, FontWeight.SemiBold)
                IslandText(DateFormat.getDateInstance(DateFormat.FULL).format(Date(now)), colors.textDim, 12)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (level >= 0) {
                    IslandText("$level%", if (charging) Green else colors.text, 15, FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp))
                    BatteryGlyph(level, charging, colors, 26.dp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (s.shortcutTiles.isEmpty()) {
            IslandText("No shortcuts yet.", colors.textDim, 13)
        }
        s.shortcutTiles.chunked(4).forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                row.forEach { id ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                        if (id.startsWith("app:")) AppTile(id.removePrefix("app:"), colors)
                        else builtInShortcut(id)?.let { BuiltInTile(it, colors) }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IslandChip("Edit shortcuts", colors, {
                IslandStore.collapse()
                runCatching {
                    context.startActivity(
                        android.content.Intent(context, app.openisland.ui.MainActivity::class.java)
                            .putExtra(app.openisland.ui.MainActivity.EXTRA_SCREEN, "shortcuts")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    )
                }
            })
        }
    }
}

fun ringerIcon(mode: Int) = when (mode) {
    AudioManager.RINGER_MODE_SILENT -> Icons.Rounded.NotificationsOff
    AudioManager.RINGER_MODE_VIBRATE -> Icons.Rounded.Vibration
    else -> Icons.Rounded.NotificationsActive
}

fun ringerLabel(mode: Int) = when (mode) {
    AudioManager.RINGER_MODE_SILENT -> "Silent"
    AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
    else -> "Ring"
}

// ---------------- volume ----------------

@Composable
fun VolumeCard(colors: IslandColors) {
    val context = LocalContext.current
    var ringer by remember { mutableIntStateOf(SoundControls.ringerMode(context)) }
    CardColumn {
        IslandText("Sound", colors.text, 16, FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(colors.surface).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(AudioManager.RINGER_MODE_NORMAL, AudioManager.RINGER_MODE_VIBRATE, AudioManager.RINGER_MODE_SILENT).forEach { mode ->
                val selected = ringer == mode
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(50))
                        .background(if (selected) colors.accent else Color.Transparent)
                        .clickable {
                            IslandStore.touch()
                            val (applied, ok) = SoundControls.setRingerMode(context, mode)
                            ringer = applied
                            if (!ok) IslandController.message("Allow Do Not Disturb access in OpenIsland to use Silent")
                        }
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(ringerIcon(mode), null, tint = if (selected) Color.Black else colors.text, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    IslandText(ringerLabel(mode), if (selected) Color.Black else colors.text, 12, FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SoundControls.streams.take(4).forEach { info ->
            val max = remember(info.stream) { SoundControls.max(context, info.stream) }
            val min = remember(info.stream) { SoundControls.min(context, info.stream) }
            var value by remember(info.stream) { mutableFloatStateOf(SoundControls.volume(context, info.stream).toFloat()) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                IslandText(info.label, colors.textDim, 12, modifier = Modifier.width(92.dp))
                Slider(
                    value = value,
                    onValueChange = {
                        IslandStore.interacting = true
                        value = it
                        if (!SoundControls.setVolume(context, info.stream, it.toInt())) {
                            value = SoundControls.volume(context, info.stream).toFloat()
                        }
                    },
                    onValueChangeFinished = { IslandStore.interacting = false },
                    valueRange = min.toFloat()..max.toFloat().coerceAtLeast(min + 1f),
                    colors = sliderColors(colors),
                    modifier = Modifier.weight(1f).height(32.dp)
                )
            }
        }
    }
}

// ---------------- brightness ----------------

@Composable
fun BrightnessCard(colors: IslandColors) {
    val context = LocalContext.current
    val canWrite = remember { Brightness.canWrite(context) }
    var value by remember { mutableFloatStateOf(Brightness.rawToFraction(Brightness.get(context))) }
    var adaptive by remember { mutableStateOf(Brightness.isAdaptive(context)) }
    CardColumn {
        IslandText("Brightness", colors.text, 16, FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        if (!canWrite) {
            IslandText("Android needs “Modify system settings” access before OpenIsland can change brightness.", colors.textDim, 13, maxLines = 3)
            Spacer(Modifier.height(10.dp))
            IslandChip("Grant access", colors, {
                IslandStore.collapse()
                runCatching { context.startActivity(Permissions.writeSettingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, accent = true)
            return@CardColumn
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Brightness6, null, tint = colors.textDim, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Slider(
                value = value,
                onValueChange = {
                    IslandStore.interacting = true
                    value = it
                    adaptive = false
                    Brightness.set(context, Brightness.fractionToRaw(it))
                },
                onValueChangeFinished = { IslandStore.interacting = false },
                colors = sliderColors(colors),
                modifier = Modifier.weight(1f)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.BrightnessAuto, null, tint = colors.textDim, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            IslandText("Adaptive brightness", colors.text, 14, modifier = Modifier.weight(1f))
            Switch(
                checked = adaptive,
                onCheckedChange = { adaptive = it; Brightness.setAdaptive(context, it); IslandStore.touch() },
                colors = SwitchDefaults.colors(checkedTrackColor = colors.accent, checkedThumbColor = Color.Black)
            )
        }
    }
}

// ---------------- flashlight ----------------

@Composable
fun FlashlightCard(colors: IslandColors) {
    val context = LocalContext.current
    val on by Flashlight.isOn.collectAsState()
    val max = remember { Flashlight.maxStrength(context) }
    var strength by remember { mutableFloatStateOf(Flashlight.currentStrength(context).toFloat()) }
    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IslandIconButton(
                if (on) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                { if (!Flashlight.toggle(context)) IslandController.message("No flashlight on this device") },
                colors, size = 60.dp, iconSize = 30.dp, active = on
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                IslandText("Flashlight", colors.text, 16, FontWeight.SemiBold)
                IslandText(if (on) "On" else "Off", if (on) Yellow else colors.textDim, 13)
            }
        }
        if (max > 1) {
            Spacer(Modifier.height(12.dp))
            IslandText("Brightness ${strength.toInt()} / $max", colors.textDim, 12)
            Slider(
                value = strength,
                onValueChange = {
                    IslandStore.interacting = true
                    strength = it
                    Flashlight.setStrength(context, it.toInt().coerceAtLeast(1))
                },
                onValueChangeFinished = { IslandStore.interacting = false },
                valueRange = 1f..max.toFloat(),
                steps = (max - 2).coerceAtLeast(0),
                colors = SliderDefaults.colors(thumbColor = colors.text, activeTrackColor = Yellow, inactiveTrackColor = colors.surface, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
            )
        } else {
            Spacer(Modifier.height(8.dp))
            IslandText("Brightness levels need Android 13+ and a supported flash.", colors.textDim, 11, maxLines = 2)
        }
    }
}

// ---------------- widget ----------------

@Composable
fun WidgetCard(s: IslandSettings, colors: IslandColors) {
    val context = LocalContext.current
    CardColumn {
        val id = s.widgetId
        val info = remember(id) { if (id == -1) null else android.appwidget.AppWidgetManager.getInstance(context).getAppWidgetInfo(id) }
        if (info == null) {
            IslandText("No widget chosen. Pick one in OpenIsland › Shortcuts.", colors.textDim, 13, maxLines = 2)
            return@CardColumn
        }
        val density = context.resources.displayMetrics.density
        val heightDp = (info.minHeight / density).coerceIn(90f, 320f)
        AndroidView(
            factory = { ctx -> WidgetHostManager.createView(ctx, id) ?: android.widget.FrameLayout(ctx) },
            modifier = Modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(16.dp))
        )
    }
}

// ---------------- timer & stopwatch ----------------

@Composable
fun TimerCard(s: IslandSettings, colors: IslandColors) {
    val timer by Tools.timer.collectAsState()
    val sw by Tools.stopwatch.collectAsState()
    val now by rememberNow(if (sw.running) 100 else 1000, timer.running || sw.running)
    var customMin by remember { mutableIntStateOf(3) }

    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Timer, null, tint = Orange, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            IslandText("Timer", colors.text, 15, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (timer.active) IslandText(formatDuration(timer.remaining(now)), if (timer.running) Orange else colors.textDim, 22, FontWeight.Medium, mono = true)
        }
        Spacer(Modifier.height(10.dp))
        if (timer.active) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IslandIconButton(if (timer.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, { Tools.toggleTimer() }, colors)
                IslandChip("+1 min", colors, { Tools.addToTimer(60_000) })
                IslandIconButton(Icons.Rounded.Stop, { Tools.cancelTimer() }, colors)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.timerPresetsMin.take(4).forEach { m ->
                    IslandChip("${m}m", colors, { Tools.startTimer(m * 60_000L) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IslandIconButton(Icons.Rounded.Remove, { customMin = (customMin - 1).coerceAtLeast(1) }, colors, size = 36.dp, iconSize = 18.dp)
                IslandText("$customMin min", colors.text, 15, FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp))
                IslandIconButton(Icons.Rounded.Add, { customMin = (customMin + 1).coerceAtMost(600) }, colors, size = 36.dp, iconSize = 18.dp)
                Spacer(Modifier.weight(1f))
                IslandChip("Start", colors, { Tools.startTimer(customMin * 60_000L) }, accent = true)
            }
        }

        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.surface))
        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AvTimer, null, tint = Orange, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            IslandText("Stopwatch", colors.text, 15, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            val e = sw.elapsed(now)
            IslandText(formatElapsed(e) + "." + ((e % 1000) / 100), if (sw.running) Orange else colors.textDim, 22, FontWeight.Medium, mono = true)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IslandIconButton(if (sw.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, { Tools.toggleStopwatch() }, colors, active = sw.running)
            IslandIconButton(Icons.Rounded.Flag, { Tools.lap() }, colors)
            IslandIconButton(Icons.Rounded.Refresh, { Tools.resetStopwatch() }, colors)
        }
        sw.laps.take(3).forEachIndexed { i, lap ->
            IslandText("Lap ${sw.laps.size - i}   ${formatElapsed(lap)}", colors.textDim, 12, mono = true, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
