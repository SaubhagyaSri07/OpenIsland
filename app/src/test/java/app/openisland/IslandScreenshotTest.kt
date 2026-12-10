package app.openisland

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.openisland.island.IslandSurface
import app.openisland.island.IslandThemeProvider
import app.openisland.island.rememberIslandColors
import app.openisland.settings.IslandSettings
import app.openisland.settings.IslandStyle
import app.openisland.settings.IslandTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws every island state (compact pills, events and expanded cards) and saves a PNG of each.
 * Runs once per look: default dark, light, and a couple of styles.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = Devices.PHONE)
class IslandScreenshotTest(private val look: String, private val stateName: String) {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() = resetState()

    @Test
    fun render() {
        val s = looks().getValue(look)
        val state = States.byName(stateName)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val musicOpen = (state.expanded as? app.openisland.core.Expanded.Activity)?.let { state.activities[it.id] is app.openisland.core.MediaActivity } == true
            val colors = rememberIslandColors(
                s, Samples.media.artColor.takeIf { musicOpen || state.focus.toString().contains("Media") }, tintFromArt = musicOpen,
            )
            // A wallpaper-like backdrop so transparent and light themes are visible in the PNG.
            Box(Modifier.background(Color(0xFF3A4A7A)).padding(12.dp)) {
                IslandThemeProvider(s, colors) {
                    IslandSurface(s, state.focus, state.expanded, state.activities, state.notification, colors, interactive = false)
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_500)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/island/$look/${state.name}.png")
    }

    companion object {
        fun looks(): Map<String, IslandSettings> = mapOf(
            "dark" to IslandSettings(),
            "light" to IslandSettings(theme = IslandTheme.LIGHT),
            "outlined" to IslandSettings(style = IslandStyle.OUTLINE, theme = IslandTheme.AMOLED),
            "notch" to IslandSettings(style = IslandStyle.NOTCH),
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}/{1}")
        fun params(): List<Array<Any>> = buildList {
            // Every state in the default look; a representative subset in the others.
            StateNames.all.forEach { add(arrayOf<Any>("dark", it)) }
            val subset = listOf("idle", "compact_media", "compact_notification", "event_charging_started", "card_media", "card_notification", "card_quick_panel")
            listOf("light", "outlined", "notch").forEach { look -> subset.forEach { add(arrayOf<Any>(look, it)) } }
        }
    }
}
