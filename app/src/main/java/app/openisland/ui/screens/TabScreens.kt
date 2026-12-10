package app.openisland.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.openisland.settings.AppThemeMode
import app.openisland.settings.SettingsRepository
import app.openisland.ui.components.Divider
import app.openisland.ui.components.NavRow
import app.openisland.ui.components.PickerRow
import app.openisland.ui.components.Section
import app.openisland.ui.components.SwitchRow
import app.openisland.ui.theme.Success
import app.openisland.ui.theme.TextDim
import app.openisland.ui.theme.Warning
import app.openisland.util.Permissions

// ======================================================================
// Activities tab
// ======================================================================

@Composable
fun ActivitiesScreen(navigate: (Screen) -> Unit) {
    Column {
        Section {
            NavRow("What the island shows", "Music, navigation, calls, timers, charging… order and switches", Icons.Rounded.Bolt) { navigate(Screen.Integrations) }
            Divider()
            NavRow("Notifications", "Messages in the island, pop-ups, which apps", Icons.Rounded.NotificationsActive) { navigate(Screen.Notifications) }
            Divider()
            NavRow("Shortcuts", "Apps and controls on the shortcuts page", Icons.Rounded.Apps) { navigate(Screen.Shortcuts) }
            Divider()
            NavRow("Gestures", "What tap, swipes and long-press do", Icons.Rounded.TouchApp) { navigate(Screen.Gestures) }
            Divider()
            NavRow("Timer & stopwatch", "Built-in tools that run in the island", Icons.Rounded.Timer) { navigate(Screen.Tools) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ======================================================================
// More tab
// ======================================================================

@Composable
fun MoreScreen(refresh: Int, navigate: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val s by SettingsRepository.settings.collectAsState()
    val essentialsOk = remember(refresh) {
        (Permissions.canDrawOverlays(ctx) || Permissions.accessibilityEnabled(ctx)) && Permissions.notificationListenerEnabled(ctx)
    }
    Column {
        Section {
            NavRow("When to show", "Hide in landscape, full screen or chosen apps; lock screen; open cards", Icons.Rounded.Visibility) { navigate(Screen.Behaviour) }
            Divider()
            NavRow(
                "Permissions", if (essentialsOk) "All essentials allowed" else "Something needs your OK",
                Icons.Rounded.Security, iconTint = if (essentialsOk) Success else Warning,
            ) { navigate(Screen.Permissions) }
            Divider()
            NavRow("Diagnostics & support", "Status, crash reports, send a report", Icons.Rounded.MonitorHeart) { navigate(Screen.Diagnostics) }
            Divider()
            NavRow("Backup & about", "Export, import, reset; version and privacy", Icons.Rounded.Backup) { navigate(Screen.About) }
        }
        Section("This app") {
            PickerRow("Theme", AppThemeMode.entries, s.appTheme, { it.label }, { m -> SettingsRepository.update { it.copy(appTheme = m) } })
            Divider()
            SwitchRow("Pure black", s.pureBlack, { v -> SettingsRepository.update { it.copy(pureBlack = v) } }, "True black backgrounds in dark mode")
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ======================================================================
// Search
// ======================================================================

/** One searchable place: what it's called, other words people use, and where it lives. */
data class SearchEntry(val title: String, val keywords: String, val screen: Screen, val section: String? = null)

private val LOOK = Screen.Appearance
private val INDEX = listOf(
    SearchEntry("Turn the island on or off", "enable disable master switch status", Screen.Home),
    SearchEntry("Finish setting up", "permissions setup checklist start", Screen.Home),
    SearchEntry("Theme and colours", "dark light pure black material you custom accent colour color opacity transparent", LOOK, "Theme"),
    SearchEntry("Album artwork colours", "music cover tint match artwork gradient", LOOK, "Theme"),
    SearchEntry("Shape and border", "style pill rounded notch floating shadow outline border", LOOK, "Style"),
    SearchEntry("Size", "width height small medium large custom corner radius bigger smaller", LOOK, "Size"),
    SearchEntry("Position", "move offset camera cut-out cutout punch hole align left right centre center up down", LOOK, "Position"),
    SearchEntry("Fine-tune position", "calibration nudge pixel exact", Screen.Calibration),
    SearchEntry("When nothing is happening", "idle clock battery hidden small pill", LOOK, "When nothing is happening"),
    SearchEntry("Screen care", "burn-in burn in oled dim pixel shift protect", LOOK, "Screen care"),
    SearchEntry("Motion", "animation speed fast slow bouncy spring smooth", LOOK, "Motion"),
    SearchEntry("App theme", "settings app dark mode light mode pure black", Screen.More, "This app"),
    SearchEntry("Notification style", "pill card how long stays duration message content privacy hide text reply action buttons", Screen.Notifications, "Style"),
    SearchEntry("Phone's own pop-ups", "heads-up heads up floating notifications overlap step aside whatsapp sms", Screen.Notifications, "When the phone shows its own pop-up"),
    SearchEntry("Which apps notify", "filter block allow apps silent low importance do not disturb dnd", Screen.Notifications, "Filters"),
    SearchEntry("What the island shows", "order priority music navigation maps calls timers stopwatch recording downloads progress charging flashlight audio devices sound mode turn off", Screen.Integrations, "Order and switches"),
    SearchEntry("Music", "media player visualiser visualizer bars paused collapse delay ignored apps spotify youtube", Screen.Integrations, "Music"),
    SearchEntry("Charging and battery", "charger plug animation low battery alert percent", Screen.Integrations, "Charging & battery"),
    SearchEntry("Live updates", "sports scores delivery rides food ongoing", Screen.Integrations, "Live updates"),
    SearchEntry("Quick alerts", "volume indicator events duration headphones bluetooth", Screen.Integrations, "Quick alerts"),
    SearchEntry("Shortcuts page", "tiles torch flashlight volume brightness screenshot lock recent apps quick panel edit", Screen.Shortcuts),
    SearchEntry("Gestures", "tap double tap long press swipe up down left right", Screen.Gestures, "Gestures"),
    SearchEntry("Vibration", "haptic feedback buzz", Screen.Gestures, "Haptic feedback"),
    SearchEntry("Widget in the island", "home screen widget", Screen.Gestures, "Widget"),
    SearchEntry("Hiding", "hide landscape full screen fullscreen video game apps hide for a while", Screen.Behaviour, "Hiding"),
    SearchEntry("Lock screen", "keyguard locked always on display aod", Screen.Behaviour, "Lock screen"),
    SearchEntry("Open cards", "auto collapse close after seconds tap outside expanded", Screen.Behaviour, "Open cards"),
    SearchEntry("Timer", "countdown presets minutes", Screen.Tools, "Timer"),
    SearchEntry("Stopwatch", "laps", Screen.Tools, "Stopwatch"),
    SearchEntry("Flashlight", "torch", Screen.Tools, "Flashlight"),
    SearchEntry("Permissions", "accessibility notification access overlay display over other apps battery restricted settings banking yono", Screen.Permissions),
    SearchEntry("Backup", "export import reset all settings restore", Screen.About, "Backup"),
    SearchEntry("Diagnostics", "crash report bug support log problem not working", Screen.Diagnostics),
)

private fun place(e: SearchEntry): String {
    val where = when (e.screen) {
        Screen.Home -> "Island"
        Screen.Appearance -> "Look"
        Screen.More -> "More"
        else -> e.screen.title
    }
    return if (e.section != null && e.section != e.title) "$where › ${e.section}" else where
}

/** Search every setting by name or by the words people use for it. */
@Composable
fun SearchScreen(onPick: (SearchEntry) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val terms = query.lowercase().split(' ').filter { it.isNotBlank() }
    val results = if (terms.isEmpty()) INDEX else INDEX.filter { e ->
        val hay = (e.title + " " + e.keywords + " " + (e.section ?: "")).lowercase()
        terms.all { hay.contains(it) }
    }
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear search") } },
            placeholder = { Text("Try “size”, “lock screen”, “pop-up”…") },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { results.firstOrNull()?.let(onPick) }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus),
        )
        if (results.isEmpty()) {
            Text(
                "Nothing matches “$query”. Try a simpler word.",
                color = TextDim, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        } else {
            Section(if (terms.isEmpty()) "All settings" else "${results.size} found") {
                results.forEachIndexed { i, e ->
                    if (i > 0) Divider()
                    NavRow(e.title, place(e)) { onPick(e) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
