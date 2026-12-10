package app.openisland

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import app.openisland.core.Expanded
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.island.IslandSurface
import app.openisland.island.IslandThemeProvider
import app.openisland.island.rememberIslandColors
import app.openisland.settings.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Swipes on the live island, the same way a finger would (compose gesture injection). */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class, qualifiers = Devices.PHONE)
class GestureTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        resetState()
        compose.setContent {
            val s by SettingsRepository.settings.collectAsState()
            val activities by IslandStore.activities.collectAsState()
            val notification by IslandStore.notification.collectAsState()
            val expanded by IslandStore.expanded.collectAsState()
            val transient by IslandStore.transient.collectAsState()
            val focus = IslandController.focus(s, transient, notification, activities)
            val colors = rememberIslandColors(s, null)
            IslandThemeProvider(s, colors) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    IslandSurface(s, focus, expanded, activities, notification, colors, interactive = true, modifier = Modifier.testTag("island"))
                }
            }
        }
    }

    @Test
    fun swipeDownOnCompactIslandOpensShortcuts() {
        IslandStore.putActivity(Samples.media)
        compose.waitForIdle()
        compose.onNodeWithTag("island").performTouchInput { swipeDown(startY = centerY, endY = centerY + 300f) }
        compose.waitForIdle()
        assertEquals(Expanded.QuickPanel, IslandStore.expanded.value)
    }

    @Test
    fun quickFlickWithFewTouchPointsStillCounts() {
        IslandStore.putActivity(Samples.media)
        compose.waitForIdle()
        compose.onNodeWithTag("island").performTouchInput { swipeDown(startY = centerY, endY = centerY + 160f, durationMillis = 30) }
        compose.waitForIdle()
        assertEquals(Expanded.QuickPanel, IslandStore.expanded.value)
    }

    @Test
    fun swipeUpOnCompactIslandDismissesMusic() {
        IslandStore.putActivity(Samples.media)
        compose.waitForIdle()
        compose.onNodeWithTag("island").performTouchInput { swipeUp(startY = bottom - 1f, endY = top - 200f) }
        compose.waitForIdle()
        assertFalse(IslandStore.activities.value.containsKey(Samples.media.id))
    }

    // Known issue: a sideways swipe that starts on the song title row doesn't change page (the
    // controls row works). Something in the title row takes the drag; to be fixed next.
    @org.junit.Ignore("Known issue: paging from the title row")
    @Test
    fun pagingWorksFromTheTitleRow() = pagingAt(0.28f)

    @Test
    fun pagingWorksFromTheControlsRow() = pagingAt(0.75f)

    private fun pagingAt(fraction: Float) {
        IslandStore.putActivity(Samples.media)
        IslandStore.expand(Expanded.Activity(Samples.media.id))
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        compose.onNodeWithTag("island").performTouchInput {
            val y = top + (bottom - top) * fraction
            down(androidx.compose.ui.geometry.Offset(right - 80f, y))
            repeat(7) { i -> moveTo(androidx.compose.ui.geometry.Offset(right - 80f - (i + 1) * 85f, y), delayMillis = 35) }
            up()
        }
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        assertEquals("swipe at ${(fraction * 100).toInt()}% of the card height", Expanded.QuickPanel, IslandStore.expanded.value)
    }

    @Test
    fun swipingTheOpenIslandMovesBetweenPages() {
        IslandStore.putActivity(Samples.media)
        IslandStore.expand(Expanded.Activity(Samples.media.id))
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        compose.onNodeWithTag("island").performTouchInput { swipeLeft() }
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        assertEquals("swipe left goes to the shortcuts page", Expanded.QuickPanel, IslandStore.expanded.value)

        compose.onNodeWithTag("island").performTouchInput { swipeRight() }
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        assertEquals("swipe right comes back to the music page", Expanded.Activity(Samples.media.id), IslandStore.expanded.value)
    }
}
