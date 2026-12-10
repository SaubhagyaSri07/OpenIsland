package app.openisland.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.openisland.BuildConfig
import app.openisland.core.CrashLog
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.core.WidgetHostManager
import app.openisland.integrations.Flashlight
import app.openisland.integrations.Tools
import app.openisland.integrations.VisualizerManager
import app.openisland.service.IslandAccessibilityService
import app.openisland.service.IslandServices
import app.openisland.settings.AppFilterMode
import app.openisland.settings.AppThemeMode
import app.openisland.settings.Gesture
import app.openisland.settings.GestureAction
import app.openisland.settings.GestureBinding
import app.openisland.settings.HapticPattern
import app.openisland.settings.IdleMode
import app.openisland.settings.Integration
import app.openisland.settings.IslandAlignment
import app.openisland.settings.IslandSettings
import app.openisland.settings.IslandStyle
import app.openisland.settings.IslandTheme
import app.openisland.settings.NotificationMode
import app.openisland.settings.SettingsRepository
import app.openisland.settings.VisualizerMode
import app.openisland.ui.components.ChoiceChips
import app.openisland.ui.components.ColorRow
import app.openisland.ui.components.Divider
import app.openisland.ui.components.NavRow
import app.openisland.ui.components.PickerRow
import app.openisland.ui.components.RowBase
import app.openisland.ui.components.Section
import app.openisland.ui.components.SliderRow
import app.openisland.ui.components.SwitchRow
import app.openisland.ui.theme.Danger
import app.openisland.ui.theme.Success
import app.openisland.ui.theme.TextDim
import app.openisland.ui.theme.Warning
import app.openisland.util.AppInfo
import app.openisland.util.Haptics
import app.openisland.util.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun set(transform: (IslandSettings) -> IslandSettings) = SettingsRepository.update(transform)

@Composable
private fun settings() = SettingsRepository.settings.collectAsState().value

// ======================================================================
// Permissions
// ======================================================================

