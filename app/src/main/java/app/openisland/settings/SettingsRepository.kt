package app.openisland.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores all settings as a single JSON document in SharedPreferences.
 * Exposes a [StateFlow] so the overlay reacts instantly to changes made in the app.
 * The same JSON is used for backup / restore.
 */
object SettingsRepository {
    private const val PREFS = "openisland_settings"
    private const val KEY = "settings_json"

    private lateinit var prefs: SharedPreferences
    private val _settings = MutableStateFlow(IslandSettings())
    val settings: StateFlow<IslandSettings> = _settings.asStateFlow()
    val current: IslandSettings get() = _settings.value

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _settings.value = (prefs.getString(KEY, null)?.let { runCatching { fromJson(it) }.getOrNull() } ?: IslandSettings()).sanitized()
    }

    fun update(transform: (IslandSettings) -> IslandSettings) {
        val next = transform(_settings.value).sanitized()
        _settings.value = next
        if (::prefs.isInitialized) prefs.edit().putString(KEY, toJson(next).toString()).apply()
    }

    fun reset() = update { IslandSettings(onboardingDone = it.onboardingDone) }

    fun exportJson(): String = toJson(current).toString(2)

    fun importJson(json: String): Boolean {
        val parsed = runCatching { fromJson(json) }.getOrNull() ?: return false
        update { parsed.copy(widgetId = it.widgetId) }
        return true
    }

    // ---------------- serialisation ----------------

    private fun toJson(s: IslandSettings): JSONObject = JSONObject().apply {
        put("version", 2)
        put("enabled", s.enabled)
        put("onboardingDone", s.onboardingDone)
        put("a11yTipDismissed", s.a11yTipDismissed)
        put("theme", s.theme.name)
        put("style", s.style.name)
        put("backgroundColor", s.backgroundColor)
        put("accentColor", s.accentColor)
        put("textColor", s.textColor)
        put("opacity", s.opacity.toDouble())
        put("borderEnabled", s.borderEnabled)
        put("borderWidthDp", s.borderWidthDp.toDouble())
        put("borderColor", s.borderColor)
        put("useArtworkColors", s.useArtworkColors)
        put("collapsedWidthDp", s.collapsedWidthDp.toDouble())
        put("collapsedHeightDp", s.collapsedHeightDp.toDouble())
        put("compactActivityWidthDp", s.compactActivityWidthDp.toDouble())
        put("expandedWidthDp", s.expandedWidthDp.toDouble())
        put("cornerRadiusDp", s.cornerRadiusDp.toDouble())
        put("expandedCornerRadiusDp", s.expandedCornerRadiusDp.toDouble())
        put("offsetXDp", s.offsetXDp.toDouble())
        put("offsetYDp", s.offsetYDp.toDouble())
        put("alignment", s.alignment.name)
        put("autoAlignCutout", s.autoAlignCutout)
        put("animationSpeed", s.animationSpeed.toDouble())
        put("bouncyAnimations", s.bouncyAnimations)
        put("idleMode", s.idleMode.name)
        put("hideInLandscape", s.hideInLandscape)
        put("hideInFullscreen", s.hideInFullscreen)
        put("hiddenApps", JSONArray(s.hiddenApps.toList()))
        put("hideDurationSec", s.hideDurationSec)
        put("collapseOnOutsideTouch", s.collapseOnOutsideTouch)
        put("autoCollapseSec", s.autoCollapseSec)
        put("haptics", s.haptics.name)
        put("gestures", JSONObject().apply {
            s.gestures.forEach { (g, b) ->
                put(g.name, JSONObject().put("action", b.action.name).put("app", b.appPackage ?: ""))
            }
        })
        put("notificationsEnabled", s.notificationsEnabled)
        put("notificationMode", s.notificationMode.name)
        put("notificationPillSec", s.notificationPillSec)
        put("notificationCardSec", s.notificationCardSec)
        put("filterSilent", s.filterSilent)
        put("filterOngoing", s.filterOngoing)
        put("notificationAppMode", s.notificationAppMode.name)
        put("notificationApps", JSONArray(s.notificationApps.toList()))
        put("showNotificationContent", s.showNotificationContent)
        put("showNotificationActions", s.showNotificationActions)
        put("popupMode", s.popupMode.name)
        put("popupDurationSec", s.popupDurationSec)
        put("shortcutTiles", JSONArray(s.shortcutTiles))
        put("integrationEnabled", JSONObject().apply { s.integrationEnabled.forEach { (k, v) -> put(k.name, v) } })
        put("integrationOrder", JSONArray(s.integrationOrder.map { it.name }))
        put("eventDurationSec", s.eventDurationSec.toDouble())
        put("chargingAnimationSec", s.chargingAnimationSec.toDouble())
        put("showWhileCharging", s.showWhileCharging)
        put("lowBatteryThreshold", s.lowBatteryThreshold)
        put("liveUpdateApps", JSONArray(s.liveUpdateApps.toList()))
        put("ignoredMediaApps", JSONArray(s.ignoredMediaApps.toList()))
        put("visualizer", s.visualizer.name)
        put("volumeHud", s.volumeHud)
        put("appTheme", s.appTheme.name)
        put("pureBlack", s.pureBlack)
        put("showOnLockScreen", s.showOnLockScreen)
        put("mediaCollapseDelaySec", s.mediaCollapseDelaySec)
        put("burnInProtection", s.burnInProtection)
        put("burnInLevel", s.burnInLevel.name)
        put("timerPresetsMin", JSONArray(s.timerPresetsMin))
        put("flashlightStrength", s.flashlightStrength)
        put("widgetId", s.widgetId)
    }

    private inline fun <reified E : Enum<E>> JSONObject.enumOr(key: String, def: E): E =
        optString(key, def.name).let { name -> enumValues<E>().firstOrNull { it.name == name } ?: def }

    private fun JSONObject.f(key: String, def: Float) = optDouble(key, def.toDouble()).toFloat()

    private fun JSONObject.strSet(key: String, def: Set<String>): Set<String> {
        val arr = optJSONArray(key) ?: return def
        return (0 until arr.length()).map { arr.getString(it) }.toSet()
    }

    /** Visible for tests: parses a settings document (unknown or missing keys fall back to defaults). */
    internal fun parse(text: String): IslandSettings = fromJson(text).sanitized()

    private fun fromJson(text: String): IslandSettings {
        val o = JSONObject(text)
        val d = IslandSettings()

        val gestures = d.gestures.toMutableMap()
        o.optJSONObject("gestures")?.let { g ->
            Gesture.entries.forEach { gesture ->
                g.optJSONObject(gesture.name)?.let { b ->
                    val action = GestureAction.entries.firstOrNull { it.name == b.optString("action") } ?: GestureAction.NONE
                    gestures[gesture] = GestureBinding(action, b.optString("app").ifBlank { null })
                }
            }
        }

        val enabled = d.integrationEnabled.toMutableMap()
        o.optJSONObject("integrationEnabled")?.let { e ->
            Integration.entries.forEach { if (e.has(it.name)) enabled[it] = e.getBoolean(it.name) }
        }

        val order = o.optJSONArray("integrationOrder")?.let { arr ->
            val parsed = (0 until arr.length()).mapNotNull { idx ->
                Integration.entries.firstOrNull { it.name == arr.getString(idx) }
            }
            // Append any integrations added in newer versions.
            parsed + Integration.entries.filter { it !in parsed }
        } ?: d.integrationOrder

        val presets = o.optJSONArray("timerPresetsMin")?.let { arr ->
            (0 until arr.length()).map { arr.getInt(it) }.filter { it > 0 }
        }?.takeIf { it.isNotEmpty() } ?: d.timerPresetsMin

        return IslandSettings(
            enabled = o.optBoolean("enabled", d.enabled),
            onboardingDone = o.optBoolean("onboardingDone", d.onboardingDone),
            a11yTipDismissed = o.optBoolean("a11yTipDismissed", d.a11yTipDismissed),
            theme = o.enumOr("theme", d.theme),
            style = o.enumOr("style", d.style),
            backgroundColor = o.optInt("backgroundColor", d.backgroundColor),
            accentColor = o.optInt("accentColor", d.accentColor),
            textColor = o.optInt("textColor", d.textColor),
            opacity = o.f("opacity", d.opacity).coerceIn(0.2f, 1f),
            borderEnabled = o.optBoolean("borderEnabled", d.borderEnabled),
            borderWidthDp = o.f("borderWidthDp", d.borderWidthDp),
            borderColor = o.optInt("borderColor", d.borderColor),
            useArtworkColors = o.optBoolean("useArtworkColors", d.useArtworkColors),
            collapsedWidthDp = o.f("collapsedWidthDp", d.collapsedWidthDp),
            collapsedHeightDp = o.f("collapsedHeightDp", d.collapsedHeightDp),
            compactActivityWidthDp = o.f("compactActivityWidthDp", d.compactActivityWidthDp),
            expandedWidthDp = o.f("expandedWidthDp", d.expandedWidthDp),
            cornerRadiusDp = o.f("cornerRadiusDp", d.cornerRadiusDp),
            expandedCornerRadiusDp = o.f("expandedCornerRadiusDp", d.expandedCornerRadiusDp),
            offsetXDp = o.f("offsetXDp", d.offsetXDp),
            offsetYDp = o.f("offsetYDp", d.offsetYDp),
            alignment = o.enumOr("alignment", d.alignment),
            autoAlignCutout = o.optBoolean("autoAlignCutout", d.autoAlignCutout),
            animationSpeed = o.f("animationSpeed", d.animationSpeed).coerceIn(0.25f, 3f),
            bouncyAnimations = o.optBoolean("bouncyAnimations", d.bouncyAnimations),
            idleMode = o.enumOr("idleMode", d.idleMode),
            hideInLandscape = o.optBoolean("hideInLandscape", d.hideInLandscape),
            hideInFullscreen = o.optBoolean("hideInFullscreen", d.hideInFullscreen),
            hiddenApps = o.strSet("hiddenApps", d.hiddenApps),
            hideDurationSec = o.optInt("hideDurationSec", d.hideDurationSec),
            collapseOnOutsideTouch = o.optBoolean("collapseOnOutsideTouch", d.collapseOnOutsideTouch),
            // Version 2 changed the default from 8 s to 3 s; move people still on the old default.
            autoCollapseSec = o.optInt("autoCollapseSec", d.autoCollapseSec)
                .let { if (o.optInt("version", 1) < 2 && it == 8) d.autoCollapseSec else it },
            haptics = o.enumOr("haptics", d.haptics),
            gestures = gestures,
            notificationsEnabled = o.optBoolean("notificationsEnabled", d.notificationsEnabled),
            notificationMode = o.enumOr("notificationMode", d.notificationMode),
            notificationPillSec = o.optInt("notificationPillSec", d.notificationPillSec),
            notificationCardSec = o.optInt("notificationCardSec", d.notificationCardSec),
            filterSilent = o.optBoolean("filterSilent", d.filterSilent),
            filterOngoing = o.optBoolean("filterOngoing", d.filterOngoing),
            notificationAppMode = o.enumOr("notificationAppMode", d.notificationAppMode),
            notificationApps = o.strSet("notificationApps", d.notificationApps),
            showNotificationContent = o.optBoolean("showNotificationContent", d.showNotificationContent),
            showNotificationActions = o.optBoolean("showNotificationActions", d.showNotificationActions),
            popupMode = o.enumOr("popupMode", d.popupMode),
            popupDurationSec = o.optInt("popupDurationSec", d.popupDurationSec),
            shortcutTiles = o.optJSONArray("shortcutTiles")?.let { arr -> (0 until arr.length()).map { arr.getString(it) } } ?: d.shortcutTiles,
            integrationEnabled = enabled,
            integrationOrder = order,
            eventDurationSec = o.f("eventDurationSec", d.eventDurationSec),
            chargingAnimationSec = o.f("chargingAnimationSec", d.chargingAnimationSec),
            showWhileCharging = o.optBoolean("showWhileCharging", d.showWhileCharging),
            lowBatteryThreshold = o.optInt("lowBatteryThreshold", d.lowBatteryThreshold),
            liveUpdateApps = o.strSet("liveUpdateApps", d.liveUpdateApps),
            ignoredMediaApps = o.strSet("ignoredMediaApps", d.ignoredMediaApps),
            visualizer = o.enumOr("visualizer", d.visualizer),
            volumeHud = o.optBoolean("volumeHud", d.volumeHud),
            appTheme = o.enumOr("appTheme", d.appTheme),
            pureBlack = o.optBoolean("pureBlack", d.pureBlack),
            showOnLockScreen = o.optBoolean("showOnLockScreen", d.showOnLockScreen),
            mediaCollapseDelaySec = o.optInt("mediaCollapseDelaySec", d.mediaCollapseDelaySec),
            burnInProtection = o.optBoolean("burnInProtection", d.burnInProtection),
            burnInLevel = o.enumOr("burnInLevel", d.burnInLevel),
            timerPresetsMin = presets,
            flashlightStrength = o.optInt("flashlightStrength", d.flashlightStrength),
            widgetId = o.optInt("widgetId", d.widgetId),
        )
    }
}
