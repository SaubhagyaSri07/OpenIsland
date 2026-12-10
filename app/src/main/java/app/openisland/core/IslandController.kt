package app.openisland.core

import android.accessibilityservice.AccessibilityService
import android.app.RemoteInput
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import app.openisland.integrations.Flashlight
import app.openisland.integrations.SoundControls
import app.openisland.integrations.SystemMonitor
import app.openisland.integrations.Tools
import app.openisland.integrations.VisualizerManager
import app.openisland.island.IslandWindowHost
import app.openisland.service.IslandAccessibilityService
import app.openisland.service.IslandNotificationListener
import app.openisland.settings.Gesture
import app.openisland.settings.GestureAction
import app.openisland.settings.GestureBinding
import app.openisland.settings.HapticPattern
import app.openisland.settings.Integration
import app.openisland.settings.IslandSettings
import app.openisland.settings.SettingsRepository
import app.openisland.settings.VisualizerMode
import app.openisland.util.AppInfo
import app.openisland.util.Haptics
import app.openisland.util.PendingIntents
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** What the collapsed island is currently showing. */
sealed class Focus {
    data class Transient(val event: TransientEvent) : Focus()
    data class Notification(val item: NotificationItem) : Focus()
    data class Activity(val activity: LiveActivity, val secondary: LiveActivity?) : Focus()
    data object Idle : Focus()
}

/**
 * Orchestrates the overlay window, system monitors and every action the island can perform.
 */
object IslandController {
    lateinit var app: Context
        private set

    private var host: IslandWindowHost? = null
    private var monitor: SystemMonitor? = null
    private var visualizerJob: Job? = null

    val isAttached get() = host != null
    val hostIsAccessibility get() = host?.isAccessibilityOverlay == true

    /** Island position on screen (px) and window mode, for diagnostics and automated device tests. */
    fun islandOnScreen(): android.graphics.Rect? = host?.islandOnScreen()
    fun windowModeName(): String = host?.windowMode?.name ?: "none"
    fun windowSize(): String = host?.drawWindowSize() ?: "none"
    /** True when the island is actually drawn (window visible and the island has a size). */
    fun islandShown(): Boolean = host?.rootVisible == true && (host?.islandOnScreen()?.width() ?: 0) > 0

    fun init(context: Context) {
        app = context.applicationContext
    }

    // ---------------- window lifecycle ----------------

    /** Attach the island using [context]'s window manager. An accessibility overlay always wins. */
    fun attach(context: Context, windowType: Int): Boolean {
        val isA11y = windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        host?.let { existing ->
            if (existing.isAccessibilityOverlay == isA11y) return true
            if (existing.isAccessibilityOverlay && !isA11y) return false
        }
        detach()
        val newHost = IslandWindowHost(context, windowType)
        return try {
            newHost.attach()
            host = newHost
            monitor = SystemMonitor(app).also { it.start() }
            WidgetHostManager.start(app)
            observeVisualizer()
            EventLog.log("overlay attached (${if (isA11y) "accessibility" else "app overlay"})")
            true
        } catch (t: Throwable) {
            EventLog.log("overlay attach failed: ${t.javaClass.simpleName}")
            CrashLog.log(app, "attach failed", t)
            false
        }
    }

    fun detach() {
        if (host != null) EventLog.log("overlay detached")
        visualizerJob?.cancel()
        VisualizerManager.stop()
        monitor?.stop()
        monitor = null
        WidgetHostManager.stop()
        host?.detach()
        host = null
    }

    fun onConfigurationChanged(config: Configuration) {
        host?.updateOrientation(config)
    }

    fun setFocusable(value: Boolean) = host?.setFocusable(value)