@Composable
fun PermissionsScreen(refresh: Int) {
    val ctx = LocalContext.current
    val listenerLive by IslandStore.notificationListenerConnected.collectAsState()
    val a11yLive by IslandStore.accessibilityConnected.collectAsState()
    val overlay = remember(refresh) { Permissions.canDrawOverlays(ctx) }
    val listener = remember(refresh, listenerLive) { Permissions.notificationListenerEnabled(ctx) }
    val a11y = remember(refresh, a11yLive) { Permissions.accessibilityEnabled(ctx) }
    val post = remember(refresh) { Permissions.hasPostNotifications(ctx) }
    val write = remember(refresh) { Permissions.canWriteSettings(ctx) }
    val dnd = remember(refresh) { Permissions.hasDndAccess(ctx) }
    val mic = remember(refresh) { Permissions.hasRecordAudio(ctx) }
    val battery = remember(refresh) { isIgnoringBatteryOptimizations(ctx) }

    val postLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { IslandServices.sync(ctx) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        VisualizerManager.resetFailure()
        if (it) set { s -> s.copy(visualizer = VisualizerMode.REAL) }
    }

    Column {
        Section("Essential") {
            PermRow(Icons.Rounded.Layers, "Display over other apps", "Shows the island above apps.", overlay) {
                ctx.openSafely(Permissions.overlayIntent(ctx))
            }
            Divider()
            PermRow(Icons.Rounded.Notifications, "Notification access",
                "Notifications, music controls, navigation, timers, calls, downloads and live updates.", listener) {
                ctx.openSafely(Permissions.notificationListenerIntent(ctx))
            }
            if (Build.VERSION.SDK_INT >= 33) {
                Divider()
                PermRow(Icons.Rounded.NotificationsActive, "Post notifications", "Status notification that keeps the island running.", post) {
                    postLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        Section(
            "Recommended",
            footer = "Accessibility is optional. With it the island draws above the status bar and can take screenshots, lock the screen and hide in apps you choose. It only listens for which app is open — it never reads the screen.\n\n" +
                "Banking and payment apps (for example SBI YONO) may refuse to open while an accessibility service from outside the Play Store is on, warning about a \u201csuspicious accessibility service\u201d. " +
                "If that happens, turn it off here. The island keeps working without it; only the extras above stop."
        ) {
            if (a11yLive) {
                RowBase("Accessibility service", "On. Turn off if a banking app refuses to open.", Icons.Rounded.Accessibility, iconTint = Success) {
                    OutlinedButton(onClick = {
                        IslandAccessibilityService.instance?.turnOff()
                    }) { Text("Turn off") }
                }
            } else {
                PermRow(Icons.Rounded.Accessibility, "Accessibility service", "Above status bar, screenshot, lock, per-app hiding.", a11y, optional = true) {
                    ctx.openSafely(Permissions.accessibilityIntent())
                }
            }
            Divider()
            PermRow(Icons.Rounded.BatterySaver, "Unrestricted battery", "Stops Android from killing the island in the background.", battery, optional = true) {
                ctx.openSafely(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${ctx.packageName}")))
            }
        }
        Section("For specific features") {
            PermRow(Icons.Rounded.Brightness6, "Modify system settings", "Brightness card.", write, optional = true) {
                ctx.openSafely(Permissions.writeSettingsIntent(ctx))
            }
            Divider()
            PermRow(Icons.Rounded.DoNotDisturbOn, "Do Not Disturb access", "Switching to Silent from the island.", dnd, optional = true) {
                ctx.openSafely(Permissions.dndIntent())
            }
            Divider()
            PermRow(Icons.Rounded.Mic, "Microphone", "Real audio visualiser (reads the output mix level only; nothing is recorded).", mic, optional = true) {
                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        Section(
            "Can't turn on notification access or accessibility?",
            footer = "Android 13+ blocks these for apps installed from an APK. Open App info, tap ⋮ (top-right) → “Allow restricted settings”, then come back and try again."
        ) {
            NavRow("Open App info", icon = Icons.Rounded.Apps) { ctx.openSafely(Permissions.appDetailsIntent(ctx)) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PermRow(icon: ImageVector, title: String, subtitle: String, granted: Boolean, optional: Boolean = false, onGrant: () -> Unit) {
    RowBase(title, subtitle, icon, iconTint = if (granted) Success else if (optional) TextDim else Warning) {
        if (granted) Text("Granted", color = Success, style = MaterialTheme.typography.labelLarge)
        else if (optional) OutlinedButton(onClick = onGrant) { Text("Allow") }
        else Button(onClick = onGrant) { Text("Allow") }
    }
}

// ======================================================================
// Appearance
// ======================================================================

@Composable
fun AppearanceScreen() {
    val s = settings()
    var preview by rememberSaveable { mutableStateOf(PreviewState.MUSIC) }
    Column {
        androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { IslandPreview(s, preview, 260) }
        PreviewPicker(preview) { preview = it }

        Section("Theme") {
            ChoiceChips(IslandTheme.entries, s.theme, { it.label }, { t -> set { it.copy(theme = t) } })
            if (s.theme == IslandTheme.DYNAMIC && Build.VERSION.SDK_INT < 31) {
                Text("Material You needs Android 12+; using dark colours instead.", color = TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            }
            Divider()
            ColorRow("Accent colour", s.accentColor, { c -> set { it.copy(accentColor = c) } })
            if (s.theme == IslandTheme.CUSTOM) {
                Divider()
                ColorRow("Background", s.backgroundColor, { c -> set { it.copy(backgroundColor = c) } })
                Divider()
                ColorRow("Text", s.textColor, { c -> set { it.copy(textColor = c) } })
            }
            Divider()
            SwitchRow("Match album artwork", s.useArtworkColors, { v -> set { it.copy(useArtworkColors = v) } }, "Tint music controls with colours from the cover")
            Divider()
            SliderRow("Opacity", s.opacity * 100, 20f..100f, { v -> set { it.copy(opacity = v / 100f) } }, { "${it.toInt()}%" })
        }

        Section("Style") {
            ChoiceChips(IslandStyle.entries, s.style, { it.label }, { st -> set { it.copy(style = st) } })
            Divider()
            SwitchRow("Border", s.borderEnabled, { v -> set { it.copy(borderEnabled = v) } })
            if (s.borderEnabled) {
                SliderRow("Border width", s.borderWidthDp, 0.5f..4f, { v -> set { it.copy(borderWidthDp = v) } }, { "%.1f dp".format(it) })
                ColorRow("Border colour", s.borderColor, { c -> set { it.copy(borderColor = c) } })
            }
        }

        Section("Size") {
            SliderRow("Idle width", s.collapsedWidthDp, 60f..240f, { v -> set { it.copy(collapsedWidthDp = v) } }, { "${it.toInt()} dp" })
            SliderRow("Height", s.collapsedHeightDp, 22f..56f, { v -> set { it.copy(collapsedHeightDp = v) } }, { "${it.toInt()} dp" })
            SliderRow("Activity width", s.compactActivityWidthDp, 140f..340f, { v -> set { it.copy(compactActivityWidthDp = v) } }, { "${it.toInt()} dp" })
            SliderRow("Expanded width", s.expandedWidthDp, 280f..480f, { v -> set { it.copy(expandedWidthDp = v) } }, { "${it.toInt()} dp" })
            SliderRow("Corner radius", s.cornerRadiusDp, 0f..40f, { v -> set { it.copy(cornerRadiusDp = v) } }, { "${it.toInt()} dp" })
            SliderRow("Expanded corner radius", s.expandedCornerRadiusDp, 8f..48f, { v -> set { it.copy(expandedCornerRadiusDp = v) } }, { "${it.toInt()} dp" })
            val d = remember { IslandSettings() }
            val isDefault = s.collapsedWidthDp == d.collapsedWidthDp && s.collapsedHeightDp == d.collapsedHeightDp &&
                s.compactActivityWidthDp == d.compactActivityWidthDp && s.expandedWidthDp == d.expandedWidthDp &&
                s.cornerRadiusDp == d.cornerRadiusDp && s.expandedCornerRadiusDp == d.expandedCornerRadiusDp
            androidx.compose.material3.TextButton(
                onClick = {
                    set {
                        it.copy(
                            collapsedWidthDp = d.collapsedWidthDp, collapsedHeightDp = d.collapsedHeightDp,
                            compactActivityWidthDp = d.compactActivityWidthDp, expandedWidthDp = d.expandedWidthDp,
                            cornerRadiusDp = d.cornerRadiusDp, expandedCornerRadiusDp = d.expandedCornerRadiusDp,
                        )
                    }
                },
                enabled = !isDefault,
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
            ) { Text(if (isDefault) "Size is at default" else "Reset size to default") }
        }

        Section("Position", footer = "Auto-align centres the island on your front camera. Offsets are added on top.") {
            SwitchRow("Auto-align to camera cut-out", s.autoAlignCutout, { v -> set { it.copy(autoAlignCutout = v) } })
            if (!s.autoAlignCutout) {
                ChoiceChips(IslandAlignment.entries, s.alignment, { it.label }, { a -> set { it.copy(alignment = a) } }, title = "Alignment")
            }
            SliderRow("Horizontal offset", s.offsetXDp, -150f..150f, { v -> set { it.copy(offsetXDp = v) } }, { "${it.toInt()} dp" })
            SliderRow("Vertical offset", s.offsetYDp, -20f..120f, { v -> set { it.copy(offsetYDp = v) } }, { "${it.toInt()} dp" })
            androidx.compose.material3.TextButton(
                onClick = { set { it.copy(offsetXDp = 0f, offsetYDp = 0f) } },
                enabled = s.offsetXDp != 0f || s.offsetYDp != 0f,
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
            ) { Text("Reset position") }
        }

        Section("Settings app") {
            PickerRow("Theme", AppThemeMode.entries, s.appTheme, { it.label }, { m -> set { it.copy(appTheme = m) } })
            Divider()
            SwitchRow("Pure black", s.pureBlack, { v -> set { it.copy(pureBlack = v) } }, "Use true black surfaces in dark mode")
        }

        Section("Motion") {
            SliderRow("Animation speed", s.animationSpeed, 0.25f..3f, { v -> set { it.copy(animationSpeed = v) } }, { "%.2f×".format(it) })
            SwitchRow("Bouncy springs", s.bouncyAnimations, { v -> set { it.copy(bouncyAnimations = v) } })
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ======================================================================
// Notifications
// ======================================================================

@Composable
fun NotificationsScreen(navigate: (Screen) -> Unit) {
    val s = settings()
    Column {
        Section {
            SwitchRow("Show notifications in the island", s.notificationsEnabled, { v -> set { it.copy(notificationsEnabled = v) } }, icon = Icons.Rounded.Notifications)
        }
        Section("Style") {
            ChoiceChips(NotificationMode.entries, s.notificationMode, { it.label }, { m -> set { it.copy(notificationMode = m) } })
            SliderRow("Pill stays for", s.notificationPillSec.toFloat(), 1f..15f, { v -> set { it.copy(notificationPillSec = v.toInt()) } }, { "${it.toInt()} s" }, steps = 13)
            SliderRow("Expanded card stays for", s.notificationCardSec.toFloat(), 2f..30f, { v -> set { it.copy(notificationCardSec = v.toInt()) } }, { "${it.toInt()} s" })
            Divider()
            SwitchRow("Show message content", s.showNotificationContent, { v -> set { it.copy(showNotificationContent = v) } }, "Off: only the app name is shown")
            Divider()
            SwitchRow("Show action buttons", s.showNotificationActions, { v -> set { it.copy(showNotificationActions = v) } }, "Reply, mark as read, etc. Inline reply works where the app supports it.")
        }
        PopupSection(s)
        Section("Filters") {
            SwitchRow("Ignore silent & low-importance", s.filterSilent, { v -> set { it.copy(filterSilent = v) } }, "Also respects Do Not Disturb")
            Divider()
            PickerRow("Apps", AppFilterMode.entries, s.notificationAppMode, { it.label }, { m -> set { it.copy(notificationAppMode = m) } })
            NavRow(
                if (s.notificationAppMode == AppFilterMode.ALL_EXCEPT) "Blocked apps" else "Allowed apps",
                value = "${s.notificationApps.size}", icon = Icons.Rounded.Apps
            ) { navigate(Screen.AppPicker(AppPickTarget.NOTIFICATION_APPS)) }
        }
        Section {
            RowBase("Preview with a test notification", "Shows a sample message with Reply and Mark-as-read") {
                FilledTonalButton(onClick = { IslandController.sendTestNotification() }) { Text("Send") }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ======================================================================
// Live activities
// ======================================================================

@Composable
fun IntegrationsScreen(navigate: (Screen) -> Unit) {
    val s = settings()
    val ctx = LocalContext.current
    Column {
        Section("Priority & toggles", footer = "When several things happen at once, the higher one fills the island and the next appears as a small bubble beside it.") {
            s.integrationOrder.forEachIndexed { index, integration ->
                if (index > 0) Divider()
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(integration.label, style = MaterialTheme.typography.bodyLarge)
                        Text(integration.description, style = MaterialTheme.typography.bodySmall, color = TextDim)
                    }
                    IconButton(onClick = { move(integration, -1) }, enabled = index > 0) { Icon(Icons.Rounded.ArrowUpward, "Move up") }
                    IconButton(onClick = { move(integration, 1) }, enabled = index < s.integrationOrder.size - 1) { Icon(Icons.Rounded.ArrowDownward, "Move down") }
                    Switch(checked = s.isOn(integration), onCheckedChange = { v ->
                        set { it.copy(integrationEnabled = it.integrationEnabled + (integration to v)) }
                    })
                }
            }
        }
        Section("Media") {
            PickerRow("Visualiser", VisualizerMode.entries, s.visualizer, { it.label }, { m ->
                if (m == VisualizerMode.REAL && !Permissions.hasRecordAudio(ctx)) {
                    IslandController.message("Grant microphone in Permissions to use the real visualiser")
                    navigate(Screen.Permissions)
                } else {
                    VisualizerManager.resetFailure()
                    set { it.copy(visualizer = m) }
                }
            })
            if (s.visualizer == VisualizerMode.REAL && VisualizerManager.failed) {
                Text("This device refused audio capture; showing animated bars instead.", color = Warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            Divider()
            PickerRow(
                "Collapse delay", listOf(10, 30, 60, 300, -1), s.mediaCollapseDelaySec,
                { d -> when { d < 0 -> "Until the app stops"; d < 60 -> "$d seconds"; d == 60 -> "1 minute"; else -> "${d / 60} minutes" } },
                { d -> set { it.copy(mediaCollapseDelaySec = d) } },
            )
            Text("How long a paused media pill stays visible.", color = TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
            Divider()
            NavRow("Ignored media apps", value = "${s.ignoredMediaApps.size}", icon = Icons.Rounded.Apps) { navigate(Screen.AppPicker(AppPickTarget.IGNORED_MEDIA)) }
        }
        Section("Charging & battery") {
            SwitchRow("Keep showing while charging", s.showWhileCharging, { v -> set { it.copy(showWhileCharging = v) } }, "Otherwise only the plug-in animation is shown", Icons.Rounded.BatteryChargingFull)
            SliderRow("Charging animation", s.chargingAnimationSec, 1f..8f, { v -> set { it.copy(chargingAnimationSec = v) } }, { "%.1f s".format(it) })
            SliderRow("Low battery alert at", s.lowBatteryThreshold.toFloat(), 5f..50f, { v -> set { it.copy(lowBatteryThreshold = v.toInt()) } }, { "${it.toInt()}%" })
        }
        Section("Live updates", footer = "Ongoing notifications from these apps appear as live activities (e.g. Google app sports scores, deliveries, rides). On Android 16, apps that post official Live Updates are shown automatically.") {
            NavRow("Apps", value = "${s.liveUpdateApps.size}", icon = Icons.Rounded.Apps) { navigate(Screen.AppPicker(AppPickTarget.LIVE_UPDATE_APPS)) }
        }
        Section("Events") {
            SliderRow("Event pill duration", s.eventDurationSec, 1f..8f, { v -> set { it.copy(eventDurationSec = v) } }, { "%.1f s".format(it) })
            Divider()
            SwitchRow("Volume indicator", s.volumeHud, { v -> set { it.copy(volumeHud = v) } }, "Shows volume changes in the island (the system slider still appears)")
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun move(i: Integration, delta: Int) = set {
    val list = it.integrationOrder.toMutableList()
    val idx = list.indexOf(i)
    val to = (idx + delta).coerceIn(0, list.size - 1)
    if (idx < 0 || idx == to) return@set it
    list.removeAt(idx)
    list.add(to, i)
    it.copy(integrationOrder = list)
}

// ======================================================================
// Gestures & shortcuts
// ======================================================================

@Composable
fun GesturesScreen(navigate: (Screen) -> Unit) {
    val s = settings()
    val ctx = LocalContext.current
    val a11y by IslandStore.accessibilityConnected.collectAsState()
    Column {
        Section("Gestures", footer = if (!a11y) "Actions marked ★ need the optional accessibility service." else null) {
            Gesture.entries.forEachIndexed { i, g ->
                if (i > 0) Divider()
                val b = s.gesture(g)
                PickerRow(
                    title = g.label,
                    options = GestureAction.entries,
                    selected = b.action,
                    label = { a -> a.label + if (a.needsAccessibility && !a11y) " ★" else "" },
                    onSelect = { a ->
                        set { it.copy(gestures = it.gestures + (g to GestureBinding(a, if (a == GestureAction.LAUNCH_APP) b.appPackage else null))) }
                        if (a == GestureAction.LAUNCH_APP) navigate(Screen.AppPicker(AppPickTarget.GESTURE_APP, g))
                    },
                )
                if (b.action == GestureAction.LAUNCH_APP) {
                    NavRow("    App for ${g.label.lowercase()}", value = b.appPackage?.let { AppInfo.label(ctx, it) } ?: "Choose") {
                        navigate(Screen.AppPicker(AppPickTarget.GESTURE_APP, g))
                    }
                }
            }
            Divider()
            RowBase("Reset gestures") {
                TextButton(onClick = { set { it.copy(gestures = IslandSettings.defaultGestures()) } }) { Text("Reset") }
            }
        }
        Section("Haptic feedback") {
            PickerRow("Pattern", HapticPattern.entries, s.haptics, { it.label }, { p ->
                set { it.copy(haptics = p) }
                Haptics.perform(ctx, p)
            }, icon = Icons.Rounded.Vibration)
        }
        Section("Widget", footer = "Show any home-screen widget in the island via a gesture or the quick panel.") {
            val info = remember(s.widgetId) {
                if (s.widgetId == -1) null else android.appwidget.AppWidgetManager.getInstance(ctx).getAppWidgetInfo(s.widgetId)
            }
            NavRow("Island widget", value = info?.loadLabel(ctx.packageManager) ?: "None", icon = Icons.Rounded.Widgets) { navigate(Screen.WidgetPicker) }
            if (info != null) {
                Divider()
                RowBase("Remove widget") {
                    TextButton(onClick = {
                        WidgetHostManager.release(ctx, s.widgetId)
                        set { it.copy(widgetId = -1) }
                    }) { Text("Remove", color = Danger) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ======================================================================
// Behaviour
// ======================================================================

@Composable
fun BehaviourScreen(navigate: (Screen) -> Unit) {
    val s = settings()
    val a11y by IslandStore.accessibilityConnected.collectAsState()
    Column {
        Section("When nothing is happening") {
            ChoiceChips(IdleMode.entries, s.idleMode, { it.label }, { m -> set { it.copy(idleMode = m) } })
        }
        Section("Hiding") {
            SwitchRow("Hide in landscape", s.hideInLandscape, { v -> set { it.copy(hideInLandscape = v) } })
            Divider()
            SwitchRow(
                "Hide in full-screen apps", s.hideInFullscreen, { v -> set { it.copy(hideInFullscreen = v) } },
                if (Build.VERSION.SDK_INT >= 30) "Videos, games and other apps that hide the status bar" else "Needs Android 11+",
                enabled = Build.VERSION.SDK_INT >= 30
            )
            Divider()
            NavRow(
                "Hide in these apps", if (a11y) null else "Needs the accessibility service",
                value = "${s.hiddenApps.size}", icon = Icons.Rounded.Apps
            ) { navigate(Screen.AppPicker(AppPickTarget.HIDDEN_APPS)) }
            Divider()
            SliderRow("“Hide for a while” lasts", s.hideDurationSec.toFloat(), 5f..300f, { v -> set { it.copy(hideDurationSec = v.toInt()) } }, { "${it.toInt()} s" })
        }
        LockScreenSection()
        BurnInSection()
        Section("Expanded cards") {
            SwitchRow("Collapse when touching outside", s.collapseOnOutsideTouch, { v -> set { it.copy(collapseOnOutsideTouch = v) } })
            SliderRow("Auto-collapse after", s.autoCollapseSec.toFloat(), 0f..30f, { v -> set { it.copy(autoCollapseSec = v.toInt()) } }, { if (it < 1) "Never" else "${it.toInt()} s" })
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ======================================================================
// Timer & stopwatch
// ======================================================================

@Composable
fun ToolsScreen() {
    val s = settings()
    val timer by Tools.timer.collectAsState()
    val sw by Tools.stopwatch.collectAsState()
    val ctx = LocalContext.current
    var presetsText by remember(s.timerPresetsMin) { mutableStateOf(s.timerPresetsMin.joinToString(", ")) }
    Column {
        Section("Timer") {
            RowBase("Quick start", if (timer.active) "A timer is running — control it from the island" else null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.timerPresetsMin.take(3).forEach { m ->
                        FilledTonalButton(onClick = { Tools.startTimer(m * 60_000L) }) { Text("${m}m") }
                    }
                }
            }
            if (timer.active) {
                Divider()
                RowBase("Cancel timer") { TextButton(onClick = { Tools.cancelTimer() }) { Text("Cancel", color = Danger) } }
            }
            Divider()
            Column(Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = presetsText,
                    onValueChange = { presetsText = it },
                    label = { Text("Presets (minutes, comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(onClick = {
                    val list = presetsText.split(',', ' ').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..600 }.distinct()
                    if (list.isNotEmpty()) set { it.copy(timerPresetsMin = list) }
                }) { Text("Save presets") }
            }
        }
        Section("Stopwatch") {
            RowBase("Stopwatch", if (sw.active) "Running in the island" else null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = { Tools.toggleStopwatch() }) { Text(if (sw.running) "Pause" else "Start") }
                    if (sw.active) TextButton(onClick = { Tools.resetStopwatch() }) { Text("Reset") }
                }
            }
        }
        Section("Flashlight") {
            RowBase(
                "Flashlight",
                if (Flashlight.supportsStrength(ctx)) "Brightness levels supported" else "On / off",
            ) {
                val on by Flashlight.isOn.collectAsState()
                Switch(checked = on, onCheckedChange = { Flashlight.set(ctx, it) })
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ======================================================================
// Backup, diagnostics & about
// ======================================================================

@Composable
fun AboutScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(SettingsRepository.exportJson().toByteArray()) } }.isSuccess
            }
            android.widget.Toast.makeText(ctx, if (ok) "Settings exported" else "Export failed", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            }
            val ok = text != null && SettingsRepository.importJson(text)
            android.widget.Toast.makeText(ctx, if (ok) "Settings imported" else "That file isn't an OpenIsland backup", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    Column {
        Section("Backup") {
            RowBase("Export settings", "Save every setting to a JSON file") {
                FilledTonalButton(onClick = { exportLauncher.launch("openisland-settings.json") }) { Text("Export") }
            }
            Divider()
            RowBase("Import settings", "Restore from a backup file") {
                FilledTonalButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Import") }
            }
            Divider()
            RowBase("Reset all settings") {
                TextButton(onClick = { confirmReset = true }) { Text("Reset", color = Danger) }
            }
        }
        Section("About") {
            RowBase("OpenIsland ${BuildConfig.VERSION_NAME}", "Independent, open alternative. Not affiliated with Expressive Island, Apple or Google.")
            Divider()
            RowBase("Privacy", "No internet permission, no ads, no analytics, no accounts. Everything runs on your phone.")
            Divider()
            RowBase("Every feature is free", "No subscriptions, trials or locked features.")
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmReset) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all settings?") },
            text = { Text("Appearance, gestures, filters and order go back to defaults. This can't be undone unless you exported a backup.") },
            confirmButton = { TextButton(onClick = { SettingsRepository.reset(); confirmReset = false }) { Text("Reset", color = Danger) } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } }
        )
    }
}


/** What to do when the phone shows its own pop-up (heads-up) for a notification. */
@Composable
private fun PopupSection(s: IslandSettings) {
    val ctx = LocalContext.current
    val popupApps by IslandStore.popupApps.collectAsState()
    Section(
        "When the phone shows its own pop-up",
        footer = "Apps like WhatsApp and Messages also make the phone show a pop-up at the top of the screen, " +
            "in the same spot as the island. Android doesn't let other apps hide those pop-ups. " +
            "Either let the island step aside, or turn off pop-ups for those apps so the island shows the message instead. " +
            "On Xiaomi, Redmi and POCO phones this setting is called \u201cFloating notifications\u201d."
    ) {
        app.openisland.settings.SystemPopupMode.entries.forEach { mode ->
            Row(
                Modifier.fillMaxWidth().clickable { set { it.copy(popupMode = mode) } }.padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.RadioButton(selected = s.popupMode == mode, onClick = { set { it.copy(popupMode = mode) } })
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                    Text(mode.description, style = MaterialTheme.typography.bodySmall, color = TextDim)
                }
            }
        }
        if (s.popupMode == app.openisland.settings.SystemPopupMode.STEP_ASIDE) {
            Divider()
            SliderRow("Step aside for", s.popupDurationSec.toFloat(), 2f..15f, { v -> set { it.copy(popupDurationSec = v.toInt()) } }, { "${it.toInt()} s" }, steps = 12)
        }
        Divider()
        if (popupApps.isEmpty()) {
            RowBase("Turn off pop-ups for an app", "Apps that send pop-ups will be listed here once they do. You can also do it from App info.")
        } else {
            popupApps.sorted().forEachIndexed { i, pkg ->
                if (i > 0) Divider()
                RowBase(AppInfo.label(ctx, pkg), "Shows the phone's own pop-up") {
                    TextButton(onClick = { ctx.openSafely(appNotificationSettings(pkg)) }) { Text("Turn off") }
                }
            }
        }
    }
}

/** System notification settings page for one app (where pop-ups / floating notifications are switched off). */
private fun appNotificationSettings(pkg: String): Intent =
    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, pkg)
