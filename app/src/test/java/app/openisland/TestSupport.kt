package app.openisland

import android.app.Application
import android.os.SystemClock
import app.openisland.core.ChargingActivity
import app.openisland.core.ChronoActivity
import app.openisland.core.Expanded
import app.openisland.core.FlashlightActivity
import app.openisland.core.Focus
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.core.LiveActivity
import app.openisland.core.LiveUpdateActivity
import app.openisland.core.MediaActivity
import app.openisland.core.NavigationActivity
import app.openisland.core.NotifAction
import app.openisland.core.NotificationItem
import app.openisland.core.ProgressActivity
import app.openisland.core.TransientEvent
import app.openisland.integrations.Tools
import app.openisland.settings.IdleMode
import app.openisland.settings.Integration
import app.openisland.settings.IslandSettings
import app.openisland.settings.IslandStyle
import app.openisland.settings.IslandTheme
import app.openisland.settings.SettingsRepository

/** Test application: initialises singletons without starting services or overlays. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SettingsRepository.init(this)
        IslandController.init(this)
        Tools.init(this)
    }
}

/** Device sizes the screenshots are rendered at (Robolectric qualifiers). */
object Devices {
    const val SMALL_PHONE = "w320dp-h640dp-xhdpi"
    const val PHONE = "w393dp-h851dp-xxhdpi"
    const val LARGE_PHONE = "w430dp-h932dp-xxhdpi"
}

/** Resets all shared singletons so tests don't leak state into each other. */
fun resetState(settings: IslandSettings = IslandSettings()) {
    SettingsRepository.update { settings }
    IslandStore.removeActivitiesWhere { true }
    IslandStore.clearNotifications()
    IslandStore.clearTransient()
    IslandStore.collapse()
    IslandStore.unhide()
    IslandStore.calibrating.value = false
}

object Samples {
    val media = MediaActivity(
        id = "media", sourcePackage = "com.example.music", contentIntent = null, appLabel = "Music",
        title = "Midnight Drive", artist = "Neon Coast", album = "Night Lines", art = null, artColor = 0xFFFF8A65.toInt(),
        isPlaying = true, positionMs = 72_000, positionUpdatedAt = SystemClock.elapsedRealtime(),
        speed = 1f, durationMs = 215_000, canSeek = true, canSkipNext = true, canSkipPrev = true,
    )

    val timer = ChronoActivity(
        id = "timer", integration = Integration.TIMER, sourcePackage = null, contentIntent = null,
        appLabel = "Timer", title = "Timer", subtitle = "Running",
        anchorWallMs = System.currentTimeMillis() + 4 * 60_000 + 32_000, countDown = true, totalMs = 10 * 60_000L,
        internal = true,
        actions = listOf(NotifAction("Pause", null, localId = "timer_toggle"), NotifAction("+1 min", null, localId = "timer_add")),
    )

    val call = ChronoActivity(
        id = "call", integration = Integration.CALL, sourcePackage = "com.example.dialer", contentIntent = null,
        appLabel = "Phone", title = "Aisha", subtitle = "Ongoing call",
        anchorWallMs = System.currentTimeMillis() - 83_000, countDown = false,
    )

    val recorder = ChronoActivity(
        id = "rec", integration = Integration.RECORDER, sourcePackage = "com.google.android.apps.recorder", contentIntent = null,
        appLabel = "Recorder", title = "Recording", subtitle = "",
        anchorWallMs = System.currentTimeMillis() - 12_000, countDown = false,
    )

    val navigation = NavigationActivity(
        id = "nav", sourcePackage = "com.google.android.apps.maps", contentIntent = null,
        distance = "200 m", instruction = "Turn right onto MG Road", eta = "12 min · 4.3 km · 10:42",
        maneuverIcon = null, actions = listOf(NotifAction("Exit navigation", null)), notificationKey = "nav",
    )

