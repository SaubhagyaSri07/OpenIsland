package app.openisland.core

import android.app.PendingIntent
import android.app.RemoteInput
import android.graphics.Bitmap
import app.openisland.settings.Integration

/** Something ongoing that the island can show persistently. */
sealed class LiveActivity {
    abstract val id: String
    abstract val integration: Integration
    abstract val sourcePackage: String?
    abstract val contentIntent: PendingIntent?
}

data class MediaActivity(
    override val id: String,
    override val sourcePackage: String,
    override val contentIntent: PendingIntent?,
    val appLabel: String,
    val title: String,
    val artist: String,
    val album: String,
    val art: Bitmap?,
    val artColor: Int?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val positionUpdatedAt: Long, // SystemClock.elapsedRealtime()
    val speed: Float,
    val durationMs: Long,
    val canSeek: Boolean,
    val canSkipNext: Boolean,
    val canSkipPrev: Boolean,
) : LiveActivity() {
    override val integration get() = Integration.MEDIA
}

/**
 * Anything that counts up or down: built-in timer & stopwatch, Clock-app timers,
 * workout rest timers, calls, recordings.
 */
data class ChronoActivity(
    override val id: String,
    override val integration: Integration,
    override val sourcePackage: String?,
    override val contentIntent: PendingIntent?,
    val appLabel: String,
    val title: String,
    val subtitle: String,
    /** Wall-clock time (System.currentTimeMillis) the count is anchored to: end time if counting down, start time if counting up. */
    val anchorWallMs: Long,
    val countDown: Boolean,
    /** When non-null the count is paused and shows this value. */
    val pausedValueMs: Long? = null,
    val totalMs: Long = 0,
    val icon: Bitmap? = null,
    val actions: List<NotifAction> = emptyList(),
    val internal: Boolean = false,
    val notificationKey: String? = null,
) : LiveActivity() {
    fun valueMs(now: Long = System.currentTimeMillis()): Long =
        pausedValueMs ?: if (countDown) (anchorWallMs - now).coerceAtLeast(0) else (now - anchorWallMs).coerceAtLeast(0)
}

data class NavigationActivity(
    override val id: String,
    override val sourcePackage: String,
    override val contentIntent: PendingIntent?,
    val distance: String,
    val instruction: String,
    val eta: String,
    val maneuverIcon: Bitmap?,
    val actions: List<NotifAction>,
    val notificationKey: String,
) : LiveActivity() {
    override val integration get() = Integration.NAVIGATION
}

data class ProgressActivity(
    override val id: String,
    override val sourcePackage: String,
    override val contentIntent: PendingIntent?,
    val appLabel: String,
    val appIcon: Bitmap?,
    val title: String,
    val text: String,
    val progress: Int,
    val max: Int,
    val indeterminate: Boolean,
    val notificationKey: String,
) : LiveActivity() {
    override val integration get() = Integration.PROGRESS
    val fraction: Float get() = if (max <= 0) 0f else (progress.toFloat() / max).coerceIn(0f, 1f)
}

data class LiveUpdateActivity(
    override val id: String,
    override val sourcePackage: String,
    override val contentIntent: PendingIntent?,
    val appLabel: String,
    val appIcon: Bitmap?,
    val largeIcon: Bitmap?,
    val title: String,
    val text: String,
    val subText: String,
    val actions: List<NotifAction>,
    val notificationKey: String,
) : LiveActivity() {
    override val integration get() = Integration.LIVE_UPDATES
}

data class ChargingActivity(
    val level: Int,
    val charging: Boolean,
    val plugLabel: String,
    val temperatureC: Float?,
    val voltageMv: Int?,
    val chargeTimeRemainingMs: Long?,
) : LiveActivity() {
    override val id get() = "charging"
    override val integration get() = Integration.CHARGING
    override val sourcePackage: String? get() = null
    override val contentIntent: PendingIntent? get() = null
}

data class FlashlightActivity(val strength: Int, val maxStrength: Int) : LiveActivity() {
    override val id get() = "flashlight"
    override val integration get() = Integration.FLASHLIGHT
    override val sourcePackage: String? get() = null
    override val contentIntent: PendingIntent? get() = null
}

data class NotifAction(
    val title: String,
    val intent: PendingIntent?,
    val remoteInputs: Array<RemoteInput>? = null,
    /** For locally handled actions (test notification, built-in timer). */
    val localId: String? = null,
) {
    val isReply: Boolean get() = !remoteInputs.isNullOrEmpty()
    override fun equals(other: Any?) = other is NotifAction && other.title == title && other.intent == intent && other.localId == localId
    override fun hashCode() = title.hashCode() * 31 + (intent?.hashCode() ?: 0) + (localId?.hashCode() ?: 0)
}

/** A regular incoming notification shown briefly in the island. */
data class NotificationItem(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val appIcon: Bitmap?,
    val title: String,
    val text: String,
    val conversationTitle: String?,
    val largeIcon: Bitmap?,
    val bigPicture: Bitmap?,
    val actions: List<NotifAction>,
    val contentIntent: PendingIntent?,
    val autoCancel: Boolean,
    val postedAt: Long,
    val isTest: Boolean = false,
)

/** Short-lived events that briefly take over the island. */
sealed class TransientEvent {
    data class ChargingStarted(val level: Int, val plugLabel: String) : TransientEvent()
    data class ChargingStopped(val level: Int) : TransientEvent()
    data class FullyCharged(val level: Int) : TransientEvent()
    data class LowBattery(val level: Int) : TransientEvent()
    data class SoundMode(val mode: Int) : TransientEvent() // AudioManager.RINGER_MODE_*
    data class AudioDevice(val name: String, val connected: Boolean, val isBluetooth: Boolean) : TransientEvent()
    data class Flashlight(val on: Boolean) : TransientEvent()
    data class Volume(val level: Int, val max: Int) : TransientEvent()
    data class TimerFinished(val label: String) : TransientEvent()
    data class Message(val text: String) : TransientEvent()
}

/** Which full-size card is open. */
sealed class Expanded {
    data class Activity(val id: String) : Expanded()
    data class Notification(val key: String) : Expanded()
    data object QuickPanel : Expanded()
    data object Volume : Expanded()
    data object Brightness : Expanded()
    data object Flashlight : Expanded()
    data object Widget : Expanded()
    data object Timer : Expanded()
}
