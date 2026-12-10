package app.openisland

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.openisland.island.IslandSurface
import app.openisland.island.IslandThemeProvider
import app.openisland.island.rememberIslandColors
import app.openisland.settings.IslandSettings
import app.openisland.settings.SettingsRepository
import app.openisland.ui.screens.IslandPreview
import app.openisland.ui.screens.PreviewState
import app.openisland.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.RobolectricTestRunner

/**
 * Sweeps every settings variant (smallest, largest, absurd imported values, every style × theme,
 * every idle mode) across every island state, including the settings-app preview.
 * Nothing is captured; the test fails if any combination throws, like the negative-padding crash
 * reported on a POCO M4 Pro.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = Devices.SMALL_PHONE)
class ExtremeSettingsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() = resetState()

    @Test
    fun islandSurvivesEverySettingsVariantInEveryState() {
        var settings by mutableStateOf(IslandSettings())
        var state by mutableStateOf(States.all.first())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val colors = rememberIslandColors(settings, null)
            IslandThemeProvider(settings, colors) {
                IslandSurface(settings, state.focus, state.expanded, state.activities, state.notification, colors, interactive = false)
            }
        }
        var combos = 0
        for ((name, raw) in SettingsVariants.all) {
            // What the app would actually use: repository sanitising applies to every load and import.
            val s = raw.sanitized()
            for (st in States.all) {
                try {
                    settings = s
                    state = st
                    compose.mainClock.advanceTimeBy(400)
                    combos++
                } catch (t: Throwable) {
                    throw AssertionError("Island crashed with settings '$name' in state '${st.name}': $t", t)
                }
            }
        }
        assertTrue("expected to render many combinations, rendered $combos", combos > 500)
    }

    @Test
    fun settingsAppPreviewSurvivesExtremeOffsetsAndSizes() {
        compose.mainClock.autoAdvance = false
        var preview by mutableStateOf(PreviewState.IDLE)
        compose.setContent {
            AppTheme {
                val s by SettingsRepository.settings.collectAsState()
                Column { IslandPreview(s, preview) }
            }
        }
        val variants = SettingsVariants.all.map { it.first to it.second } +
            listOf(-60f, -41f, -7f, 0f, 120f, 300f).map { y -> "offsetY_$y" to IslandSettings(offsetYDp = y) }
        for ((name, s) in variants) {
            for (p in PreviewState.entries) {
                try {
                    SettingsRepository.update { s }
                    preview = p
                    compose.mainClock.advanceTimeBy(400)
                } catch (t: Throwable) {
                    throw AssertionError("Settings preview crashed with '$name' showing '${p.label}': $t", t)
                }
            }
        }
    }
}