    val progress = ProgressActivity(
        id = "dl", sourcePackage = "com.android.chrome", contentIntent = null, appLabel = "Chrome", appIcon = null,
        title = "report-final.pdf", text = "3.2 MB of 5.0 MB", progress = 64, max = 100, indeterminate = false,
        notificationKey = "dl",
    )

    val liveUpdate = LiveUpdateActivity(
        id = "live", sourcePackage = "com.google.android.googlequicksearchbox", contentIntent = null,
        appLabel = "Google", appIcon = null, largeIcon = null,
        title = "IND 245/3 (38.2)", text = "AUS 238 · India need 12 from 70 balls", subText = "2nd ODI · Live",
        actions = emptyList(), notificationKey = "live",
    )

    val charging = ChargingActivity(level = 76, charging = true, plugLabel = "Charging", temperatureC = 31.5f, voltageMv = 4210, chargeTimeRemainingMs = 42 * 60_000L)

    val flashlight = FlashlightActivity(strength = 3, maxStrength = 5)

    val notification = NotificationItem(
        key = "msg", packageName = "com.whatsapp", appLabel = "WhatsApp", appIcon = null,
        title = "Aisha", text = "Are we still on for dinner tonight? I booked the place near the lake.",
        conversationTitle = "Weekend plans", largeIcon = null, bigPicture = null,
        actions = listOf(
            NotifAction("Reply", null, remoteInputs = arrayOf(android.app.RemoteInput.Builder("reply").setLabel("Reply").build()), localId = "test_reply"),
            NotifAction("Mark as read", null, localId = "test_read"),
        ),
        contentIntent = null, autoCancel = true, postedAt = System.currentTimeMillis() - 60_000,
    )

    val allActivities: List<LiveActivity> = listOf(media, timer, call, recorder, navigation, progress, liveUpdate, charging, flashlight)

    val transients: List<Pair<String, TransientEvent>> = listOf(
        "charging_started" to TransientEvent.ChargingStarted(76, "Charging"),
        "charging_stopped" to TransientEvent.ChargingStopped(76),
        "fully_charged" to TransientEvent.FullyCharged(100),
        "low_battery" to TransientEvent.LowBattery(12),
        "sound_vibrate" to TransientEvent.SoundMode(android.media.AudioManager.RINGER_MODE_VIBRATE),
        "sound_silent" to TransientEvent.SoundMode(android.media.AudioManager.RINGER_MODE_SILENT),
        "headphones" to TransientEvent.AudioDevice("Galaxy Buds2 Pro", connected = true, isBluetooth = true),
        "flashlight_on" to TransientEvent.Flashlight(true),
        "volume" to TransientEvent.Volume(9, 15),
        "timer_finished" to TransientEvent.TimerFinished("Timer done"),
        "message" to TransientEvent.Message("Screenshots need the optional accessibility service"),
    )
}

/** One thing the island can be showing, with a name for the screenshot file. */
data class IslandState(
    val name: String,
    val focus: Focus,
    val expanded: Expanded? = null,
    val activities: Map<String, LiveActivity> = Samples.allActivities.associateBy { it.id },
    val notification: NotificationItem? = null,
)

/**
 * Plain-string names of every state. Parameterized tests list these (their parameter lists are
 * built outside the Robolectric sandbox, where Android classes can't be created) and look the
 * real state up inside the test.
 */
object StateNames {
    val activityIds = listOf("media", "timer", "call", "rec", "nav", "dl", "live", "charging", "flashlight")
    val transientNames = listOf(
        "charging_started", "charging_stopped", "fully_charged", "low_battery", "sound_vibrate", "sound_silent",
        "headphones", "flashlight_on", "volume", "timer_finished", "message",
    )
    val compact = listOf("idle") + activityIds.map { "compact_$it" } +
        listOf("compact_media_with_timer_bubble", "compact_notification") + transientNames.map { "event_$it" }
    val expanded = activityIds.map { "card_$it" } + listOf(
        "card_notification", "card_quick_panel", "card_volume", "card_brightness", "card_flashlight", "card_widget_none", "card_timer_tools",
    )
    val all = compact + expanded
}

