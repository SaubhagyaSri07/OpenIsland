package app.openisland.ui.screens

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.openisland.core.ChronoActivity
import app.openisland.core.Expanded
import app.openisland.core.Focus
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.core.LiveActivity
import app.openisland.core.MediaActivity
import app.openisland.core.NotificationItem
import app.openisland.core.TransientEvent
import app.openisland.integrations.Tools
import app.openisland.island.IslandSurface
import app.openisland.island.IslandThemeProvider
import app.openisland.island.rememberIslandColors
import app.openisland.service.IslandServices
import app.openisland.settings.Integration
import app.openisland.settings.IslandSettings
import app.openisland.settings.SettingsRepository
import app.openisland.ui.components.Divider
import app.openisland.ui.components.NavRow
import app.openisland.ui.components.Section
import app.openisland.ui.theme.Danger
import app.openisland.ui.theme.Success
import app.openisland.ui.theme.TextDim
import app.openisland.ui.theme.Warning
import app.openisland.util.Permissions

enum class PreviewState(val label: String) {
    IDLE("Idle"), MUSIC("Music"), NOTIFICATION("Notification"), CHARGING("Charging"), EXPANDED("Expanded"), PANEL("Shortcuts")
}

private fun sampleMedia(playing: Boolean = true) = MediaActivity(
    id = "media", sourcePackage = "preview", contentIntent = null, appLabel = "Music",
    title = "Midnight Drive", artist = "Neon Coast", album = "", art = null, artColor = null,
    isPlaying = playing, positionMs = 72_000, positionUpdatedAt = android.os.SystemClock.elapsedRealtime(),
    speed = 1f, durationMs = 215_000, canSeek = true, canSkipNext = true, canSkipPrev = true,
)

private fun sampleTimer() = ChronoActivity(
    id = "preview_timer", integration = Integration.TIMER, sourcePackage = null, contentIntent = null,
    appLabel = "Timer", title = "Timer", subtitle = "", anchorWallMs = System.currentTimeMillis() + 4 * 60_000, countDown = true,
)

private fun sampleNotification(ctx: Context) = NotificationItem(
    key = "preview", packageName = ctx.packageName, appLabel = "Messages",
    appIcon = app.openisland.util.AppInfo.icon(ctx, ctx.packageName), title = "Aisha",
    text = "Are we still on for dinner tonight?", conversationTitle = "Weekend plans",
    largeIcon = null, bigPicture = null, actions = emptyList(), contentIntent = null, autoCancel = true,
    postedAt = System.currentTimeMillis(),
)

/** Live preview of the island using the current settings. */
@Composable
fun IslandPreview(s: IslandSettings, state: PreviewState, height: Int = 230) {
    val ctx = LocalContext.current
    val media = remember { sampleMedia() }
    val timer = remember { sampleTimer() }
    val notification = remember { sampleNotification(ctx) }
    val activities: Map<String, LiveActivity> = remember { mapOf(media.id to media, timer.id to timer) }
    val focus: Focus = when (state) {
        PreviewState.IDLE, PreviewState.PANEL -> Focus.Idle
        PreviewState.MUSIC, PreviewState.EXPANDED -> Focus.Activity(media, timer)
        PreviewState.NOTIFICATION -> Focus.Notification(notification)
        PreviewState.CHARGING -> Focus.Transient(TransientEvent.ChargingStarted(76, "Charging"))
    }
    val expanded: Expanded? = when (state) {
        PreviewState.EXPANDED -> Expanded.Activity(media.id)
        PreviewState.PANEL -> Expanded.QuickPanel
        else -> null
    }
    val colors = rememberIslandColors(s, null)
    Box(
        Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2B3A67), Color(0xFF6B4E8E), Color(0xFFB66A7A)))),
        contentAlignment = Alignment.TopCenter
    ) {
        // Fake status bar
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("9:41", color = Color.White, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text("●●● 87%", color = Color.White, style = MaterialTheme.typography.bodySmall)
        }
        // Padding can't be negative: an island nudged above the top edge is drawn flush with it.
        Box(Modifier.padding(top = (6 + s.offsetYDp).coerceIn(0f, 46f).dp)) {
            if (!(state == PreviewState.IDLE && s.idleMode == app.openisland.settings.IdleMode.HIDDEN)) {
                IslandThemeProvider(s, colors) {
                    IslandSurface(s, focus, expanded, activities, notification, colors, interactive = false)
                }
            } else {
                Text("Island hidden while idle", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(top = 20.dp))
            }
        }
    }
}

@Composable
fun PreviewPicker(state: PreviewState, onChange: (PreviewState) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PreviewState.entries.forEach { p ->
            FilterChip(selected = p == state, onClick = { onChange(p) }, label = { Text(p.label) }, shape = RoundedCornerShape(50))
        }
    }
}

