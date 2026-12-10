package app.openisland

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import app.openisland.settings.AppThemeMode
import app.openisland.settings.IslandSettings
import app.openisland.ui.screens.AboutScreen
import app.openisland.ui.screens.AppearanceScreen
import app.openisland.ui.screens.BehaviourScreen
import app.openisland.ui.screens.CalibrationScreen
import app.openisland.ui.screens.DiagnosticsScreen
import app.openisland.ui.screens.GesturesScreen
import app.openisland.ui.screens.HomeScreen
import app.openisland.ui.screens.IntegrationsScreen
import app.openisland.ui.screens.NotificationsScreen
import app.openisland.ui.screens.PermissionsScreen
import app.openisland.ui.screens.ToolsScreen
import app.openisland.ui.theme.AppTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every settings screen in dark (and some in light) mode and saves a PNG of the first
 * screenful of each. Subclasses pick the phone size.
 */
abstract class SettingsScreensScreenshotTest(
    private val screen: String,
    private val dark: Boolean,
    private val device: String,
) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        resetState(IslandSettings(appTheme = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT, onboardingDone = true))
    }

    @Test
    fun render() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            AppTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    if (screen in SELF_SCROLLING) {
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) { SCREENS.getValue(screen)() }
                    } else {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            SCREENS.getValue(screen)()
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        val mode = if (dark) "dark" else "light"
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/screens/$device-$mode/$screen.png")
    }

    companion object {
        val SCREENS: Map<String, @Composable () -> Unit> = mapOf(
            "home" to { HomeScreen(0) {} },
            "activities" to { app.openisland.ui.screens.ActivitiesScreen {} },
            "more" to { app.openisland.ui.screens.MoreScreen(0) {} },
            "search" to { app.openisland.ui.screens.SearchScreen {} },
            "permissions" to { PermissionsScreen(0) },
            "appearance" to { AppearanceScreen() },
            "notifications" to { NotificationsScreen {} },
            "live_activities" to { IntegrationsScreen {} },
            "gestures" to { GesturesScreen {} },
            "behaviour" to { BehaviourScreen {} },
            "timer" to { ToolsScreen() },
            "calibration" to { CalibrationScreen() },
            "diagnostics" to { DiagnosticsScreen(0) },
            "about" to { AboutScreen() },
        )
        val SELF_SCROLLING = setOf("appearance")
    }
}

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = Devices.SMALL_PHONE)
class SmallPhoneScreensTest(screen: String) : SettingsScreensScreenshotTest(screen, true, "small_phone") {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun params(): List<Array<Any>> = SCREENS.keys.map { arrayOf<Any>(it) }
    }
}

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = Devices.LARGE_PHONE)
class LargePhoneScreensTest(screen: String, dark: Boolean) : SettingsScreensScreenshotTest(screen, dark, "large_phone") {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-dark={1}")
        fun params(): List<Array<Any>> =
            SCREENS.keys.map { arrayOf<Any>(it, true) } + listOf("home", "appearance", "permissions").map { arrayOf<Any>(it, false) }
    }
}
