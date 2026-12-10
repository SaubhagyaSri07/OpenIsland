package app.openisland.settings

/** Visual theme of the island. DYNAMIC uses Material You wallpaper colours on Android 12+. */
enum class IslandTheme(val label: String) {
    DARK("Dark"), AMOLED("Pure black"), LIGHT("Light"), DYNAMIC("Material You"), CUSTOM("Custom colours")
}

/** Shape / decoration style. */
enum class IslandStyle(val label: String) {
    PILL("Pill"),
    ROUNDED("Rounded rectangle"),
    NOTCH("Notch (attached to top edge)"),
    FLOATING("Floating with shadow"),
    OUTLINE("Outlined")
}

/** Theme of the settings app itself. */
enum class AppThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class BurnInLevel(val label: String, val description: String) {
    SUBTLE("Subtle", "Minimal dimming of persistent content."),
    BALANCED("Balanced", "Gradual dimming of content and decorative effects."),
    ENHANCED("Enhanced", "Earlier and more noticeable dimming.")
}

enum class IslandAlignment(val label: String) { LEFT("Left"), CENTER("Centre"), RIGHT("Right") }

/** What the island shows when nothing is happening. */
enum class IdleMode(val label: String) {
    PILL("Small pill"), HIDDEN("Hidden"), CLOCK("Clock"), BATTERY("Battery"), CLOCK_BATTERY("Clock + battery")
}

/** What the island does when the phone shows its own heads-up pop-up for the same notification. */
enum class SystemPopupMode(val label: String, val description: String) {
    STEP_ASIDE("Make room for the phone's pop-up", "The island hides while the phone's own pop-up is on screen, so they never overlap"),
    ISLAND_ONLY("Show in the island only", "Turn off the phone's pop-ups for those apps (below) so messages appear only in the island"),
    BOTH("Show both", "The island and the phone's pop-up both appear (they may overlap)")
}

enum class NotificationMode(val label: String) { COMPACT("Small pill"), EXPANDED("Full card") }

enum class AppFilterMode(val label: String) { ALL_EXCEPT("All apps except selected"), ONLY_SELECTED("Only selected apps") }

/** Music visualiser in the island: an animation only, never live audio (no microphone access). */
enum class VisualizerMode(val label: String) {
    OFF("Off"), ANIMATED("On")
}

enum class HapticPattern(val label: String) {
    OFF("Off"), TICK("Tick"), CLICK("Click"), HEAVY("Heavy click"), DOUBLE("Double"), LONG("Long buzz")
}

enum class Gesture(val label: String) {
    TAP("Single tap"), DOUBLE_TAP("Double tap"), LONG_PRESS("Long press"),
    SWIPE_DOWN("Swipe down"), SWIPE_UP("Swipe up"), SWIPE_LEFT("Swipe left"), SWIPE_RIGHT("Swipe right")
}

enum class GestureAction(val label: String, val needsAccessibility: Boolean = false) {
    NONE("Do nothing"),
    TOGGLE_EXPAND("Expand / collapse"),
    OPEN_SOURCE_APP("Open the app behind the activity"),
    QUICK_PANEL("Show shortcuts"),
    PLAY_PAUSE("Play / pause media"),
    NEXT_TRACK("Next track"),
    PREVIOUS_TRACK("Previous track"),
    TOGGLE_FLASHLIGHT("Toggle flashlight"),
    FLASHLIGHT_CARD("Flashlight card"),
    VOLUME_CARD("Volume card"),
    BRIGHTNESS_CARD("Brightness card"),
    CYCLE_SOUND_MODE("Cycle Sound / Vibrate / Silent"),
    WIDGET_CARD("Show widget"),
    TIMER_CARD("Timer & stopwatch card"),
    LAUNCH_APP("Launch an app"),
    ASSISTANT("Launch assistant"),
    SCREENSHOT("Take screenshot", needsAccessibility = true),
    LOCK_SCREEN("Lock screen", needsAccessibility = true),
    NOTIFICATION_SHADE("Open notification shade", needsAccessibility = true),
    QUICK_SETTINGS("Open quick settings", needsAccessibility = true),
    RECENTS("Recent apps", needsAccessibility = true),
    HIDE_TEMPORARILY("Hide island for a while"),
    DISMISS("Dismiss current activity")
}

