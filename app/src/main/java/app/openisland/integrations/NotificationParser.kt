package app.openisland.integrations

import android.app.KeyguardManager
import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.openisland.core.ChronoActivity
import app.openisland.core.IslandStore
import app.openisland.core.LiveUpdateActivity
import app.openisland.core.NavigationActivity
import app.openisland.core.NotifAction
import app.openisland.core.NotificationItem
import app.openisland.core.ProgressActivity
import app.openisland.settings.AppFilterMode
import app.openisland.settings.Integration
import app.openisland.settings.SettingsRepository
import app.openisland.settings.SystemPopupMode
import app.openisland.core.EventLog
import app.openisland.util.AppInfo
import app.openisland.util.toBitmap

/**
 * Turns StatusBarNotifications into island content. Classification only uses public notification
 * fields (category, flags, extras) — no screen reading.
 */
class NotificationParser(private val context: Context) {

    /** Keys whose "alert once" notifications have already been shown. */
    private val alerted = LinkedHashSet<String>()

    fun activityId(sbn: StatusBarNotification) = "n:" + sbn.key

    /**
     * @param initial true when processing notifications that already existed when the listener connected;
     *                those only feed ongoing activities and never pop up as new notifications.
     */
    fun handlePosted(sbn: StatusBarNotification, ranking: NotificationListenerService.Ranking?, initial: Boolean) {
        val s = SettingsRepository.current
        val n = sbn.notification ?: return
        val pkg = sbn.packageName
        // Our own notifications are ignored, except the debug build's device-test channel.
        if (pkg == context.packageName && !(app.openisland.BuildConfig.DEBUG && n.channelId == TEST_CHANNEL)) return
        val extras = n.extras ?: Bundle()
        val ongoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0 || (n.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
        val id = activityId(sbn)

        // 1. Media is handled through MediaSession; skip its notification.
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION) || n.category == Notification.CATEGORY_TRANSPORT) return

        // 2. Navigation
        if (ongoing && (n.category == Notification.CATEGORY_NAVIGATION || pkg in NAV_PACKAGES)) {
            if (!s.isOn(Integration.NAVIGATION)) { IslandStore.removeActivity(id); return }
            val title = text(extras, Notification.EXTRA_TITLE)
            val body = text(extras, Notification.EXTRA_BIG_TEXT).ifBlank { text(extras, Notification.EXTRA_TEXT) }
            if (title.isBlank() && body.isBlank()) return
            IslandStore.putActivity(
                NavigationActivity(
                    id = id,
                    sourcePackage = pkg,
                    contentIntent = n.contentIntent,
                    distance = title,
                    instruction = body,
                    eta = text(extras, Notification.EXTRA_SUB_TEXT),
                    maneuverIcon = largeIcon(n),
                    actions = actions(n),
                    notificationKey = sbn.key,
                )
            )
            return
        }

