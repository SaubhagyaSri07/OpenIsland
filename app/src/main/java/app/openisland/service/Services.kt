package app.openisland.service

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.openisland.R
import app.openisland.core.CrashLog
import app.openisland.core.EventLog
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.integrations.MediaSessionTracker
import app.openisland.integrations.NotificationParser
import app.openisland.settings.SettingsRepository
import app.openisland.ui.MainActivity
import app.openisland.util.Permissions
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Decides which host should run the island and starts / stops services accordingly. */
object IslandServices {
    const val CHANNEL_SERVICE = "island_service"
    const val CHANNEL_TIMER = "timer_alerts"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SERVICE, context.getString(R.string.channel_service), NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
                description = "Keeps the island running. You can hide this notification in system settings."
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TIMER, context.getString(R.string.channel_timer), NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun sync(context: Context) {
        val s = SettingsRepository.current
        val a11y = IslandAccessibilityService.instance
        when {
            !s.enabled -> {
                stopOverlayService(context)
                if (IslandController.isAttached) IslandController.detach()
            }
            a11y != null -> {
                stopOverlayService(context)
                IslandController.attach(a11y, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            }
            Permissions.canDrawOverlays(context) -> startOverlayService(context)
            else -> {
                stopOverlayService(context)
                if (IslandController.isAttached) IslandController.detach()
            }
        }
    }

    private fun startOverlayService(context: Context) {
        runCatching { ContextCompat.startForegroundService(context, Intent(context, OverlayService::class.java)) }
            .onFailure { CrashLog.log(context, "startForegroundService", it) }
    }

    private fun stopOverlayService(context: Context) {
        if (OverlayService.running) context.stopService(Intent(context, OverlayService::class.java))
    }
}

/** Foreground service hosting the island as an application overlay. */
class OverlayService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    private var foreground = false

    override fun onCreate() {
        super.onCreate()
        running = true
        // Promise kept right away: if the app stops this service before onStartCommand runs (the
        // accessibility service connecting at the same moment does that), Android would otherwise
        // kill the app with ForegroundServiceDidNotStartInTimeException.
        goForeground()
    }

