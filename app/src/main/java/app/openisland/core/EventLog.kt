package app.openisland.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-memory ring buffer of recent island events for the diagnostics screen.
 * Stores only event types and package names, never notification text.
 */
object EventLog {
    private const val MAX = 200
    private val entries = ArrayDeque<Pair<Long, String>>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    fun log(event: String) {
        entries.addLast(System.currentTimeMillis() to event)
        while (entries.size > MAX) entries.removeFirst()
    }

    @Synchronized
    fun snapshot(): List<String> = entries.map { (t, e) -> "${fmt.format(Date(t))}  $e" }

    @Synchronized
    fun clear() = entries.clear()

    val size: Int @Synchronized get() = entries.size
}
