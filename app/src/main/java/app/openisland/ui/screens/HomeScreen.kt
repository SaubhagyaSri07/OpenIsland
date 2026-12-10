package app.openisland.ui.screens

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.openisland.ui.components.RowBase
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

/**
 * The preview with simple controls: tap it (or the arrows) to step through what the island can show.
 */
@Composable
fun PreviewCard(s: IslandSettings, state: PreviewState, onChange: (PreviewState) -> Unit, height: Int = 200) {
    val states = PreviewState.entries
    fun step(d: Int) = onChange(states[(states.indexOf(state) + d + states.size) % states.size])
    Box(
        Modifier
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClickLabel = "Show the next state") { step(1) }
            .semantics { contentDescription = "Island preview: ${state.label}" }
    ) {
        IslandPreview(s, state, height)
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(10.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.35f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { step(-1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous state", tint = Color.White) }
            Text(state.label, color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.widthIn(min = 92.dp), textAlign = TextAlign.Center)
            IconButton(onClick = { step(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next state", tint = Color.White) }
        }
    }
}

/** Kept for screens that still want chips; wraps instead of cutting off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreviewPicker(state: PreviewState, onChange: (PreviewState) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
    val batteryOk = remember(refresh) { isIgnoringBatteryOptimizations(ctx) }
    val aboveStatusBar = attached && IslandController.hostIsAccessibility

    Column {
        // ---------------- status ----------------
        data class Status(val color: Color, val title: String, val detail: String)
        val status = when {
            !s.enabled -> Status(TextDim, "Island is off", "Turn it on to show the island.")
            aboveStatusBar -> Status(Success, "Working", "Shown above the status bar. Tap, swipe and long-press all work.")
            attached && s.a11yTipDismissed -> Status(Success, "Showing (display only)", "Without accessibility, Android keeps the status bar on top, so taps on the island don't reach it.")
            attached -> Status(Warning, "Showing, but taps won't work", "Android puts the status bar above the island unless the accessibility service is on.")
            !overlayOk && !a11yOk -> Status(Danger, "Not showing", "OpenIsland needs permission to draw over other apps.")
            else -> Status(Warning, "Starting…", "This takes a moment after a permission change.")
        }
        Section {
            Box(
                Modifier.toggleable(value = s.enabled, role = Role.Switch, onValueChange = { on ->
                    SettingsRepository.update { it.copy(enabled = on) }
                    IslandServices.sync(ctx)
                })
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(status.color))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(status.title, style = MaterialTheme.typography.titleMedium)
                        Text(status.detail, style = MaterialTheme.typography.bodySmall, color = TextDim)
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = s.enabled, onCheckedChange = null)
                }
            }
            if (s.enabled && !listenerOk && listener.not()) {
                Divider()
                RowBase("Music, notifications and timers are off", "They need notification access.", Icons.Rounded.Warning, iconTint = Warning) {
                    Button(onClick = { ctx.openSafely(Permissions.notificationListenerIntent(ctx)) }) { Text("Allow") }
                }
            }
        }

        // ---------------- setup checklist ----------------
        val showStep = !(overlayOk || a11yOk)
        val listenStep = !listenerOk
        val tapStep = !a11yOk && !s.a11yTipDismissed
        if (s.enabled && (showStep || listenStep || tapStep)) {
            Section("Finish setting up") {
                SetupStep(1, "Show the island", "Allow “Display over other apps”.", done = !showStep) {
                    ctx.openSafely(Permissions.overlayIntent(ctx))
                }
                Divider()
                SetupStep(2, "See music, notifications and timers", "Allow notification access.", done = !listenStep) {
                    ctx.openSafely(Permissions.notificationListenerIntent(ctx))
                }
                Divider()
                SetupStep(3, "Tap and swipe the island", "Turn on OpenIsland in Accessibility. Recommended.", done = a11yOk, optional = true,
                    secondary = "Not now" to { SettingsRepository.update { it.copy(a11yTipDismissed = true) } }) {
                    ctx.openSafely(Permissions.accessibilityIntent())
                }
                if (!batteryOk) {
                    Divider()
                    SetupStep(4, "Keep it running", "Allow unrestricted battery use. Optional.", done = false, optional = true) {
                        ctx.openSafely(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${ctx.packageName}")))
                    }
                }
                Divider()
                NavRow("Can't switch something on?", "Android 13+ needs “Allow restricted settings” for apps installed from an APK.", Icons.AutoMirrored.Rounded.HelpOutline) {
                    ctx.openSafely(Permissions.appDetailsIntent(ctx))
                }
            }
        }

        // ---------------- preview ----------------
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { PreviewCard(s, preview, { preview = it }) }

        Section("Try it") {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { IslandController.sendTestNotification() }, enabled = attached, modifier = Modifier.weight(1f)) {
                    Text("Test notification")
                }
                FilledTonalButton(onClick = { Tools.startTimer(60_000) }, enabled = attached, modifier = Modifier.weight(1f)) {
                    Text("1-minute timer")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SetupStep(
    number: Int,
    title: String,
    detail: String,
    done: Boolean,
    optional: Boolean = false,
    secondary: Pair<String, () -> Unit>? = null,
    onDo: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(if (done) Success else MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Rounded.Check, "Done", tint = Color.White, modifier = Modifier.size(18.dp))
            else Text("$number", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (done) TextDim else MaterialTheme.colorScheme.onSurface)
            if (!done) Text(detail, style = MaterialTheme.typography.bodySmall, color = TextDim)
        }
        if (!done) {
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (optional) OutlinedButton(onClick = onDo) { Text("Allow") } else Button(onClick = onDo) { Text("Allow") }
                secondary?.let { (label, action) -> TextButton(onClick = action) { Text(label) } }
            }
        }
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
