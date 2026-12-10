package app.openisland.island

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.core.MediaActivity
import app.openisland.settings.IslandSettings
import app.openisland.util.AppInfo
import app.openisland.util.formatElapsed

private val ART = 76.dp

/**
 * Compact player card: artwork on the left; title, artist, progress and times beside it; transport
 * controls underneath with the audio output on the right.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaCard(m: MediaActivity, s: IslandSettings, colors: IslandColors) {
    val context = LocalContext.current
    val now = rememberElapsed(500, m.isPlaying)
    val live = if (m.isPlaying) m.positionMs + ((now - m.positionUpdatedAt) * m.speed).toLong() else m.positionMs
    val position = if (m.durationMs > 0) live.coerceIn(0, m.durationMs) else live.coerceAtLeast(0)
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val media = IslandController.media()
    val reduce = LocalReduceEffects.current
    val appIcon = remember(m.sourcePackage) { AppInfo.icon(context, m.sourcePackage, 72) }

    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { IslandController.openActivity(m) }) {
                BitmapImage(m.art, ART, 12.dp, fallback = Icons.Rounded.MusicNote, tint = colors.accent)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // No scrolling title: basicMarquee takes sideways drags, which stopped the pages
                    // from being swiped when the swipe started on the title.
                    val marquee = Modifier
                    Column(Modifier.weight(1f)) {
                        IslandText(m.title, colors.text, 16, FontWeight.SemiBold, modifier = marquee)
                        IslandText(m.artist.ifBlank { m.appLabel }, colors.textDim, 13, modifier = marquee)
                    }
                    Spacer(Modifier.width(8.dp))
                    if (appIcon != null) {
                        BitmapImage(appIcon, 24.dp, 7.dp, modifier = Modifier.clickable { IslandController.openActivity(m) })
                    } else {
                        VisualizerBars(m.isPlaying, s.visualizer, colors.accent, 18.dp, bars = 4, barWidth = 3.dp)
                    }
                }
                if (m.durationMs > 0) {
                    Spacer(Modifier.height(10.dp))
                    val fraction = if (dragging) dragValue else position.toFloat() / m.durationMs
                    SeekBar(
                        fraction = fraction,
                        enabled = m.canSeek,
                        colors = colors,
                        onDragNow = { f -> dragging = true; IslandStore.interacting = true; dragValue = f },
                        onDoneNow = {
                            if (dragging) media?.seekTo((dragValue * m.durationMs).toLong())
                            dragging = false
                            IslandStore.interacting = false
                        },
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth()) {
                        val shown = if (dragging) (dragValue * m.durationMs).toLong() else position
                        IslandText(formatElapsed(shown), colors.textDim, 11, mono = true)
                        Spacer(Modifier.weight(1f))
                        IslandText(formatElapsed(m.durationMs), colors.textDim, 11, mono = true)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(ART - 8.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IslandIconButton(Icons.Rounded.SkipPrevious, { media?.previous() }, colors, filled = false, iconSize = 30.dp)
                IslandIconButton(
                    if (m.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, { media?.playPause() }, colors,
                    filled = false, size = 48.dp, iconSize = 36.dp,
                )
                IslandIconButton(Icons.Rounded.SkipNext, { media?.next() }, colors, filled = false, iconSize = 30.dp)
            }
            IslandIconButton(outputIcon(context), { openOutputSwitcher(context, m.sourcePackage) }, colors, filled = false, iconSize = 22.dp)
        }
    }
}

/** Thin progress bar; tap or drag to seek. */
@Composable
private fun SeekBar(fraction: Float, enabled: Boolean, colors: IslandColors, onDragNow: (Float) -> Unit, onDoneNow: () -> Unit) {
    // Gesture handlers outlive recompositions; always call the latest callbacks (the track may change).
    val onDrag by rememberUpdatedState(onDragNow)
    val onDone by rememberUpdatedState(onDoneNow)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(16.dp)
            .then(
                if (!enabled) Modifier else Modifier
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { o -> onDrag((o.x / size.width).coerceIn(0f, 1f)); onDone() })
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { o -> onDrag((o.x / size.width).coerceIn(0f, 1f)) },
                            onHorizontalDrag = { change, _ -> change.consume(); onDrag((change.position.x / size.width).coerceIn(0f, 1f)) },
                            onDragEnd = { onDone() },
                            onDragCancel = { onDone() },
                        )
                    }
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(colors.surface)) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(colors.text))
        }
    }
}

/** Icon for where audio is currently going: Bluetooth, wired headphones or the phone speaker. */
private fun outputIcon(context: Context): ImageVector {
    val am = context.getSystemService(AudioManager::class.java) ?: return Icons.Rounded.PhoneAndroid
    val types = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type } }.getOrDefault(emptyList())
    return when {
        types.any { it == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it == AudioDeviceInfo.TYPE_BLE_HEADSET || it == AudioDeviceInfo.TYPE_BLE_SPEAKER } ->
            Icons.Rounded.BluetoothAudio
        types.any { it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it == AudioDeviceInfo.TYPE_WIRED_HEADSET || it == AudioDeviceInfo.TYPE_USB_HEADSET } ->
            Icons.Rounded.Headphones
        else -> Icons.Rounded.PhoneAndroid
    }
}

/**
 * Opens the system "play media to" picker for the app that is playing. Android has no public API
 * for it, so this tries the system's own entry points in turn and falls back to Bluetooth settings.
 */
private fun openOutputSwitcher(context: Context, pkg: String) {
    IslandStore.collapse()
    val dialog = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
        .setPackage("com.android.systemui")
        .putExtra("package_name", pkg)
    val panel = Intent("com.android.settings.panel.action.MEDIA_OUTPUT")
        .putExtra("com.android.settings.panel.extra.PACKAGE_NAME", pkg)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    // Settings' output panel (Android 11+; on newer versions Settings hands it to System UI itself).
    if (runCatching { context.startActivity(panel); true }.getOrDefault(false)) return
    val receiver = runCatching { context.packageManager.queryBroadcastReceivers(dialog, 0) }.getOrNull()?.firstOrNull()?.activityInfo
    if (receiver != null) {
        context.sendBroadcast(Intent(dialog).setComponent(ComponentName(receiver.packageName, receiver.name)))
        return
    }
    runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
