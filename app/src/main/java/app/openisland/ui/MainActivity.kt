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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.openisland.ui.components.ScrollScreen
import app.openisland.ui.components.Undo
import app.openisland.ui.screens.ActivitiesScreen
import app.openisland.ui.screens.MoreScreen
import app.openisland.ui.screens.SearchEntry
import app.openisland.ui.screens.SearchScreen
import app.openisland.ui.screens.Tab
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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

    /** Lets the island (and links) open a specific settings screen (e.g. "Edit shortcuts"). */
    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val name = intent.getStringExtra(EXTRA_SCREEN) ?: return
        intent.removeExtra(EXTRA_SCREEN)
        val target = SCREENS[name] ?: return
        val tab = Tab.entries.firstOrNull { it.root == target }
        if (tab != null) selectTab(tab) else if (stack.lastOrNull() != target) stack.add(target)
    }

    override fun onResume() {
        super.onResume()
        refresh++
        app.openisland.integrations.BatteryState.refresh(this)
        IslandServices.sync(this)
    }

    /** A section to scroll to on the next screen shown (from search). */
    private var jump by mutableStateOf<Pair<Screen, String>?>(null)

    private fun navigate(screen: Screen) { stack.add(screen) }
    private fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    private fun selectTab(tab: Tab) {
        stack.clear()
        stack.add(tab.root)
    }

    private fun openFromSearch(e: SearchEntry) {
        val tab = Tab.entries.firstOrNull { it.root == e.screen }
        if (tab != null) selectTab(tab) else {
            // Search sits on top of a tab; replace it with the result.
            if (stack.lastOrNull() == Screen.Search) stack.removeAt(stack.lastIndex)
            stack.add(e.screen)
        }
        jump = e.section?.let { e.screen to it }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun AppRoot() {
        val current = stack.last()
        val tab = Tab.entries.firstOrNull { it.root == stack.first() } ?: Tab.ISLAND
        val atRoot = stack.size == 1
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(Unit) {
            Undo.offers.collect { offer ->
                val result = snackbar.showSnackbar(offer.message, actionLabel = "Undo", duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) SettingsRepository.update { offer.before }
            }
        }
        // Back: go up a level; at the top of another tab, go to the Island tab first.
        BackHandler(enabled = stack.size > 1 || tab != Tab.ISLAND) {
            if (stack.size > 1) back() else selectTab(Tab.ISLAND)
        }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (atRoot && tab == Tab.ISLAND) "OpenIsland" else current.title,
                            style = if (atRoot) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                        )
                    },
                    navigationIcon = {
                        if (!atRoot) IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    },
                    actions = {
                        if (current != Screen.Search) {
                            IconButton(onClick = { navigate(Screen.Search) }) { Icon(Icons.Rounded.Search, "Search settings") }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            },
            bottomBar = {
                if (atRoot) {
                    NavigationBar {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(
                                selected = t == tab,
                                onClick = { selectTab(t) },
                                icon = { Icon(t.icon, null) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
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
                val jumpTo = jump?.takeIf { it.first == screen }?.second
                val jumped = { jump = null }
                Box(Modifier.fillMaxSize()) {
                    when (screen) {
                        is Screen.AppPicker -> AppPickerScreen(screen.target, screen.gesture) { back() }
                        Screen.WidgetPicker -> WidgetPickerScreen { info -> startWidgetBinding(info) }
                        Screen.Appearance -> AppearanceScreen(jumpTo, jumped) { navigate(it) }
                        else -> ScrollScreen(jumpTo, jumped) {
                            when (screen) {
                                Screen.Home -> HomeScreen(refresh) { navigate(it) }
                                Screen.Activities -> ActivitiesScreen { navigate(it) }
                                Screen.More -> MoreScreen(refresh) { navigate(it) }
                                Screen.Search -> SearchScreen { openFromSearch(it) }
                                Screen.Permissions -> PermissionsScreen(refresh)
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
            "home" to Screen.Home, "look" to Screen.Appearance, "appearance" to Screen.Appearance,
            "activities" to Screen.Activities, "more" to Screen.More, "search" to Screen.Search,
            "permissions" to Screen.Permissions, "notifications" to Screen.Notifications,
            "integrations" to Screen.Integrations, "gestures" to Screen.Gestures, "behaviour" to Screen.Behaviour,
            "tools" to Screen.Tools, "about" to Screen.About, "calibration" to Screen.Calibration,
            "diagnostics" to Screen.Diagnostics, "widget" to Screen.WidgetPicker, "shortcuts" to Screen.Shortcuts,
        )
        private const val REQ_CONFIGURE = 4711
    }
}