    private fun goForeground(): Boolean {
        if (foreground) return true
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        foreground = runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type) }
            .onFailure { CrashLog.log(this, "startForeground", it) }
            .isSuccess
        return foreground
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!goForeground()) { stopSelf(); return START_NOT_STICKY }

        if (IslandAccessibilityService.instance != null || !SettingsRepository.current.enabled || !Permissions.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!IslandController.attach(this, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)) {
            if (!IslandController.hostIsAccessibility) stopSelf()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        IslandController.onConfigurationChanged(newConfig)
    }

    override fun onDestroy() {
        running = false
        if (!IslandController.hostIsAccessibility) IslandController.detach()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val hide = PendingIntent.getBroadcast(
            this, 1, Intent(this, ServiceActionReceiver::class.java).setAction(ServiceActionReceiver.ACTION_HIDE),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getBroadcast(
            this, 2, Intent(this, ServiceActionReceiver::class.java).setAction(ServiceActionReceiver.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, IslandServices.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_island)
            .setContentTitle("Island is running")
            .setContentText("Tap to customise. Turn on the accessibility service to draw above the status bar.")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Hide for a while", hide)
            .addAction(0, "Turn off", stop)
            .build()
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        @Volatile var running = false
            private set
    }
}

/**
 * Notification listener: regular notifications, media sessions, navigation, timers, calls,
 * progress and live updates.
 */
class IslandNotificationListener : NotificationListenerService() {
    lateinit var media: MediaSessionTracker
        private set
    private lateinit var parser: NotificationParser
    private var settingsJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        parser = NotificationParser(this)
        media = MediaSessionTracker(this, ComponentName(this, IslandNotificationListener::class.java))
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        EventLog.log("notification listener connected")
        IslandStore.notificationListenerConnected.value = true
        media.start()
        rescan()
        settingsJob = IslandStore.scope.launch {
            SettingsRepository.settings
                .map { listOf(it.integrationEnabled, it.liveUpdateApps, it.ignoredMediaApps, it.mediaCollapseDelaySec) }
                .distinctUntilChanged()
                .drop(1)
                .collect { rescan(); media.publish() }
        }
    }

    override fun onListenerDisconnected() {
        settingsJob?.cancel()
        media.stop()
        EventLog.log("notification listener disconnected")
        instance = null
        IslandStore.notificationListenerConnected.value = false
        IslandStore.removeActivitiesWhere { it.id.startsWith("n:") }
        super.onListenerDisconnected()
        if (Build.VERSION.SDK_INT >= 24) {
            runCatching { NotificationListenerService.requestRebind(ComponentName(this, IslandNotificationListener::class.java)) }
        }
    }

    private fun rescan() {
        IslandStore.removeActivitiesWhere { it.id.startsWith("n:") }
        val ranking = runCatching { currentRanking }.getOrNull()
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        active.forEach { sbn ->
            runCatching { parser.handlePosted(sbn, ranking?.let { r -> Ranking().takeIf { r.getRanking(sbn.key, it) } }, initial = true) }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        val ranking = rankingMap?.let { map -> Ranking().takeIf { map.getRanking(sbn.key, it) } }
        runCatching { parser.handlePosted(sbn, ranking, initial = false) }
            .onFailure { CrashLog.log(this, "notification parse ${sbn.packageName}", it) }
        // Players often attach the cover to their notification a moment after the track changes.
        if (sbn.notification.extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION)) {
            runCatching { media.publish() }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        runCatching { parser.handleRemoved(sbn) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        onNotificationRemoved(sbn)
    }

    fun cancel(key: String) {
        runCatching { cancelNotification(key) }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: IslandNotificationListener? = null
            private set
    }
}

/**
 * Optional accessibility service. When enabled it hosts the island as an accessibility overlay
 * (above the status bar), enables screenshot / lock / shade shortcuts and per-app hiding.
 * It only listens for window-state changes to know the foreground app; it never reads screen content.
 */
class IslandAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        EventLog.log("accessibility service connected")
        IslandStore.accessibilityConnected.value = true
        IslandServices.sync(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        // Ignore transient system windows (shade, volume panel, keyboards) so hide-in-app stays stable.
        if (pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("keyboard")) return
        IslandStore.foregroundPackage.value = pkg
    }

    override fun onInterrupt() = Unit

    /**
     * Switches this service off (Android only allows the user to switch it back on, in system settings).
     * Offered because some banking apps refuse to run while a non-Play-Store accessibility service is on.
     */
    fun turnOff() {
        EventLog.log("accessibility service turned off by user")
        disableSelf()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        IslandController.onConfigurationChanged(newConfig)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        tearDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        tearDown()
        super.onDestroy()
    }

    private fun tearDown() {
        if (instance !== this) return
        EventLog.log("accessibility service disconnected")
        instance = null
        IslandStore.accessibilityConnected.value = false
        IslandStore.foregroundPackage.value = null
        if (IslandController.hostIsAccessibility) IslandController.detach()
        IslandServices.sync(applicationContext)
    }

    companion object {
        @Volatile var instance: IslandAccessibilityService? = null
            private set
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SettingsRepository.init(context)
        if (SettingsRepository.current.enabled) IslandServices.sync(context)
    }
}

class ServiceActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_HIDE -> IslandStore.hideFor(SettingsRepository.current.hideDurationSec.coerceAtLeast(30))
            ACTION_STOP -> {
                SettingsRepository.update { it.copy(enabled = false) }
                IslandServices.sync(context)
            }
        }
    }

    companion object {
        const val ACTION_HIDE = "app.openisland.HIDE"
        const val ACTION_STOP = "app.openisland.STOP"
    }
}
