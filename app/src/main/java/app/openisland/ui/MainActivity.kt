package app.openisland.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.openisland.core.WidgetHostManager
import app.openisland.service.IslandServices
import app.openisland.settings.Gesture
import app.openisland.settings.SettingsRepository
import app.openisland.ui.screens.AboutScreen
import app.openisland.ui.screens.AppPickTarget
import app.openisland.ui.screens.AppPickerScreen
import app.openisland.ui.screens.AppearanceScreen
import app.openisland.ui.screens.BehaviourScreen
import app.openisland.ui.screens.CalibrationScreen
import app.openisland.ui.screens.ShortcutsScreen
import app.openisland.ui.screens.DiagnosticsScreen
import app.openisland.ui.screens.GesturesScreen
import app.openisland.ui.screens.HomeScreen
import app.openisland.ui.screens.IntegrationsScreen
import app.openisland.ui.screens.NotificationsScreen
import app.openisland.ui.screens.PermissionsScreen
import app.openisland.ui.screens.Screen
import app.openisland.ui.screens.ToolsScreen
import app.openisland.ui.screens.WidgetPickerScreen
import app.openisland.ui.theme.AppTheme
import app.openisland.ui.theme.appIsDark

class MainActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)
    private val stack = mutableStateListOf<Screen>(Screen.Home)

    private var pendingWidgetId = -1
    private var pendingWidgetInfo: AppWidgetProviderInfo? = null

    private val bindLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val info = pendingWidgetInfo
        if (result.resultCode == Activity.RESULT_OK && info != null) configureOrSave(pendingWidgetId, info)
        else releasePending()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val dark = appIsDark()
            DisposableEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent),
                )
                onDispose { }
            }
            AppTheme { AppRoot() }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Lets the island open a specific settings screen (e.g. "Edit shortcuts"). */
    private fun handleIntent(intent: Intent?) {
        when (intent?.getStringExtra(EXTRA_SCREEN)) {
            "shortcuts" -> if (stack.lastOrNull() != Screen.Shortcuts) stack.add(Screen.Shortcuts)
            null -> Unit
            else -> SCREENS[intent.getStringExtra(EXTRA_SCREEN)]?.let { if (stack.lastOrNull() != it) stack.add(it) }
        }
        intent?.removeExtra(EXTRA_SCREEN)
    }

    override fun onResume() {
        super.onResume()
        refresh++
        app.openisland.integrations.BatteryState.refresh(this)
        IslandServices.sync(this)
    }

    private fun navigate(screen: Screen) { stack.add(screen) }
    private fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun AppRoot() {
        val current = stack.last()
        BackHandler(enabled = stack.size > 1) { back() }
        Scaffold(
            topBar = {
                if (current != Screen.Home) {
                    TopAppBar(
                        title = { Text(current.title, style = MaterialTheme.typography.titleLarge) },
                        navigationIcon = {
                            IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                    )
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            AnimatedContent(
                targetState = current,
                transitionSpec = {
                    val forward = initialState in stack
                    if (forward) (slideInHorizontally { it / 6 } + fadeIn()).togetherWith(fadeOut())
                    else (slideInHorizontally { -it / 6 } + fadeIn()).togetherWith(fadeOut())
                },
                label = "screens",
                modifier = Modifier.padding(padding)
            ) { screen ->
                Box(Modifier.fillMaxSize()) {
                    when (screen) {
                        is Screen.AppPicker -> AppPickerScreen(screen.target, screen.gesture) { back() }
                        Screen.WidgetPicker -> WidgetPickerScreen { info -> startWidgetBinding(info) }
                        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            when (screen) {
                                Screen.Home -> HomeScreen(refresh) { navigate(it) }
                                Screen.Permissions -> PermissionsScreen(refresh)
                                Screen.Appearance -> AppearanceScreen()
                                Screen.Notifications -> NotificationsScreen { navigate(it) }
                                Screen.Integrations -> IntegrationsScreen { navigate(it) }
                                Screen.Gestures -> GesturesScreen { navigate(it) }
                                Screen.Behaviour -> BehaviourScreen { navigate(it) }
                                Screen.Tools -> ToolsScreen()
                                Screen.About -> AboutScreen()
                                Screen.Calibration -> CalibrationScreen()
                                Screen.Shortcuts -> ShortcutsScreen { navigate(it) }
                                Screen.Diagnostics -> DiagnosticsScreen(refresh)
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------------- widget binding ----------------

    private fun startWidgetBinding(info: AppWidgetProviderInfo) {
        val host = WidgetHostManager.host(this)
        val id = host.allocateAppWidgetId()
        pendingWidgetId = id
        pendingWidgetInfo = info
        val manager = AppWidgetManager.getInstance(this)
        if (manager.bindAppWidgetIdIfAllowed(id, info.provider)) {
            configureOrSave(id, info)
        } else {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            runCatching { bindLauncher.launch(intent) }.onFailure {
                releasePending()
                Toast.makeText(this, "This device doesn't allow binding widgets", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun configureOrSave(id: Int, info: AppWidgetProviderInfo) {
        if (info.configure != null) {
            runCatching {
                WidgetHostManager.host(this).startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIGURE, null)
            }.onFailure { saveWidget(id) }
        } else saveWidget(id)
    }

    @Deprecated("Needed for AppWidgetHost.startAppWidgetConfigureActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CONFIGURE) {
            if (resultCode == Activity.RESULT_OK) saveWidget(pendingWidgetId) else releasePending()
        }
    }

    private fun saveWidget(id: Int) {
        val old = SettingsRepository.current.widgetId
        if (old != -1 && old != id) WidgetHostManager.release(this, old)
        SettingsRepository.update { it.copy(widgetId = id) }
        pendingWidgetId = -1
        pendingWidgetInfo = null
        Toast.makeText(this, "Widget added to the island", Toast.LENGTH_SHORT).show()
        back()
    }

    private fun releasePending() {
        if (pendingWidgetId != -1) WidgetHostManager.release(this, pendingWidgetId)
        pendingWidgetId = -1
        pendingWidgetInfo = null
    }

    companion object {
        const val EXTRA_SCREEN = "app.openisland.SCREEN"

        /** Screens that can be opened directly (support links, device tests). */
        val SCREENS: Map<String, Screen> = mapOf(
            "permissions" to Screen.Permissions, "appearance" to Screen.Appearance, "notifications" to Screen.Notifications,
            "integrations" to Screen.Integrations, "gestures" to Screen.Gestures, "behaviour" to Screen.Behaviour,
            "tools" to Screen.Tools, "about" to Screen.About, "calibration" to Screen.Calibration,
            "diagnostics" to Screen.Diagnostics, "widget" to Screen.WidgetPicker,
        )
        private const val REQ_CONFIGURE = 4711
    }
}
