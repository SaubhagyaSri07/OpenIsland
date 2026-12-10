package app.openisland

import android.app.Notification
import android.os.Bundle
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import app.openisland.core.ChronoActivity
import app.openisland.core.IslandStore
import app.openisland.core.NavigationActivity
import app.openisland.core.ProgressActivity
import app.openisland.integrations.NotificationParser
import app.openisland.settings.Integration
import app.openisland.settings.IslandSettings
import app.openisland.settings.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import org.robolectric.annotation.Config

/** Settings storage and notification classification. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class)
class LogicTest {

    @Before
    fun setUp() = resetState()

    // ---------------- settings ----------------

    @Test
    fun settingsSurviveExportAndImport() {
        val custom = IslandSettings(offsetXDp = 12f, offsetYDp = -7f, collapsedHeightDp = 40f, idleMode = app.openisland.settings.IdleMode.CLOCK)
        SettingsRepository.update { custom }
        val json = SettingsRepository.exportJson()
        SettingsRepository.update { IslandSettings() }
        assertTrue(SettingsRepository.importJson(json))
        val back = SettingsRepository.current
        assertEquals(12f, back.offsetXDp)
        assertEquals(-7f, back.offsetYDp)
        assertEquals(40f, back.collapsedHeightDp)
        assertEquals(app.openisland.settings.IdleMode.CLOCK, back.idleMode)
    }

    @Test
    fun garbageBackupIsRejected() {
        assertFalse(SettingsRepository.importJson("this is not json"))
    }

    @Test
    fun outOfRangeValuesAreClamped() {
        val s = SettingsRepository.parse("""{"offsetYDp": -9999, "collapsedHeightDp": -3, "opacity": 7, "expandedWidthDp": 100000, "timerPresetsMin": [-1, 0]}""")
        assertEquals(-60f, s.offsetYDp)
        assertEquals(18f, s.collapsedHeightDp)
        assertEquals(1f, s.opacity)
        assertEquals(600f, s.expandedWidthDp)
        assertEquals(listOf(1, 5, 10, 25), s.timerPresetsMin)
    }

    @Test
    fun unknownKeysAndEnumsFallBackToDefaults() {
        val s = SettingsRepository.parse("""{"theme": "NEON", "futureSetting": true}""")
        assertEquals(IslandSettings().theme, s.theme)
    }

    @Test
    fun screenshotStateNamesMatchStates() {
        assertEquals(StateNames.all, States.all.map { it.name })
    }

    @Test
    fun shortcutListIsCleanedUp() {
        val s = IslandSettings(
            shortcutTiles = listOf("torch", "torch", "bogus", "app:", "app:com.whatsapp") + (1..30).map { "app:com.example.app$it" }
        ).sanitized()
        assertEquals(listOf("torch", "app:com.whatsapp"), s.shortcutTiles.take(2))
        assertEquals(IslandSettings.MAX_SHORTCUTS, s.shortcutTiles.size)
        assertTrue("bogus" !in s.shortcutTiles && "app:" !in s.shortcutTiles)
    }

    @Test
    fun shortcutsSurviveExportAndImport() {
        SettingsRepository.update { it.copy(shortcutTiles = listOf("app:com.whatsapp", "lock", "torch")) }
        val json = SettingsRepository.exportJson()
        SettingsRepository.update { IslandSettings() }
        assertTrue(SettingsRepository.importJson(json))
        assertEquals(listOf("app:com.whatsapp", "lock", "torch"), SettingsRepository.current.shortcutTiles)
    }

    // ---------------- phone pop-ups ----------------

    @Test
    fun popupDetection() {
        val high = android.app.NotificationManager.IMPORTANCE_HIGH
        val default = android.app.NotificationManager.IMPORTANCE_DEFAULT
        assertTrue(NotificationParser.showsSystemPopup(high, true, locked = false, quietUpdate = false))
        assertFalse(NotificationParser.showsSystemPopup(default, true, locked = false, quietUpdate = false))
        assertFalse(NotificationParser.showsSystemPopup(high, true, locked = true, quietUpdate = false))
        assertFalse(NotificationParser.showsSystemPopup(high, false, locked = false, quietUpdate = false))
        assertFalse(NotificationParser.showsSystemPopup(high, true, locked = false, quietUpdate = true))
        assertFalse(NotificationParser.showsSystemPopup(null, true, locked = false, quietUpdate = false))
    }

    @Test
    fun islandStepsAsideButNotWhileACardIsOpen() {
        IslandStore.stepAside(5_000)
        assertTrue(IslandStore.stepAsideUntil.value > 0)
        resetState()
        ShadowLooper.idleMainLooper(6, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals(0L, IslandStore.stepAsideUntil.value)
        IslandStore.expand(app.openisland.core.Expanded.QuickPanel)
        IslandStore.stepAside(5_000)
        assertEquals(0L, IslandStore.stepAsideUntil.value)
    }

    // ---------------- notifications ----------------

    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Suppress("DEPRECATION")
    private fun sbn(pkg: String, id: Int, n: Notification) = StatusBarNotification(
        pkg, pkg, id, null, Process.myUid(), 0, 0, n, Process.myUserHandle(), System.currentTimeMillis()
    )

    private fun builder(extras: Bundle.() -> Unit = {}) = Notification.Builder(ctx, "test").apply {
        setSmallIcon(android.R.drawable.ic_dialog_info)
        addExtras(Bundle().apply(extras))
    }

    private fun idle() = ShadowLooper.idleMainLooper()

    @Test
    fun mapsNavigationBecomesNavigationActivity() {
        val n = builder().setContentTitle("200 m").setContentText("Turn right onto MG Road")
            .setSubText("12 min · 4.3 km").setOngoing(true).setCategory(Notification.CATEGORY_NAVIGATION).build()
        NotificationParser(ctx).handlePosted(sbn("com.google.android.apps.maps", 1, n), null, initial = false)
        idle()
        val nav = IslandStore.activities.value.values.filterIsInstance<NavigationActivity>().single()
        assertEquals("200 m", nav.distance)
        assertEquals("Turn right onto MG Road", nav.instruction)
    }

    @Test
    fun countdownChronometerBecomesTimer() {
        val n = builder().setContentTitle("Rest").setOngoing(true).setUsesChronometer(true)
            .setChronometerCountDown(true).setWhen(System.currentTimeMillis() + 90_000).build()
        NotificationParser(ctx).handlePosted(sbn("com.example.workout", 2, n), null, initial = false)
        idle()
        val chrono = IslandStore.activities.value.values.filterIsInstance<ChronoActivity>().single()
        assertEquals(Integration.TIMER, chrono.integration)
        assertTrue(chrono.countDown)
    }

    @Test
    fun ongoingProgressBecomesProgressActivityAndDisappearsWhenDone() {
        val parser = NotificationParser(ctx)
        val running = builder().setContentTitle("file.zip").setOngoing(true).setProgress(100, 40, false).build()
        parser.handlePosted(sbn("com.android.chrome", 3, running), null, initial = false)
        idle()
        assertEquals(40, IslandStore.activities.value.values.filterIsInstance<ProgressActivity>().single().progress)
        val done = builder().setContentTitle("file.zip").setOngoing(true).setProgress(100, 100, false).build()
        parser.handlePosted(sbn("com.android.chrome", 3, done), null, initial = false)
        idle()
        assertTrue(IslandStore.activities.value.values.none { it is ProgressActivity })
    }

    @Test
    fun messageShowsSenderAndGroupName() {
        val me = android.app.Person.Builder().setName("Me").build()
        val aisha = android.app.Person.Builder().setName("Aisha").build()
        val style = Notification.MessagingStyle(me).setConversationTitle("Weekend plans").setGroupConversation(true)
            .addMessage("Dinner at 8?", System.currentTimeMillis(), aisha)
        val n = builder().setStyle(style).build()
        NotificationParser(ctx).handlePosted(sbn("com.whatsapp", 4, n), null, initial = false)
        idle()
        val item = IslandStore.notification.value
        assertNotNull(item)
        assertEquals("Aisha", item!!.title)
        assertEquals("Dinner at 8?", item.text)
        assertEquals("Weekend plans", item.conversationTitle)
    }

    @Test
    fun groupSummariesAndExistingNotificationsDoNotPopUp() {
        val parser = NotificationParser(ctx)
        val summary = builder().setContentTitle("2 new messages").setGroup("g").setGroupSummary(true).build()
        parser.handlePosted(sbn("com.whatsapp", 5, summary), null, initial = false)
        val old = builder().setContentTitle("Old").setContentText("Already there before the listener connected").build()
        parser.handlePosted(sbn("com.example.mail", 6, old), null, initial = true)
        idle()
        assertNull(IslandStore.notification.value)
    }

    @Test
    fun blockedAppsAreFiltered() {
        SettingsRepository.update { it.copy(notificationApps = setOf("com.spam")) }
        val n = builder().setContentTitle("Buy now").setContentText("Limited offer").build()
        NotificationParser(ctx).handlePosted(sbn("com.spam", 7, n), null, initial = false)
        idle()
        assertNull(IslandStore.notification.value)
    }
}