/** Live-activity integrations. Order in [IslandSettings.integrationOrder] decides priority. */
enum class Integration(val label: String, val description: String) {
    MEDIA("Media player", "Music, podcasts and audiobooks with controls, artwork and progress"),
    NAVIGATION("Navigation", "Turn-by-turn updates from Google Maps and other navigation apps"),
    CALL("Calls", "Ongoing call indicator with duration"),
    TIMER("Timers", "Built-in timer plus countdowns from Clock, workout apps and others"),
    STOPWATCH("Stopwatch", "Built-in stopwatch plus stopwatches from other apps"),
    RECORDER("Voice recording", "Recording indicator from recorder apps"),
    PROGRESS("Progress", "Downloads, installs, uploads, copying"),
    LIVE_UPDATES("Live updates", "Sports scores, deliveries, rides — ongoing updates from apps you pick"),
    CHARGING("Charging", "Charging animation, level and status"),
    FLASHLIGHT("Flashlight", "Indicator while the torch is on"),
    AUDIO_DEVICE("Audio devices", "Headphones and speakers connecting"),
    SOUND_MODE("Sound mode", "Ring / Vibrate / Silent changes"),
    LOW_BATTERY("Battery alerts", "Low battery and fully charged alerts")
}

data class GestureBinding(val action: GestureAction, val appPackage: String? = null)

