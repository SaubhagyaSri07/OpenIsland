package app.openisland.ui.screens

import androidx.compose.foundation.selection.selectable
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.clickable
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.openisland.BuildConfig
import app.openisland.core.CrashLog
import app.openisland.core.EventLog
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.settings.BurnInLevel
import app.openisland.settings.SettingsRepository
import app.openisland.ui.components.ChoiceChips
import app.openisland.ui.components.Divider
import app.openisland.ui.components.RowBase
import app.openisland.ui.components.Section
import app.openisland.ui.components.SliderRow
import app.openisland.ui.components.SwitchRow
import app.openisland.ui.theme.Danger
import app.openisland.ui.theme.Success
import app.openisland.ui.theme.TextDim
import app.openisland.ui.theme.Warning
import app.openisland.util.Permissions

// ======================================================================
// Position calibration
// ======================================================================

@Composable
fun CalibrationScreen() {
    val s = SettingsRepository.settings.collectAsState().value
    val attached by IslandStore.overlayAttached.collectAsState()
    var step by remember { mutableFloatStateOf(1f) }

    // Keep the island visible and outlined while this screen is open.
    DisposableEffect(Unit) {
        IslandStore.calibrating.value = true
        onDispose { IslandStore.calibrating.value = false }
    }

    fun nudge(dx: Float, dy: Float) = SettingsRepository.update {
        it.copy(offsetXDp = (it.offsetXDp + dx).coerceIn(-200f, 200f), offsetYDp = (it.offsetYDp + dy).coerceIn(-40f, 200f))
    }

    Column {
        Section {
            RowBase(
                if (attached) "The island is outlined on your screen" else "The island isn't running",
                if (attached) "Nudge it until it sits exactly over your front camera. Changes apply instantly."
                else "Turn it on and grant permissions first, then come back here.",
                Icons.Rounded.CenterFocusStrong,
                iconTint = if (attached) Success else Warning,
            )
        }
        Section("Nudge") {
            ChoiceChips(listOf(0.5f, 1f, 5f), step, { "${if (it < 1f) it else it.toInt()} dp" }, { step = it }, title = "Step")
            Column(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Pad(Icons.Rounded.KeyboardArrowUp, "Up") { nudge(0f, -step) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pad(Icons.Rounded.KeyboardArrowLeft, "Left") { nudge(-step, 0f) }
                    Box(Modifier.width(132.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "X %+.1f   Y %+.1f".format(s.offsetXDp, s.offsetYDp),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Pad(Icons.Rounded.KeyboardArrowRight, "Right") { nudge(step, 0f) }
                }
                Pad(Icons.Rounded.KeyboardArrowDown, "Down") { nudge(0f, step) }
            }
            Divider()
            RowBase("Reset offsets") {
                TextButton(onClick = { SettingsRepository.update { it.copy(offsetXDp = 0f, offsetYDp = 0f) } }) { Text("Reset") }
            }
        }
        Section("Fit", footer = "Make the idle pill a little taller and wider than the camera hole so it's fully covered.") {
            SwitchRow("Auto-align to camera cut-out", s.autoAlignCutout, { v -> SettingsRepository.update { it.copy(autoAlignCutout = v) } })
            SliderRow("Height", s.collapsedHeightDp, 22f..56f, { v -> SettingsRepository.update { it.copy(collapsedHeightDp = v) } }, { "%.0f dp".format(it) }, live = true)
            SliderRow("Idle width", s.collapsedWidthDp, 30f..240f, { v -> SettingsRepository.update { it.copy(collapsedWidthDp = v) } }, { "%.0f dp".format(it) }, live = true)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Pad(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.padding(4.dp).size(56.dp)) {
        Icon(icon, label, modifier = Modifier.size(30.dp))
    }
}

// ======================================================================
// Burn-in & lock screen (used inside Behaviour)
// ======================================================================

@Composable
fun BurnInSection() {
    val s = SettingsRepository.settings.collectAsState().value
    Section("Screen care", footer = "Also moves the island by a tiny amount every 90 seconds so the same pixels aren't lit all the time.") {
        SwitchRow(
            "Protect screen from burn-in", s.burnInProtection,
            { v -> SettingsRepository.update { it.copy(burnInProtection = v) } },
            "Slowly dims things that stay on the island a long time, to protect OLED screens."
        )
        if (s.burnInProtection) {
            Text("How strong", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, top = 8.dp))
            BurnInLevel.entries.forEach { level ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = s.burnInLevel == level, role = androidx.compose.ui.semantics.Role.RadioButton) {
                            SettingsRepository.update { it.copy(burnInLevel = level) }
                        }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = s.burnInLevel == level, onClick = null)
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(level.label, style = MaterialTheme.typography.bodyLarge)
                        Text(level.description, style = MaterialTheme.typography.bodySmall, color = TextDim)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun LockScreenSection() {
    val s = SettingsRepository.settings.collectAsState().value
    val a11y by IslandStore.accessibilityConnected.collectAsState()
    Section(
        "Lock screen",
        footer = "Android only lets the accessibility overlay draw over the lock screen. Without the accessibility service the island stays hidden there anyway. " +
            "Always-On Display is a separate low-power mode that third-party apps can't draw on, so OpenIsland can't appear there."
    ) {
        SwitchRow(
            "Show on lock screen", s.showOnLockScreen,
            { v -> SettingsRepository.update { it.copy(showOnLockScreen = v) } },
            if (a11y) "Show the island on the lock screen" else "Needs the accessibility service"
        )
    }
}

// ======================================================================
// Diagnostics
// ======================================================================

@Composable
fun DiagnosticsScreen(refresh: Int) {
    val ctx = LocalContext.current
    val s = SettingsRepository.settings.collectAsState().value
    val attached by IslandStore.overlayAttached.collectAsState()
    val a11yLive by IslandStore.accessibilityConnected.collectAsState()
    val listenerLive by IslandStore.notificationListenerConnected.collectAsState()
    val activities by IslandStore.activities.collectAsState()
    var log by remember(refresh) { mutableStateOf(CrashLog.read(ctx)) }
    var events by remember(refresh) { mutableStateOf(EventLog.snapshot()) }
    var showCrashes by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val overlayPerm = remember(refresh) { Permissions.canDrawOverlays(ctx) }
    val listenerPerm = remember(refresh, listenerLive) { Permissions.notificationListenerEnabled(ctx) }
    val a11yPerm = remember(refresh, a11yLive) { Permissions.accessibilityEnabled(ctx) }
    val battery = remember(refresh) { isIgnoringBatteryOptimizations(ctx) }
    val crashCount = log.split("=== ").count { it.isNotBlank() }

    val statusLines = listOf(
        Triple("Island", if (s.enabled) "On" else "Off", s.enabled),
        Triple("Overlay", when {
            !attached -> "Not attached"
            IslandController.hostIsAccessibility -> "Attached (accessibility, above status bar)"
            else -> "Attached (app overlay)"
        }, attached),
        Triple("Display over other apps", if (overlayPerm) "Granted" else "Not granted", overlayPerm || a11yLive),
        Triple("Notification access", when {
            listenerLive -> "Connected"
            listenerPerm -> "Granted, not connected yet"
            else -> "Not granted"
        }, listenerLive),
        Triple("Accessibility service", when {
            a11yLive -> "Connected"
            a11yPerm -> "Enabled, not connected yet"
            else -> "Off (optional)"
        }, null),
        Triple("Battery", if (battery) "Unrestricted" else "Optimised (may be killed)", if (battery) true else null),
        Triple("Live activities", if (activities.isEmpty()) "None" else activities.values.joinToString { it.integration.label }, null),
        Triple("Device", "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", null),
        Triple("App", "OpenIsland ${BuildConfig.VERSION_NAME}", null),
    )

    Column {
        Section("Service status") {
            statusLines.forEachIndexed { i, (label, value, ok) ->
                if (i > 0) Divider()
                RowBase(label, value, Icons.Rounded.Info, iconTint = when (ok) { true -> Success; false -> Danger; null -> TextDim })
            }
        }
        Section("Crash reports", footer = "Crash reports and the event log stay on your phone. Nothing is sent anywhere.") {
            RowBase(
                "Crash reports", "$crashCount saved on this device", Icons.Rounded.Info,
                onClick = if (crashCount > 0) ({ showCrashes = !showCrashes }) else null
            )
            if (showCrashes && log.isNotBlank()) {
                Text(
                    log.takeLast(6000), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                    color = TextDim, modifier = Modifier.padding(16.dp)
                )
            }
            Divider()
            RowBase("Share diagnostic report", "Current settings, service status and recent events", Icons.Rounded.Share, onClick = {
                val report = buildString {
                    appendLine("OpenIsland diagnostic report")
                    appendLine("Generated: ${java.util.Date()}")
                    appendLine()
                    appendLine("== Status ==")
                    statusLines.forEach { (l, v, _) -> appendLine("$l: $v") }
                    appendLine()
                    appendLine("== Recent events (types & package names only) ==")
                    EventLog.snapshot().takeLast(100).forEach { appendLine(it) }
                    appendLine()
                    appendLine("== Settings ==")
                    appendLine(SettingsRepository.exportJson())
                    appendLine()
                    appendLine("== Crash log ==")
                    appendLine(CrashLog.read(ctx).ifBlank { "(none)" }.takeLast(20_000))
                }
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "OpenIsland diagnostic report")
                    .putExtra(Intent.EXTRA_TEXT, report)
                ctx.startActivity(Intent.createChooser(send, "Share diagnostic report"))
            })
            Divider()
            RowBase("Clear diagnostic data", "Delete local reports and event history", Icons.Rounded.Delete, iconTint = Danger, onClick = { confirmClear = true })
        }
        Section("Recent events") {
            if (events.isEmpty()) RowBase("No events yet")
            else Text(
                events.takeLast(40).reversed().joinToString("\n"), fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall, color = TextDim, modifier = Modifier.padding(16.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear diagnostic data?") },
            text = { Text("Deletes saved crash reports and the recent event history.") },
            confirmButton = {
                TextButton(onClick = {
                    CrashLog.clear(ctx); EventLog.clear()
                    log = ""; events = emptyList(); confirmClear = false
                }) { Text("Clear", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}

// ======================================================================
// Shortcuts page editor
// ======================================================================

@Composable
fun ShortcutsScreen(navigate: (Screen) -> Unit) {
    val s = SettingsRepository.settings.collectAsState().value
    val ctx = LocalContext.current
    val a11y by IslandStore.accessibilityConnected.collectAsState()
    var adding by remember { mutableStateOf(false) }
    val tiles = s.shortcutTiles

    fun update(list: List<String>) = SettingsRepository.update { it.copy(shortcutTiles = list) }
    fun move(i: Int, d: Int) {
        val j = i + d
        if (j !in tiles.indices) return
        update(tiles.toMutableList().apply { add(j, removeAt(i)) })
    }

    Column {
        Section(
            "On the shortcuts page (${tiles.size}/${app.openisland.settings.IslandSettings.MAX_SHORTCUTS})",
            footer = "Open the island and swipe to the last page to use them. They're shown in this order, four per row."
        ) {
            if (tiles.isEmpty()) RowBase("No shortcuts", "Add apps or controls below")
            tiles.forEachIndexed { i, id ->
                if (i > 0) Divider()
                val isApp = id.startsWith("app:")
                val pkg = id.removePrefix("app:")
                val spec = if (isApp) null else app.openisland.island.builtInShortcut(id)
                val title = if (isApp) remember(pkg) { app.openisland.util.AppInfo.label(ctx, pkg) } else spec?.label ?: id
                val subtitle = when {
                    isApp -> "App"
                    spec?.needsAccessibility == true && !a11y -> "Needs the accessibility service"
                    else -> "Control"
                }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isApp) {
                        val icon = remember(pkg) { app.openisland.util.AppInfo.icon(ctx, pkg, 96)?.asImageBitmap() }
                        if (icon != null) androidx.compose.foundation.Image(icon, null, Modifier.size(34.dp))
                        else Icon(Icons.Rounded.Apps, null, Modifier.size(34.dp))
                    } else {
                        Icon(spec?.icon ?: Icons.Rounded.Apps, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp).padding(5.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(title, style = MaterialTheme.typography.bodyLarge)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextDim)
                    }
                    IconButton(onClick = { move(i, -1) }, enabled = i > 0) { Icon(Icons.Rounded.ArrowUpward, "Move up") }
                    IconButton(onClick = { move(i, 1) }, enabled = i < tiles.size - 1) { Icon(Icons.Rounded.ArrowDownward, "Move down") }
                    IconButton(onClick = { update(tiles - id) }) { Icon(Icons.Rounded.Close, "Remove", tint = Danger) }
                }
            }
        }
        Section {
            RowBase("Add a control", "Torch, sound mode, volume, timer, lock and more", Icons.Rounded.Add, onClick = { adding = true })
            Divider()
            RowBase("Add apps", "Any app on your phone", Icons.Rounded.Apps, onClick = { navigate(Screen.AppPicker(AppPickTarget.SHORTCUT_APPS)) })
            Divider()
            RowBase("Reset to defaults") {
                TextButton(onClick = { update(app.openisland.settings.IslandSettings.DEFAULT_SHORTCUTS) }) { Text("Reset") }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (adding) {
        val available = app.openisland.settings.IslandSettings.BUILT_IN_SHORTCUTS.filter { it !in tiles }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add a control") },
            text = {
                Column {
                    if (available.isEmpty()) Text("All controls are already on the page.")
                    available.forEach { id ->
                        val spec = app.openisland.island.builtInShortcut(id) ?: return@forEach
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (tiles.size < app.openisland.settings.IslandSettings.MAX_SHORTCUTS) update(tiles + id)
                                adding = false
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(spec.icon, null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.padding(start = 14.dp)) {
                                Text(spec.label)
                                if (spec.needsAccessibility) Text("Needs the accessibility service", style = MaterialTheme.typography.bodySmall, color = TextDim)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { adding = false }) { Text("Close") } }
        )
    }
}
