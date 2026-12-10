package app.openisland.ui.screens

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.openisland.settings.Gesture
import app.openisland.settings.GestureAction
import app.openisland.settings.GestureBinding
import app.openisland.settings.IslandSettings
import app.openisland.settings.SettingsRepository
import app.openisland.ui.theme.TextDim
import app.openisland.util.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class AppPickTarget(val title: String, val multi: Boolean, val hint: String) {
    NOTIFICATION_APPS("Notification apps", true, "Choose apps for the notification filter"),
    LIVE_UPDATE_APPS("Live update apps", true, "Ongoing notifications from these apps become live activities"),
    IGNORED_MEDIA("Ignored media apps", true, "Media from these apps won't appear in the island"),
    HIDDEN_APPS("Hide island in", true, "The island hides while these apps are open (needs accessibility)"),
    GESTURE_APP("Launch app", false, "App to open with this gesture"),
    SHORTCUT_APPS("Shortcut apps", true, "Apps to show on the island's shortcuts page"),
}

private fun selection(s: IslandSettings, target: AppPickTarget, gesture: Gesture?): Set<String> = when (target) {
    AppPickTarget.NOTIFICATION_APPS -> s.notificationApps
    AppPickTarget.LIVE_UPDATE_APPS -> s.liveUpdateApps
    AppPickTarget.IGNORED_MEDIA -> s.ignoredMediaApps
    AppPickTarget.HIDDEN_APPS -> s.hiddenApps
    AppPickTarget.GESTURE_APP -> setOfNotNull(gesture?.let { s.gesture(it).appPackage })
    AppPickTarget.SHORTCUT_APPS -> s.shortcutTiles.filter { it.startsWith("app:") }.map { it.removePrefix("app:") }.toSet()
}

private fun applyPick(target: AppPickTarget, gesture: Gesture?, pkg: String, checked: Boolean) = SettingsRepository.update { s ->
    fun Set<String>.toggle() = if (checked) this + pkg else this - pkg
    when (target) {
        AppPickTarget.NOTIFICATION_APPS -> s.copy(notificationApps = s.notificationApps.toggle())
        AppPickTarget.LIVE_UPDATE_APPS -> s.copy(liveUpdateApps = s.liveUpdateApps.toggle())
        AppPickTarget.IGNORED_MEDIA -> s.copy(ignoredMediaApps = s.ignoredMediaApps.toggle())
        AppPickTarget.HIDDEN_APPS -> s.copy(hiddenApps = s.hiddenApps.toggle())
        AppPickTarget.SHORTCUT_APPS -> {
            val tile = "app:$pkg"
            if (checked) {
                if (tile in s.shortcutTiles || s.shortcutTiles.size >= IslandSettings.MAX_SHORTCUTS) s
                else s.copy(shortcutTiles = s.shortcutTiles + tile)
            } else s.copy(shortcutTiles = s.shortcutTiles - tile)
        }
        AppPickTarget.GESTURE_APP -> if (gesture == null) s
            else s.copy(gestures = s.gestures + (gesture to GestureBinding(GestureAction.LAUNCH_APP, pkg)))
    }
}

@Composable
fun AppPickerScreen(target: AppPickTarget, gesture: Gesture?, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val s by SettingsRepository.settings.collectAsState()
    var apps by remember { mutableStateOf<List<AppInfo.LaunchableApp>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { AppInfo.launchableApps(ctx).filter { it.packageName != ctx.packageName } }
    }
    val selected = selection(s, target, gesture)

    Column(Modifier.fillMaxSize()) {
        Text(target.hint, color = TextDim, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text("Search apps") },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
        val list = apps
        if (list == null) {
            Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center) { CircularProgressIndicator() }
            return@Column
        }
        // Selected (including uninstalled/system ones) first, then the rest.
        val filtered = list.filter { query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true) }
            .sortedByDescending { it.packageName in selected }
        LazyColumn(Modifier.weight(1f)) {
            items(filtered, key = { it.packageName }) { app ->
                val checked = app.packageName in selected
                Row(
                    Modifier.fillMaxWidth().clickable {
                        applyPick(target, gesture, app.packageName, !checked || !target.multi)
                        if (!target.multi) onDone()
                    }.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val icon = remember(app.packageName) { AppInfo.icon(ctx, app.packageName, 96)?.asImageBitmap() }
                    if (icon != null) Image(icon, null, Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)))
                    else Spacer(Modifier.size(36.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.bodyLarge)
                        Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = TextDim)
                    }
                    if (target.multi) Checkbox(checked = checked, onCheckedChange = { applyPick(target, gesture, app.packageName, it) })
                    else RadioButton(selected = checked, onClick = { applyPick(target, gesture, app.packageName, true); onDone() })
                }
            }
        }
        if (target.multi) {
            Row(Modifier.fillMaxWidth().padding(8.dp)) {
                Text("${selected.size} selected", color = TextDim, modifier = Modifier.weight(1f).padding(16.dp))
                TextButton(onClick = onDone) { Text("Done") }
            }
        }
    }
}

@Composable
fun WidgetPickerScreen(onPick: (AppWidgetProviderInfo) -> Unit) {
    val ctx = LocalContext.current
    var providers by remember { mutableStateOf<List<Pair<String, AppWidgetProviderInfo>>?>(null) }
    LaunchedEffect(Unit) {
        providers = withContext(Dispatchers.IO) {
            AppWidgetManager.getInstance(ctx).installedProviders.map { p ->
                (AppInfo.label(ctx, p.provider.packageName) + " · " + p.loadLabel(ctx.packageManager)) to p
            }.sortedBy { it.first.lowercase() }
        }
    }
    val list = providers
    if (list == null) {
        Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center) { CircularProgressIndicator() }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(list, key = { it.second.provider.flattenToString() }) { (label, info) ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(info) }.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val icon = remember(info.provider) { AppInfo.icon(ctx, info.provider.packageName, 96)?.asImageBitmap() }
                if (icon != null) Image(icon, null, Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                    val density = ctx.resources.displayMetrics.density
                    Text("${(info.minWidth / density).toInt()} × ${(info.minHeight / density).toInt()} dp", style = MaterialTheme.typography.bodySmall, color = TextDim)
                }
            }
        }
    }
}