data class IslandSettings(
    // Master
    val enabled: Boolean = true,
    val onboardingDone: Boolean = false,
    /** The person chose to run without the accessibility service (no taps on the island). */
    val a11yTipDismissed: Boolean = false,

    // Appearance
    val theme: IslandTheme = IslandTheme.DARK,
    val style: IslandStyle = IslandStyle.PILL,
    val backgroundColor: Int = 0xFF000000.toInt(),
    val accentColor: Int = 0xFF8AA4FF.toInt(),
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val opacity: Float = 1f,
    val borderEnabled: Boolean = false,
    val borderWidthDp: Float = 1.5f,
    val borderColor: Int = 0x66FFFFFF,
    val useArtworkColors: Boolean = true,

    // Geometry
    val collapsedWidthDp: Float = 120f,
    val collapsedHeightDp: Float = 34f,
    val compactActivityWidthDp: Float = 200f,
    val expandedWidthDp: Float = 360f,
    val cornerRadiusDp: Float = 40f,
    val expandedCornerRadiusDp: Float = 34f,
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,
    val alignment: IslandAlignment = IslandAlignment.CENTER,
    val autoAlignCutout: Boolean = true,

    // Motion
    val animationSpeed: Float = 1f,
    val bouncyAnimations: Boolean = true,

    // Behaviour
    val idleMode: IdleMode = IdleMode.PILL,
    val hideInLandscape: Boolean = true,
    val hideInFullscreen: Boolean = false,
    val hiddenApps: Set<String> = emptySet(),
    val hideDurationSec: Int = 30,
    val collapseOnOutsideTouch: Boolean = true,
    val autoCollapseSec: Int = 3,

    // Haptics
    val haptics: HapticPattern = HapticPattern.TICK,

    // Gestures
    val gestures: Map<Gesture, GestureBinding> = defaultGestures(),

    // Notifications
    val notificationsEnabled: Boolean = true,
    val notificationMode: NotificationMode = NotificationMode.COMPACT,
    val notificationPillSec: Int = 4,
    val notificationCardSec: Int = 7,
    val filterSilent: Boolean = true,
    val filterOngoing: Boolean = true,
    val notificationAppMode: AppFilterMode = AppFilterMode.ALL_EXCEPT,
    val notificationApps: Set<String> = emptySet(),
    val showNotificationContent: Boolean = true,
    val showNotificationActions: Boolean = true,
    val popupMode: SystemPopupMode = SystemPopupMode.STEP_ASIDE,
    val popupDurationSec: Int = 5,

    // Integrations
    val integrationEnabled: Map<Integration, Boolean> = Integration.entries.associateWith { true },
    val integrationOrder: List<Integration> = Integration.entries.toList(),
    val eventDurationSec: Float = 2.5f,
    val chargingAnimationSec: Float = 3f,
    val showWhileCharging: Boolean = false,
    val lowBatteryThreshold: Int = 15,
    val liveUpdateApps: Set<String> = DEFAULT_LIVE_APPS,
    val ignoredMediaApps: Set<String> = emptySet(),
    val visualizer: VisualizerMode = VisualizerMode.ANIMATED,
    val volumeHud: Boolean = false,

    // App
    val appTheme: AppThemeMode = AppThemeMode.SYSTEM,
    val pureBlack: Boolean = false,

    // Lock screen, media pill, burn-in
    val showOnLockScreen: Boolean = false,
    /** Seconds a paused media pill stays visible; -1 = until the app ends its session. */
    val mediaCollapseDelaySec: Int = 30,
    val burnInProtection: Boolean = true,
    val burnInLevel: BurnInLevel = BurnInLevel.BALANCED,

    // Shortcuts page: built-in tile ids, or "app:<package>" for apps.
    val shortcutTiles: List<String> = DEFAULT_SHORTCUTS,

    // Tools
    val timerPresetsMin: List<Int> = listOf(1, 5, 10, 25),
    val flashlightStrength: Int = -1,
    val widgetId: Int = -1,
) {
    fun isOn(i: Integration) = integrationEnabled[i] ?: true

    /**
     * Clamps every number into a range the UI can draw. Settings come from sliders, but also from
     * imported backups and older versions, so nothing may be trusted to be in range.
     */
    fun sanitized(): IslandSettings = copy(
        opacity = opacity.coerceIn(0.2f, 1f),
        borderWidthDp = borderWidthDp.coerceIn(0f, 8f),
        collapsedWidthDp = collapsedWidthDp.coerceIn(30f, 300f),
        collapsedHeightDp = collapsedHeightDp.coerceIn(18f, 80f),
        compactActivityWidthDp = compactActivityWidthDp.coerceIn(100f, 400f),
        expandedWidthDp = expandedWidthDp.coerceIn(240f, 600f),
        cornerRadiusDp = cornerRadiusDp.coerceIn(0f, 60f),
        expandedCornerRadiusDp = expandedCornerRadiusDp.coerceIn(0f, 60f),
        offsetXDp = offsetXDp.coerceIn(-300f, 300f),
        offsetYDp = offsetYDp.coerceIn(-60f, 300f),
        animationSpeed = animationSpeed.coerceIn(0.25f, 3f),
        hideDurationSec = hideDurationSec.coerceIn(1, 3600),
        autoCollapseSec = autoCollapseSec.coerceIn(0, 300),
        notificationPillSec = notificationPillSec.coerceIn(1, 60),
        notificationCardSec = notificationCardSec.coerceIn(1, 120),
        eventDurationSec = eventDurationSec.coerceIn(0.5f, 30f),
        chargingAnimationSec = chargingAnimationSec.coerceIn(0.5f, 30f),
        lowBatteryThreshold = lowBatteryThreshold.coerceIn(1, 99),
        mediaCollapseDelaySec = if (mediaCollapseDelaySec < 0) -1 else mediaCollapseDelaySec.coerceIn(1, 3600),
        timerPresetsMin = timerPresetsMin.filter { it in 1..600 }.ifEmpty { listOf(1, 5, 10, 25) },
        popupDurationSec = popupDurationSec.coerceIn(2, 15),
        shortcutTiles = shortcutTiles.filter { it in BUILT_IN_SHORTCUTS || (it.startsWith("app:") && it.length > 4) }
            .distinct().take(MAX_SHORTCUTS),
    )
    fun gesture(g: Gesture) = gestures[g] ?: GestureBinding(GestureAction.NONE)

    companion object {
        const val MAX_SHORTCUTS = 16
        val BUILT_IN_SHORTCUTS = listOf(
            "torch", "sound", "volume", "brightness", "timer", "screenshot", "widget", "assistant",
            "lock", "shade", "recents", "hide",
        )
        val DEFAULT_SHORTCUTS = listOf("torch", "sound", "volume", "brightness", "timer", "screenshot", "widget", "assistant")

        val DEFAULT_LIVE_APPS = setOf(
            "com.google.android.apps.maps",
            "com.google.android.googlequicksearchbox", // Google app: live sports scores
            "com.google.android.apps.recorder",
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.gravl.app",
        )

        fun defaultGestures(): Map<Gesture, GestureBinding> = mapOf(
            Gesture.TAP to GestureBinding(GestureAction.TOGGLE_EXPAND),
            Gesture.DOUBLE_TAP to GestureBinding(GestureAction.NONE),
            Gesture.LONG_PRESS to GestureBinding(GestureAction.OPEN_SOURCE_APP),
            Gesture.SWIPE_DOWN to GestureBinding(GestureAction.QUICK_PANEL),
            Gesture.SWIPE_UP to GestureBinding(GestureAction.DISMISS),
            Gesture.SWIPE_LEFT to GestureBinding(GestureAction.NEXT_TRACK),
            Gesture.SWIPE_RIGHT to GestureBinding(GestureAction.PREVIOUS_TRACK),
        )
    }
}