@Composable
fun HomeScreen(refresh: Int, navigate: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val s by SettingsRepository.settings.collectAsState()
    val attached by IslandStore.overlayAttached.collectAsState()
    val a11y by IslandStore.accessibilityConnected.collectAsState()
    val listener by IslandStore.notificationListenerConnected.collectAsState()
    var preview by rememberSaveable { mutableStateOf(PreviewState.MUSIC) }

    // Re-read permission state whenever the activity resumes (refresh changes).
    val overlayOk = remember(refresh) { Permissions.canDrawOverlays(ctx) }
    val listenerOk = remember(refresh, listener) { Permissions.notificationListenerEnabled(ctx) }
    val a11yOk = remember(refresh, a11y) { Permissions.accessibilityEnabled(ctx) }

    Column {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("OpenIsland", style = MaterialTheme.typography.headlineLarge)
                Text("Free, offline, no subscriptions", style = MaterialTheme.typography.bodyMedium, color = TextDim)
            }
            Switch(checked = s.enabled, onCheckedChange = { on ->
                SettingsRepository.update { it.copy(enabled = on) }
                IslandServices.sync(ctx)
            })
        }

        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { IslandPreview(s, preview) }
        PreviewPicker(preview) { preview = it }

        // Status
        val (statusColor, statusText) = when {
            !s.enabled -> TextDim to "Island is turned off"
            attached && a11y -> Success to "Running above the status bar"
            attached -> Success to "Running as an overlay"
            !overlayOk && !a11yOk -> Danger to "Needs permission to draw over other apps"
            else -> Warning to "Starting…"
        }
        Section {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(statusColor))
                Spacer(Modifier.width(12.dp))
                Text(statusText, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
            if (s.enabled && (!overlayOk && !a11yOk || !listenerOk)) {
                Divider()
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, null, tint = Warning)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (!overlayOk && !a11yOk) "Grant “Display over other apps” to show the island."
                        else "Grant notification access for music, notifications, navigation and timers.",
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { navigate(Screen.Permissions) }) { Text("Fix") }
                }
            }
            Divider()
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { IslandController.sendTestNotification() }, enabled = attached, modifier = Modifier.weight(1f)) {
                    Text("Test notification")
                }
                FilledTonalButton(onClick = { Tools.startTimer(60_000) }, enabled = attached, modifier = Modifier.weight(1f)) {
                    Text("1-min timer")
                }
            }
        }

        Section("Customise") {
            NavRow("Appearance", "Theme, style, colours, size, position, animation", Icons.Rounded.Palette) { navigate(Screen.Appearance) }
            Divider()
            NavRow("Position calibration", "Fine-tune horizontal & vertical alignment", Icons.Rounded.CenterFocusStrong) { navigate(Screen.Calibration) }
            Divider()
            NavRow("Notifications", "Pop-ups, cards, apps, duration, filters", Icons.Rounded.NotificationsActive) { navigate(Screen.Notifications) }
            Divider()
            NavRow("Live activities", "Media, navigation, timers, charging… order & toggles", Icons.Rounded.Bolt) { navigate(Screen.Integrations) }
            Divider()
            NavRow("Shortcuts", "Apps and controls on the shortcuts page", Icons.Rounded.Apps) { navigate(Screen.Shortcuts) }
            Divider()
            NavRow("Gestures", "Tap, double-tap, long-press, swipes, haptics, widget", Icons.Rounded.TouchApp) { navigate(Screen.Gestures) }
            Divider()
            NavRow("Behaviour", "Idle look, lock screen, burn-in protection, hiding", Icons.Rounded.Tune) { navigate(Screen.Behaviour) }
            Divider()
            NavRow("Timer & stopwatch", "Built-in tools shown in the island", Icons.Rounded.Timer) { navigate(Screen.Tools) }
        }
        Section("App") {
            NavRow("Permissions", if (overlayOk && listenerOk) "All essentials granted" else "Some permissions missing", Icons.Rounded.Security,
                iconTint = if (overlayOk && listenerOk) Success else Warning) { navigate(Screen.Permissions) }
            Divider()
            NavRow("Diagnostics & support", "Service status, crash reports, diagnostic report", Icons.Rounded.MonitorHeart) { navigate(Screen.Diagnostics) }
            Divider()
            NavRow("Backup & about", null, Icons.Rounded.Backup) { navigate(Screen.About) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

fun isIgnoringBatteryOptimizations(ctx: Context): Boolean {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(ctx.packageName)
}

fun Context.openSafely(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { runCatching { startActivity(Permissions.appDetailsIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}
