package app.openisland.core

import android.os.SystemClock
import app.openisland.settings.Integration
import app.openisland.settings.IslandSettings
import app.openisland.settings.NotificationMode
import app.openisland.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Single source of truth for everything the island displays.
 * Integrations push data in; the overlay UI observes it.
 */
object IslandStore {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _activities = MutableStateFlow<Map<String, LiveActivity>>(emptyMap())
    val activities: StateFlow<Map<String, LiveActivity>> = _activities.asStateFlow()

    private val _notification = MutableStateFlow<NotificationItem?>(null)
    /** Notification currently shown in the island (pill or card). */
    val notification: StateFlow<NotificationItem?> = _notification.asStateFlow()
    private val queue = ArrayDeque<NotificationItem>()
    private var notificationJob: Job? = null

    private val _transient = MutableStateFlow<TransientEvent?>(null)
    val transient: StateFlow<TransientEvent?> = _transient.asStateFlow()
    private var transientJob: Job? = null

    private val _expanded = MutableStateFlow<Expanded?>(null)
    val expanded: StateFlow<Expanded?> = _expanded.asStateFlow()
    private var collapseJob: Job? = null

    private val _hiddenUntil = MutableStateFlow(0L)
    val hiddenUntil: StateFlow<Long> = _hiddenUntil.asStateFlow()

    /** Activities the user swiped away; they come back when their content changes. */
    private val dismissed = mutableMapOf<String, Int>()

    private val _visualizer = MutableStateFlow(FloatArray(5))
    val visualizer: StateFlow<FloatArray> = _visualizer.asStateFlow()

    val foregroundPackage = MutableStateFlow<String?>(null)
    val statusBarVisible = MutableStateFlow(true)
    val landscape = MutableStateFlow(false)
    val accessibilityConnected = MutableStateFlow(false)
    val notificationListenerConnected = MutableStateFlow(false)
    val overlayAttached = MutableStateFlow(false)
    /** True while the keyguard (lock screen) is showing. */
    val locked = MutableStateFlow(false)
    /** True while the position-calibration screen is open: forces the island visible. */
    val calibrating = MutableStateFlow(false)
    private val _lastTouch = MutableStateFlow(SystemClock.elapsedRealtime())
    /** elapsedRealtime of the last touch on the island (burn-in protection resets on touch). */
    val lastTouch: StateFlow<Long> = _lastTouch.asStateFlow()

    private val settings: IslandSettings get() = SettingsRepository.current

    // ---------------- activities ----------------

    fun putActivity(activity: LiveActivity) {
        val dismissedHash = dismissed[activity.id]
        if (dismissedHash != null) {
            if (dismissedHash == contentHash(activity)) return
            dismissed.remove(activity.id)
        }
        if (activity.id !in _activities.value) EventLog.log("activity + ${activity.integration.name} ${activity.sourcePackage ?: ""}")
        _activities.update { it + (activity.id to activity) }
    }

    fun removeActivity(id: String) {
        dismissed.remove(id)
        _activities.value[id]?.let { EventLog.log("activity - ${it.integration.name} ${it.sourcePackage ?: ""}") }
        _activities.update { it - id }
        val e = _expanded.value
        if (e is Expanded.Activity && e.id == id) collapse()
    }

    fun removeActivitiesWhere(predicate: (LiveActivity) -> Boolean) {
        _activities.value.values.filter(predicate).forEach { removeActivity(it.id) }
    }

    fun dismissActivity(id: String) {
        val a = _activities.value[id] ?: return
        dismissed[id] = contentHash(a)
        _activities.update { it - id }
        collapse()
    }

    /** Media position ticks change constantly; only identity-relevant fields count for un-dismissing. */
    private fun contentHash(a: LiveActivity): Int = when (a) {
        is MediaActivity -> (a.title + a.artist + a.isPlaying).hashCode()
        is ChronoActivity -> (a.title + a.countDown + (a.pausedValueMs != null)).hashCode()
        is NavigationActivity -> a.instruction.hashCode()
        is ProgressActivity -> (a.title + (a.progress * 10 / a.max.coerceAtLeast(1))).hashCode()
        is LiveUpdateActivity -> (a.title + a.text).hashCode()
        is ChargingActivity -> a.charging.hashCode()
        is FlashlightActivity -> 1
    }

    /** Enabled activities sorted by the user's priority order. */
    fun sortedActivities(all: Map<String, LiveActivity>, s: IslandSettings): List<LiveActivity> {
        val order = s.integrationOrder
        return all.values
            .filter { s.isOn(it.integration) }
            .filter { it !is MediaActivity || it.sourcePackage !in s.ignoredMediaApps }
            .sortedWith(compareBy<LiveActivity> { order.indexOf(it.integration).let { i -> if (i < 0) 99 else i } }
                .thenByDescending { (it as? MediaActivity)?.isPlaying == true })
    }

    // ---------------- notifications ----------------

    fun pushNotification(item: NotificationItem) {
        val current = _notification.value
        if (current != null && current.key == item.key) {
            _notification.value = item
            scheduleNotificationExpiry(item)
            return
        }
        queue.removeAll { it.key == item.key }
        if (current == null) showNotification(item) else queue.addLast(item)
    }