        val showChrono = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val countDown = Build.VERSION.SDK_INT >= 24 && extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)

        // 3. Calls
        if (n.category == Notification.CATEGORY_CALL && ongoing) {
            if (!s.isOn(Integration.CALL)) { IslandStore.removeActivity(id); return }
            val title = text(extras, Notification.EXTRA_TITLE).ifBlank { "Call" }
            if (showChrono) {
                IslandStore.putActivity(
                    ChronoActivity(
                        id = id, integration = Integration.CALL, sourcePackage = pkg, contentIntent = n.contentIntent,
                        appLabel = AppInfo.label(context, pkg), title = title,
                        subtitle = text(extras, Notification.EXTRA_TEXT).ifBlank { "Ongoing call" },
                        anchorWallMs = n.`when`, countDown = false, icon = largeIcon(n) ?: AppInfo.icon(context, pkg),
                        actions = actions(n), notificationKey = sbn.key,
                    )
                )
            } else {
                IslandStore.putActivity(liveUpdate(sbn, n, extras, id))
            }
            return
        }

        // 4. Anything counting: timers, stopwatches, recorders, workout rest timers
        val isClock = pkg in CLOCK_PACKAGES
        val clockCountdown = isClock && ongoing && !showChrono && n.`when` > System.currentTimeMillis() + 1000 &&
            n.`when` < System.currentTimeMillis() + 24 * 3_600_000L
        if (ongoing && (showChrono || clockCountdown)) {
            val integration = when {
                pkg in RECORDER_PACKAGES -> Integration.RECORDER
                countDown || clockCountdown -> Integration.TIMER
                else -> Integration.STOPWATCH
            }
            if (!s.isOn(integration)) { IslandStore.removeActivity(id); return }
            val label = AppInfo.label(context, pkg)
            IslandStore.putActivity(
                ChronoActivity(
                    id = id, integration = integration, sourcePackage = pkg, contentIntent = n.contentIntent,
                    appLabel = label,
                    title = text(extras, Notification.EXTRA_TITLE).ifBlank { label },
                    subtitle = text(extras, Notification.EXTRA_TEXT),
                    anchorWallMs = n.`when`, countDown = countDown || clockCountdown,
                    icon = AppInfo.icon(context, pkg), actions = actions(n), notificationKey = sbn.key,
                )
            )
            return
        }

        // 5. Progress (downloads, installs, uploads, copying)
        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        if ((progressMax > 0 || indeterminate) && (ongoing || (n.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)) {
            if (!s.isOn(Integration.PROGRESS)) { IslandStore.removeActivity(id); return }
            val progress = extras.getInt(Notification.EXTRA_PROGRESS, 0)
            if (!indeterminate && progressMax > 0 && progress >= progressMax) {
                IslandStore.removeActivity(id)
                return
            }
            IslandStore.putActivity(
                ProgressActivity(
                    id = id, sourcePackage = pkg, contentIntent = n.contentIntent,
                    appLabel = AppInfo.label(context, pkg), appIcon = AppInfo.icon(context, pkg),
                    title = text(extras, Notification.EXTRA_TITLE).ifBlank { AppInfo.label(context, pkg) },
                    text = text(extras, Notification.EXTRA_TEXT),
                    progress = progress, max = progressMax, indeterminate = indeterminate, notificationKey = sbn.key,
                )
            )
            return
        }

        // 6. Live updates: Android 16 promoted ongoing notifications, or ongoing notifications from chosen apps
        val promoted = Build.VERSION.SDK_INT >= 36 && (n.flags and FLAG_PROMOTED_ONGOING) != 0
        if (ongoing && (promoted || pkg in s.liveUpdateApps)) {
            if (!s.isOn(Integration.LIVE_UPDATES)) { IslandStore.removeActivity(id); return }
            val update = liveUpdate(sbn, n, extras, id)
            if (update.title.isNotBlank() || update.text.isNotBlank()) IslandStore.putActivity(update)
            return
        }

        if (ongoing) return

        // 7. Regular notification pop-up
        if (initial) return
        if (!s.notificationsEnabled) return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val inList = pkg in s.notificationApps
        val allowed = when (s.notificationAppMode) {
            AppFilterMode.ALL_EXCEPT -> !inList
            AppFilterMode.ONLY_SELECTED -> inList
        }
        if (!allowed) return
        if (s.filterSilent && ranking != null) {
            if (ranking.importance < android.app.NotificationManager.IMPORTANCE_DEFAULT) return
            if (ranking.isAmbient) return
            if (!ranking.matchesInterruptionFilter()) return
        }
        val onlyOnce = (n.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0
        val isUpdate = sbn.key in alerted
        if (isUpdate && onlyOnce && IslandStore.notification.value?.key != sbn.key) return
        alerted.add(sbn.key)
        if (alerted.size > 300) alerted.remove(alerted.first())

        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val locked = keyguard.isKeyguardLocked
        if (locked && n.visibility == Notification.VISIBILITY_SECRET) return
        val hideContent = !s.showNotificationContent || (locked && n.visibility == Notification.VISIBILITY_PRIVATE)

        val item = buildItem(sbn, n, extras, hideContent)
        if (item.title.isBlank() && item.text.isBlank()) return

        // Will the phone show its own heads-up pop-up for this? (High importance, not filtered by
        // Do Not Disturb, phone unlocked, and not just a silent update.) If so, avoid the overlap.
        val popsUp = showsSystemPopup(ranking?.importance, ranking?.matchesInterruptionFilter() ?: true, locked, isUpdate && onlyOnce)
        if (popsUp) {
            IslandStore.notePopupApp(pkg)
            if (s.popupMode == SystemPopupMode.STEP_ASIDE) {
                EventLog.log("step aside for pop-up from $pkg")
                IslandStore.stepAside(s.popupDurationSec * 1000L)
                return
            }
        }
        IslandStore.pushNotification(item)
    }

    fun handleRemoved(sbn: StatusBarNotification) {
        IslandStore.removeActivity(activityId(sbn))
        IslandStore.removeNotification(sbn.key)
        alerted.remove(sbn.key)
    }

    private fun liveUpdate(sbn: StatusBarNotification, n: Notification, extras: Bundle, id: String): LiveUpdateActivity {
        val pkg = sbn.packageName
        return LiveUpdateActivity(
            id = id, sourcePackage = pkg, contentIntent = n.contentIntent,
            appLabel = AppInfo.label(context, pkg), appIcon = AppInfo.icon(context, pkg),
            largeIcon = largeIcon(n),
            title = text(extras, Notification.EXTRA_TITLE),
            text = text(extras, Notification.EXTRA_BIG_TEXT).ifBlank { text(extras, Notification.EXTRA_TEXT) },
            subText = text(extras, Notification.EXTRA_SUB_TEXT),
            actions = actions(n), notificationKey = sbn.key,
        )
    }

    private fun buildItem(sbn: StatusBarNotification, n: Notification, extras: Bundle, hideContent: Boolean): NotificationItem {
        val pkg = sbn.packageName
        var title = text(extras, Notification.EXTRA_TITLE)
        var body = text(extras, Notification.EXTRA_BIG_TEXT).ifBlank { text(extras, Notification.EXTRA_TEXT) }
        val conversation = text(extras, Notification.EXTRA_CONVERSATION_TITLE).ifBlank { null }

        // MessagingStyle: show the latest message and its sender (fixes group chats showing no sender).
        lastMessage(extras)?.let { (sender, msg) ->
            if (msg.isNotBlank()) body = msg
            if (!sender.isNullOrBlank()) title = sender
        }
        if (hideContent) {
            body = "New notification"
        }
        return NotificationItem(
            key = sbn.key,
            packageName = pkg,
            appLabel = AppInfo.label(context, pkg),
            appIcon = AppInfo.icon(context, pkg),
            title = if (hideContent) AppInfo.label(context, pkg) else title,
            text = body,
            conversationTitle = if (hideContent) null else conversation,
            largeIcon = if (hideContent) null else largeIcon(n),
            bigPicture = if (hideContent) null else bigPicture(extras),
            actions = if (hideContent || !SettingsRepository.current.showNotificationActions) emptyList() else actions(n),
            contentIntent = n.contentIntent,
            autoCancel = (n.flags and Notification.FLAG_AUTO_CANCEL) != 0,
            postedAt = sbn.postTime,
        )
    }

    private fun text(extras: Bundle, key: String): String = extras.getCharSequence(key)?.toString()?.trim() ?: ""

    @Suppress("DEPRECATION")
    private fun lastMessage(extras: Bundle): Pair<String?, String>? {
        val msgs: Array<Parcelable> = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
        val last = msgs.lastOrNull() as? Bundle ?: return null
        val text = last.getCharSequence("text")?.toString() ?: return null
        val sender = last.getCharSequence("sender")?.toString()
            ?: if (Build.VERSION.SDK_INT >= 28) {
                (last.getParcelable<Parcelable>("sender_person") as? android.app.Person)?.name?.toString()
            } else null
        return sender to text
    }

    private fun largeIcon(n: Notification): Bitmap? {
        val icon: Icon? = n.getLargeIcon()
        if (icon != null) return icon.toBitmap(context, 160)
        @Suppress("DEPRECATION")
        return n.extras?.getParcelable(Notification.EXTRA_LARGE_ICON) as? Bitmap
    }

    @Suppress("DEPRECATION")
    private fun bigPicture(extras: Bundle): Bitmap? {
        (extras.getParcelable<Parcelable>(Notification.EXTRA_PICTURE) as? Bitmap)?.let { return scale(it) }
        if (Build.VERSION.SDK_INT >= 31) {
            (extras.getParcelable<Parcelable>(Notification.EXTRA_PICTURE_ICON) as? Icon)?.let { return it.toBitmap(context, 480) }
        }
        return null
    }

    private fun scale(b: Bitmap): Bitmap {
        val max = 640
        if (b.width <= max) return b
        val h = (b.height * (max.toFloat() / b.width)).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(b, max, h, true)
    }

    private fun actions(n: Notification): List<NotifAction> =
        n.actions?.take(3)?.map { a ->
            NotifAction(
                title = a.title?.toString() ?: "",
                intent = a.actionIntent,
                remoteInputs = a.remoteInputs?.filter { it.allowFreeFormInput }?.toTypedArray()?.takeIf { it.isNotEmpty() },
            )
        }?.filter { it.title.isNotBlank() } ?: emptyList()

    companion object {
        /** Debug builds only: notifications on this channel are treated like another app's (device tests). */
        const val TEST_CHANNEL = "oitest_external"

        /**
         * Whether Android will show its own heads-up pop-up for a notification: high importance,
         * not suppressed by Do Not Disturb, phone unlocked, and not a quiet update of one already shown.
         */
        fun showsSystemPopup(importance: Int?, matchesInterruptionFilter: Boolean, locked: Boolean, quietUpdate: Boolean): Boolean =
            !locked && !quietUpdate && importance != null &&
                importance >= android.app.NotificationManager.IMPORTANCE_HIGH && matchesInterruptionFilter

        /** Notification.FLAG_PROMOTED_ONGOING (Android 16 Live Updates). */
        private const val FLAG_PROMOTED_ONGOING = 0x00040000

        val NAV_PACKAGES = setOf(
            "com.google.android.apps.maps",
            "com.waze",
            "com.here.app.maps",
            "net.osmand", "net.osmand.plus",
            "com.sygic.aura",
            "app.organicmaps",
            "com.mapmyindia.app.map", // Mappls
        )
        val CLOCK_PACKAGES = setOf(
            "com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage",
            "com.oneplus.deskclock", "com.coloros.alarmclock", "com.miui.clock", "com.huawei.deskclock",
        )
        val RECORDER_PACKAGES = setOf(
            "com.google.android.apps.recorder", "com.sec.android.app.voicenote", "com.android.soundrecorder",
            "com.coloros.soundrecorder", "com.miui.soundrecorder", "com.oneplus.soundrecorder",
            "com.motorola.audiorecorder", "com.nothing.soundrecorder",
        )
    }
}