    private fun observeVisualizer() {
        visualizerJob?.cancel()
        visualizerJob = IslandStore.scope.launch {
            combine(IslandStore.activities, SettingsRepository.settings, IslandStore.overlayAttached) { acts, s, attached ->
                val media = acts.values.filterIsInstance<MediaActivity>().firstOrNull()
                attached && s.visualizer == VisualizerMode.REAL && s.isOn(Integration.MEDIA) && media?.isPlaying == true
            }.distinctUntilChanged().collect { on ->
                if (on) VisualizerManager.start(app) else VisualizerManager.stop()
            }
        }
    }

    // ---------------- focus ----------------

    fun focus(
        s: IslandSettings = SettingsRepository.current,
        transient: TransientEvent? = IslandStore.transient.value,
        notification: NotificationItem? = IslandStore.notification.value,
        activities: Map<String, LiveActivity> = IslandStore.activities.value,
    ): Focus {
        if (transient != null) return Focus.Transient(transient)
        if (notification != null) return Focus.Notification(notification)
        val sorted = IslandStore.sortedActivities(activities, s)
        val first = sorted.firstOrNull() ?: return Focus.Idle
        return Focus.Activity(first, sorted.getOrNull(1))
    }

    // ---------------- gestures ----------------

    fun haptic() = Haptics.perform(app, SettingsRepository.current.haptics)

    /**
     * A swipe on the island. When the island is open only swipe up does something (closes it);
     * left/right there belong to the pages.
     */
    fun swipe(g: Gesture, source: String = "") {
        if (IslandStore.expanded.value != null) {
            if (g == Gesture.SWIPE_UP) {
                EventLog.log("gesture SWIPE_UP -> close$source")
                haptic()
                IslandStore.collapse()
            }
            return
        }
        val binding = SettingsRepository.current.gesture(g)
        EventLog.log("gesture ${g.name} -> ${binding.action.name}$source")
        if (binding.action == GestureAction.NONE) return
        haptic()
        perform(binding)
    }

    fun perform(binding: GestureBinding) {
        val f = focus()
        when (binding.action) {
            GestureAction.NONE -> Unit
            GestureAction.TOGGLE_EXPAND -> toggleExpand(f)
            GestureAction.OPEN_SOURCE_APP -> when (f) {
                is Focus.Notification -> openNotification(f.item)
                is Focus.Activity -> openActivity(f.activity)
                else -> IslandStore.toggle(Expanded.QuickPanel)
            }
            GestureAction.QUICK_PANEL -> IslandStore.toggle(Expanded.QuickPanel)
            GestureAction.PLAY_PAUSE -> media()?.playPause()
            GestureAction.NEXT_TRACK -> media()?.next()
            GestureAction.PREVIOUS_TRACK -> media()?.previous()
            GestureAction.TOGGLE_FLASHLIGHT -> if (!Flashlight.toggle(app)) message("No flashlight on this device")
            GestureAction.FLASHLIGHT_CARD -> IslandStore.toggle(Expanded.Flashlight)
            GestureAction.VOLUME_CARD -> IslandStore.toggle(Expanded.Volume)
            GestureAction.BRIGHTNESS_CARD -> IslandStore.toggle(Expanded.Brightness)
            GestureAction.CYCLE_SOUND_MODE -> cycleSoundMode()
            GestureAction.WIDGET_CARD -> {
                if (SettingsRepository.current.widgetId == -1) message("Choose a widget in OpenIsland settings first")
                else IslandStore.toggle(Expanded.Widget)
            }
            GestureAction.TIMER_CARD -> IslandStore.toggle(Expanded.Timer)
            GestureAction.LAUNCH_APP -> {
                val pkg = binding.appPackage
                if (pkg == null || !AppInfo.launch(app, pkg)) message("Pick an app for this gesture in settings")
            }
            GestureAction.ASSISTANT -> launchAssistant()
            GestureAction.SCREENSHOT -> screenshot()
            GestureAction.LOCK_SCREEN -> global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            GestureAction.NOTIFICATION_SHADE -> global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            GestureAction.QUICK_SETTINGS -> global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            GestureAction.RECENTS -> global(AccessibilityService.GLOBAL_ACTION_RECENTS)
            GestureAction.HIDE_TEMPORARILY -> IslandStore.hideFor(SettingsRepository.current.hideDurationSec)
            GestureAction.DISMISS -> when (f) {
                is Focus.Transient -> { IslandStore.clearTransient(); Tools.stopAlarm() }
                is Focus.Notification -> IslandStore.nextNotification()
                is Focus.Activity -> IslandStore.dismissActivity(f.activity.id)
                Focus.Idle -> IslandStore.collapse()
            }
        }
        if (binding.action == GestureAction.PLAY_PAUSE && media()?.current == null) message("Nothing is playing")
    }