object States {
    fun byName(name: String): IslandState = all.first { it.name == name }

    val compact: List<IslandState> = buildList {
        add(IslandState("idle", Focus.Idle))
        Samples.allActivities.forEach { a -> add(IslandState("compact_${a.id}", Focus.Activity(a, null))) }
        add(IslandState("compact_media_with_timer_bubble", Focus.Activity(Samples.media, Samples.timer)))
        add(IslandState("compact_notification", Focus.Notification(Samples.notification), notification = Samples.notification))
        Samples.transients.forEach { (n, e) -> add(IslandState("event_$n", Focus.Transient(e))) }
    }

    val expanded: List<IslandState> = buildList {
        Samples.allActivities.forEach { a -> add(IslandState("card_${a.id}", Focus.Activity(a, null), Expanded.Activity(a.id))) }
        add(IslandState("card_notification", Focus.Notification(Samples.notification), Expanded.Notification(Samples.notification.key), notification = Samples.notification))
        add(IslandState("card_quick_panel", Focus.Idle, Expanded.QuickPanel))
        add(IslandState("card_volume", Focus.Idle, Expanded.Volume))
        add(IslandState("card_brightness", Focus.Idle, Expanded.Brightness))
        add(IslandState("card_flashlight", Focus.Idle, Expanded.Flashlight))
        add(IslandState("card_widget_none", Focus.Idle, Expanded.Widget))
        add(IslandState("card_timer_tools", Focus.Idle, Expanded.Timer))
    }

    val all = compact + expanded
}

/** Settings variants used for the "does anything crash at the extremes?" sweep. */
object SettingsVariants {
    private val base = IslandSettings()

    val smallest = base.copy(
        collapsedWidthDp = 30f, collapsedHeightDp = 18f, compactActivityWidthDp = 100f, expandedWidthDp = 240f,
        cornerRadiusDp = 0f, expandedCornerRadiusDp = 0f, offsetXDp = -300f, offsetYDp = -60f,
        opacity = 0.2f, animationSpeed = 0.25f, borderEnabled = true, borderWidthDp = 0f,
    )

    val largest = base.copy(
        collapsedWidthDp = 300f, collapsedHeightDp = 80f, compactActivityWidthDp = 400f, expandedWidthDp = 600f,
        cornerRadiusDp = 60f, expandedCornerRadiusDp = 60f, offsetXDp = 300f, offsetYDp = 300f,
        opacity = 1f, animationSpeed = 3f, borderEnabled = true, borderWidthDp = 8f,
    )

    /** Values nothing in the UI allows, as an imported backup might contain. Must be clamped, not crash. */
    val absurd = base.copy(
        collapsedWidthDp = -50f, collapsedHeightDp = -10f, compactActivityWidthDp = 0f, expandedWidthDp = 99_999f,
        cornerRadiusDp = -5f, expandedCornerRadiusDp = 500f, offsetXDp = -10_000f, offsetYDp = -500f,
        opacity = -1f, animationSpeed = 0f, borderEnabled = true, borderWidthDp = -3f,
        notificationPillSec = -4, autoCollapseSec = -1, eventDurationSec = -2f, timerPresetsMin = listOf(-5, 0),
    )

    val all: List<Pair<String, IslandSettings>> = buildList {
        add("default" to base)
        add("smallest" to smallest)
        add("largest" to largest)
        add("absurd" to absurd)
        IslandStyle.entries.forEach { st ->
            IslandTheme.entries.forEach { th -> add("${st.name.lowercase()}_${th.name.lowercase()}" to base.copy(style = st, theme = th, borderEnabled = st == IslandStyle.OUTLINE)) }
        }
        IdleMode.entries.forEach { m -> add("idle_${m.name.lowercase()}" to base.copy(idleMode = m)) }
    }
}