    fun removeNotification(key: String) {
        queue.removeAll { it.key == key }
        if (_notification.value?.key == key) nextNotification()
    }

    private fun showNotification(item: NotificationItem) {
        EventLog.log("notification ${item.packageName}")
        _notification.value = item
        if (settings.notificationMode == NotificationMode.EXPANDED && _expanded.value == null) {
            _expanded.value = Expanded.Notification(item.key)
        }
        scheduleNotificationExpiry(item)
    }

    private fun scheduleNotificationExpiry(item: NotificationItem) {
        notificationJob?.cancel()
        val expandedNow = (_expanded.value as? Expanded.Notification)?.key == item.key
        val seconds = if (expandedNow) settings.notificationCardSec else settings.notificationPillSec
        notificationJob = scope.launch {
            delay(seconds * 1000L)
            // Don't yank a card out from under the user while they are reading / replying.
            while ((_expanded.value as? Expanded.Notification)?.key == item.key && interacting) delay(1000)
            nextNotification()
        }
    }

    fun nextNotification() {
        notificationJob?.cancel()
        val old = _notification.value
        if (old != null && (_expanded.value as? Expanded.Notification)?.key == old.key) _expanded.value = null
        val next = queue.removeFirstOrNull()
        _notification.value = null
        if (next != null) showNotification(next)
    }

    fun clearNotifications() {
        queue.clear()
        nextNotification()
    }

    /** Set while the user is typing a reply or dragging a slider, to suspend auto-collapse. */
    @Volatile var interacting: Boolean = false
        set(value) {
            field = value
            if (!value) scheduleAutoCollapse()
        }

    // ---------------- transient events ----------------

    fun showTransient(event: TransientEvent, durationMs: Long = (settings.eventDurationSec * 1000).toLong()) {
        transientJob?.cancel()
        EventLog.log("event ${event::class.java.simpleName}")
        _transient.value = event
        transientJob = scope.launch {
            delay(durationMs)
            if (_transient.value == event) _transient.value = null
        }
    }

    fun clearTransient() {
        transientJob?.cancel()
        _transient.value = null
    }

    // ---------------- expansion ----------------

    fun expand(target: Expanded) {
        _expanded.value = target
        if (target is Expanded.Notification) _notification.value?.let { scheduleNotificationExpiry(it) }
        scheduleAutoCollapse()
    }

    fun collapse() {
        collapseJob?.cancel()
        interacting = false
        val e = _expanded.value
        _expanded.value = null
        if (e is Expanded.Notification) _notification.value?.let { scheduleNotificationExpiry(it) }
    }

    fun toggle(target: Expanded) {
        if (_expanded.value == target) collapse() else expand(target)
    }

    /** Restart the inactivity timer (call on any touch inside an expanded card). */
    fun touch() {
        _lastTouch.value = SystemClock.elapsedRealtime()
        scheduleAutoCollapse()
    }

    private fun scheduleAutoCollapse() {
        collapseJob?.cancel()
        val secs = settings.autoCollapseSec
        if (secs <= 0 || _expanded.value == null) return
        collapseJob = scope.launch {
            delay(secs * 1000L)
            while (interacting) delay(1000)
            if (_expanded.value !is Expanded.Notification) _expanded.value = null
        }
    }

    // ---------------- hiding ----------------

    fun hideFor(seconds: Int) {
        collapse()
        _hiddenUntil.value = SystemClock.elapsedRealtime() + seconds * 1000L
        scope.launch {
            delay(seconds * 1000L + 50)
            if (SystemClock.elapsedRealtime() >= _hiddenUntil.value) _hiddenUntil.value = 0L
        }
    }

    fun unhide() {
        _hiddenUntil.value = 0L
    }

    // ---------------- phone's own pop-ups ----------------

    private val _stepAsideUntil = MutableStateFlow(0L)
    /** elapsedRealtime until which the island stays out of the way of a system heads-up pop-up. */
    val stepAsideUntil: StateFlow<Long> = _stepAsideUntil.asStateFlow()
    private var stepAsideJob: Job? = null

    /** Hide briefly while the phone shows its own pop-up. Never yanks away a card the user has open. */
    fun stepAside(durationMs: Long) {
        if (_expanded.value != null) return
        val until = SystemClock.elapsedRealtime() + durationMs
        if (until <= _stepAsideUntil.value) return
        _stepAsideUntil.value = until
        stepAsideJob?.cancel()
        stepAsideJob = scope.launch {
            delay(durationMs)
            _stepAsideUntil.value = 0L
        }
    }

    private val _popupApps = MutableStateFlow<Set<String>>(emptySet())
    /** Apps seen sending notifications the phone shows as pop-ups (offered as "turn off pop-ups" links). */
    val popupApps: StateFlow<Set<String>> = _popupApps.asStateFlow()

    fun notePopupApp(pkg: String) {
        if (pkg !in _popupApps.value) _popupApps.update { it + pkg }
    }

    // ---------------- visualiser ----------------

    fun setVisualizer(levels: FloatArray) {
        _visualizer.value = levels
    }

    fun isEnabled(i: Integration) = settings.isOn(i)
}