    private fun toggleExpand(f: Focus) {
        if (IslandStore.expanded.value != null) {
            IslandStore.collapse()
            return
        }
        when (f) {
            is Focus.Transient -> {
                if (f.event is TransientEvent.TimerFinished) Tools.stopAlarm()
                IslandStore.clearTransient()
            }
            is Focus.Notification -> IslandStore.expand(Expanded.Notification(f.item.key))
            is Focus.Activity -> IslandStore.expand(Expanded.Activity(f.activity.id))
            Focus.Idle -> IslandStore.expand(Expanded.QuickPanel)
        }
    }

    fun media() = IslandNotificationListener.instance?.media

    // ---------------- actions ----------------

    fun openActivity(a: LiveActivity) {
        val pi = a.contentIntent
        IslandStore.collapse()
        when {
            pi != null -> PendingIntents.send(app, pi)
            a.sourcePackage != null -> AppInfo.launch(app, a.sourcePackage!!)
            a is ChronoActivity && a.internal -> IslandStore.expand(Expanded.Timer)
        }
    }

    fun openNotification(item: NotificationItem) {
        IslandStore.collapse()
        if (item.isTest) {
            IslandStore.removeNotification(item.key)
            return
        }
        val ok = item.contentIntent?.let { PendingIntents.send(app, it) } ?: AppInfo.launch(app, item.packageName)
        if (item.autoCancel) IslandNotificationListener.instance?.cancel(item.key)
        IslandStore.removeNotification(item.key)
        if (!ok) message("Couldn't open ${item.appLabel}")
    }

    fun dismissNotification(item: NotificationItem, clearFromShade: Boolean) {
        if (clearFromShade && !item.isTest) IslandNotificationListener.instance?.cancel(item.key)
        IslandStore.removeNotification(item.key)
    }

    fun runAction(action: NotifAction, notificationKey: String?) {
        action.localId?.let { id ->
            if (Tools.handleLocalAction(id)) return
            if (id == "test_read" && notificationKey != null) {
                IslandStore.removeNotification(notificationKey)
                return
            }
        }
        val pi = action.intent ?: return
        val ok = PendingIntents.send(app, pi)
        if (!ok) message("${action.title} didn't respond")
        if (notificationKey != null && IslandStore.notification.value?.key == notificationKey) IslandStore.nextNotification()
    }

    /** Inline reply through the notification's RemoteInput, exactly like the system shade does. */
    fun reply(action: NotifAction, notificationKey: String?, text: String): Boolean {
        setFocusable(false)
        if (action.localId == "test_reply") {
            message("Reply sent: $text")
            notificationKey?.let { IslandStore.removeNotification(it) }
            return true
        }
        val inputs = action.remoteInputs ?: return false
        val pi = action.intent ?: return false
        val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val results = Bundle()
        inputs.forEach { results.putCharSequence(it.resultKey, text) }
        RemoteInput.addResultsToIntent(inputs, intent, results)
        val ok = PendingIntents.send(app, pi, intent)
        if (ok) {
            Haptics.perform(app, SettingsRepository.current.haptics)
            notificationKey?.let { IslandStore.removeNotification(it) }
        } else message("Reply failed")
        return ok
    }

