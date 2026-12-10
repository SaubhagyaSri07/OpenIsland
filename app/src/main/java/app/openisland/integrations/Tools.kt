package app.openisland.integrations

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import app.openisland.core.ChronoActivity
import app.openisland.core.IslandStore
import app.openisland.core.NotifAction
import app.openisland.core.TransientEvent
import app.openisland.settings.Integration
import app.openisland.util.Haptics
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Built-in timer and stopwatch. They live in the island process (kept alive by the overlay service)
 * and appear as live activities.
 */
object Tools {
    const val TIMER_ID = "builtin_timer"
    const val STOPWATCH_ID = "builtin_stopwatch"

    data class TimerState(val running: Boolean = false, val endWallMs: Long = 0, val remainingMs: Long = 0, val totalMs: Long = 0) {
        val active get() = running || remainingMs > 0
        fun remaining(now: Long = System.currentTimeMillis()) = if (running) (endWallMs - now).coerceAtLeast(0) else remainingMs
    }

    data class StopwatchState(val running: Boolean = false, val startWallMs: Long = 0, val accumulatedMs: Long = 0, val laps: List<Long> = emptyList()) {
        val active get() = running || accumulatedMs > 0
        fun elapsed(now: Long = System.currentTimeMillis()) = accumulatedMs + if (running) now - startWallMs else 0
    }

    private val _timer = MutableStateFlow(TimerState())
    val timer = _timer.asStateFlow()
    private val _stopwatch = MutableStateFlow(StopwatchState())
    val stopwatch = _stopwatch.asStateFlow()

    private var timerJob: Job? = null
    private var ringtone: Ringtone? = null
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    // ---------------- timer ----------------

    fun startTimer(durationMs: Long) {
        if (durationMs <= 0) return
        stopAlarm()
        val now = System.currentTimeMillis()
        _timer.value = TimerState(running = true, endWallMs = now + durationMs, remainingMs = durationMs, totalMs = durationMs)
        scheduleTimer()
        publishTimer()
    }

    fun addToTimer(ms: Long) {
        val t = _timer.value
        if (!t.active) { startTimer(ms); return }
        _timer.value = if (t.running) t.copy(endWallMs = t.endWallMs + ms, totalMs = t.totalMs + ms)
        else t.copy(remainingMs = t.remainingMs + ms, totalMs = t.totalMs + ms)
        scheduleTimer()
        publishTimer()
    }

    fun pauseTimer() {
        val t = _timer.value
        if (!t.running) return
        _timer.value = t.copy(running = false, remainingMs = t.remaining())
        timerJob?.cancel()
        publishTimer()
    }

    fun resumeTimer() {
        val t = _timer.value
        if (t.running || t.remainingMs <= 0) return
        _timer.value = t.copy(running = true, endWallMs = System.currentTimeMillis() + t.remainingMs)
        scheduleTimer()
        publishTimer()
    }

    fun toggleTimer() = if (_timer.value.running) pauseTimer() else resumeTimer()

    fun cancelTimer() {
        timerJob?.cancel()
        _timer.value = TimerState()
        IslandStore.removeActivity(TIMER_ID)
        stopAlarm()
    }

    private fun scheduleTimer() {
        timerJob?.cancel()
        val t = _timer.value
        if (!t.running) return
        timerJob = IslandStore.scope.launch {
            delay(t.remaining())
            onTimerFinished()
        }
    }

    private fun onTimerFinished() {
        _timer.value = TimerState()
        IslandStore.removeActivity(TIMER_ID)
        IslandStore.showTransient(TransientEvent.TimerFinished("Timer done"), 30_000)
        val ctx = appContext ?: return
        Haptics.alarm(ctx)
        runCatching {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(ctx, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= 28) isLooping = true
                play()
            }
        }
        IslandStore.scope.launch {
            delay(30_000)
            stopAlarm()
        }
    }

    fun stopAlarm() {
        runCatching { ringtone?.stop() }
        ringtone = null
        if (IslandStore.transient.value is TransientEvent.TimerFinished) IslandStore.clearTransient()
    }

    private fun publishTimer() {
        val t = _timer.value
        if (!t.active) { IslandStore.removeActivity(TIMER_ID); return }
        IslandStore.putActivity(
            ChronoActivity(
                id = TIMER_ID,
                integration = Integration.TIMER,
                sourcePackage = null,
                contentIntent = null,
                appLabel = "Timer",
                title = "Timer",
                subtitle = if (t.running) "Running" else "Paused",
                anchorWallMs = t.endWallMs,
                countDown = true,
                pausedValueMs = if (t.running) null else t.remainingMs,
                totalMs = t.totalMs,
                internal = true,
                actions = listOf(
                    NotifAction(if (t.running) "Pause" else "Resume", null, localId = "timer_toggle"),
                    NotifAction("+1 min", null, localId = "timer_add"),
                    NotifAction("Cancel", null, localId = "timer_cancel"),
                ),
            )
        )
    }

    // ---------------- stopwatch ----------------

    fun startStopwatch() {
        val s = _stopwatch.value
        if (s.running) return
        _stopwatch.value = s.copy(running = true, startWallMs = System.currentTimeMillis())
        publishStopwatch()
    }

    fun pauseStopwatch() {
        val s = _stopwatch.value
        if (!s.running) return
        _stopwatch.value = s.copy(running = false, accumulatedMs = s.elapsed())
        publishStopwatch()
    }

    fun toggleStopwatch() = if (_stopwatch.value.running) pauseStopwatch() else startStopwatch()

    fun lap() {
        val s = _stopwatch.value
        if (!s.active) return
        _stopwatch.value = s.copy(laps = listOf(s.elapsed()) + s.laps)
        publishStopwatch()
    }

    fun resetStopwatch() {
        _stopwatch.value = StopwatchState()
        IslandStore.removeActivity(STOPWATCH_ID)
    }

    private fun publishStopwatch() {
        val s = _stopwatch.value
        if (!s.active) { IslandStore.removeActivity(STOPWATCH_ID); return }
        IslandStore.putActivity(
            ChronoActivity(
                id = STOPWATCH_ID,
                integration = Integration.STOPWATCH,
                sourcePackage = null,
                contentIntent = null,
                appLabel = "Stopwatch",
                title = "Stopwatch",
                subtitle = if (s.laps.isNotEmpty()) "Lap ${s.laps.size}" else if (s.running) "Running" else "Paused",
                anchorWallMs = if (s.running) s.startWallMs - s.accumulatedMs else 0,
                countDown = false,
                pausedValueMs = if (s.running) null else s.accumulatedMs,
                internal = true,
                actions = listOf(
                    NotifAction(if (s.running) "Pause" else "Resume", null, localId = "sw_toggle"),
                    NotifAction("Lap", null, localId = "sw_lap"),
                    NotifAction("Reset", null, localId = "sw_reset"),
                ),
            )
        )
    }

    /** Handles the local action buttons on built-in timer/stopwatch cards. */
    fun handleLocalAction(id: String): Boolean {
        when (id) {
            "timer_toggle" -> toggleTimer()
            "timer_add" -> addToTimer(60_000)
            "timer_cancel" -> cancelTimer()
            "sw_toggle" -> toggleStopwatch()
            "sw_lap" -> lap()
            "sw_reset" -> resetStopwatch()
            else -> return false
        }
        return true
    }
}