    private fun cycleSoundMode() {
        val (mode, ok) = SoundControls.cycleRingerMode(app)
        if (!ok) message("Allow Do Not Disturb access to switch to Silent")
        IslandStore.showTransient(TransientEvent.SoundMode(mode))
        if (mode == AudioManager.RINGER_MODE_VIBRATE) Haptics.perform(app, HapticPattern.DOUBLE)
    }

    private fun launchAssistant() {
        val intents = listOf(Intent(Intent.ACTION_VOICE_COMMAND), Intent(Intent.ACTION_ASSIST))
        for (i in intents) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { app.startActivity(i); true }.getOrDefault(false)) return
        }
        message("No assistant app found")
    }

    private fun screenshot() {
        val a11y = IslandAccessibilityService.instance
        if (a11y == null) {
            message("Screenshots need the optional accessibility service")
            return
        }
        IslandStore.collapse()
        IslandStore.scope.launch {
            host?.setVisible(false)
            delay(250)
            a11y.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            delay(900)
            host?.setVisible(true)
        }
    }

    private fun global(action: Int) {
        val a11y = IslandAccessibilityService.instance
        if (a11y == null) {
            message("This shortcut needs the optional accessibility service")
            return
        }
        IslandStore.collapse()
        a11y.performGlobalAction(action)
    }

    fun message(text: String) {
        if (isAttached) IslandStore.showTransient(TransientEvent.Message(text), 2500)
        else Toast.makeText(app, text, Toast.LENGTH_SHORT).show()
    }

    /** Preview a notification without needing any other app. */
    fun sendTestNotification() {
        val key = "test:" + System.currentTimeMillis()
        IslandStore.pushNotification(
            NotificationItem(
                key = key,
                packageName = app.packageName,
                appLabel = "OpenIsland",
                appIcon = AppInfo.icon(app, app.packageName),
                title = "Aisha",
                text = "Are we still on for dinner tonight? I booked the place near the lake 🍝",
                conversationTitle = "Weekend plans",
                largeIcon = null,
                bigPicture = null,
                actions = listOf(
                    NotifAction("Reply", null, remoteInputs = arrayOf(RemoteInput.Builder("reply").setLabel("Reply").build()), localId = "test_reply"),
                    NotifAction("Mark as read", null, localId = "test_read"),
                ),
                contentIntent = null,
                autoCancel = true,
                postedAt = System.currentTimeMillis(),
                isTest = true,
            )
        )
    }
}

/** Hosts one Android home-screen widget that can be shown inside the island. */
object WidgetHostManager {
    const val HOST_ID = 0x0151
    private var host: AppWidgetHost? = null

    fun host(context: Context): AppWidgetHost =
        host ?: AppWidgetHost(context.applicationContext, HOST_ID).also { host = it }

    fun start(context: Context) {
        runCatching { host(context).startListening() }
    }

    fun stop() {
        runCatching { host?.stopListening() }
    }

    fun createView(context: Context, id: Int): AppWidgetHostView? {
        val info = AppWidgetManager.getInstance(context).getAppWidgetInfo(id) ?: return null
        return runCatching { host(context).createView(context, id, info) }.getOrNull()
    }

    fun release(context: Context, id: Int) {
        if (id != -1) runCatching { host(context).deleteAppWidgetId(id) }
    }
}

object CrashLog {
    private const val FILE = "crash_log.txt"

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            log(context, "Uncaught on ${thread.name}", error)
            previous?.uncaughtException(thread, error)
        }
    }

    fun log(context: Context, title: String, t: Throwable) {
        runCatching {
            val f = java.io.File(context.filesDir, FILE)
            if (f.length() > 200_000) f.writeText("")
            f.appendText("=== ${java.util.Date()} — $title\n${android.util.Log.getStackTraceString(t)}\n")
        }
    }

    fun read(context: Context): String = runCatching { java.io.File(context.filesDir, FILE).readText() }.getOrDefault("")
    fun clear(context: Context) { runCatching { java.io.File(context.filesDir, FILE).delete() } }
}
