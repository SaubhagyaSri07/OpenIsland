package app.openisland.integrations

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.openisland.core.IslandStore
import app.openisland.core.MediaActivity
import app.openisland.settings.Integration
import app.openisland.settings.SettingsRepository
import app.openisland.util.AppInfo
import app.openisland.util.ColorUtil

/**
 * Follows active MediaSessions (needs notification-listener access) and publishes the most relevant
 * one as a [MediaActivity]. Works with any app that uses Android's MediaSession: Spotify, YouTube Music,
 * podcasts, audiobooks, browsers, etc.
 */
class MediaSessionTracker(private val context: Context, private val listener: ComponentName) {
    private val handler = Handler(Looper.getMainLooper())
    private val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val callbacks = mutableMapOf<MediaController, MediaController.Callback>()
    private val pausedAt = mutableMapOf<String, Long>()
    private var artCache: Triple<String, Bitmap?, Int?>? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> onSessions(list ?: emptyList()) }

    fun start() {
        runCatching {
            msm.addOnActiveSessionsChangedListener(sessionsListener, listener, handler)
            onSessions(msm.getActiveSessions(listener))
        }
    }

    fun stop() {
        runCatching { msm.removeOnActiveSessionsChangedListener(sessionsListener) }
        callbacks.forEach { (c, cb) -> runCatching { c.unregisterCallback(cb) } }
        callbacks.clear()
        current = null
        IslandStore.removeActivity(ID)
    }

    private fun onSessions(list: List<MediaController>) {
        val tokens = list.map { it.sessionToken }.toSet()
        callbacks.keys.filter { it.sessionToken !in tokens }.forEach { c ->
            runCatching { c.unregisterCallback(callbacks.remove(c)!!) }
        }
        list.forEach { c ->
            if (callbacks.keys.none { it.sessionToken == c.sessionToken }) {
                val cb = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                    override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
                    override fun onSessionDestroyed() {
                        callbacks.remove(c)?.let { runCatching { c.unregisterCallback(it) } }
                        publish()
                    }
                }
                c.registerCallback(cb, handler)
                callbacks[c] = cb
            }
        }
        publish()
    }

    /** Controller currently shown (used for transport controls). */
    var current: MediaController? = null
        private set

    private fun isPlaying(c: MediaController): Boolean {
        val s = c.playbackState?.state ?: return false
        return s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING ||
            s == PlaybackState.STATE_FAST_FORWARDING || s == PlaybackState.STATE_REWINDING ||
            s == PlaybackState.STATE_SKIPPING_TO_NEXT || s == PlaybackState.STATE_SKIPPING_TO_PREVIOUS
    }

    fun publish() {
        if (!IslandStore.isEnabled(Integration.MEDIA)) {
            IslandStore.removeActivity(ID)
            return
        }
        val now = SystemClock.elapsedRealtime()
        val controllers = callbacks.keys.filter { it.metadata != null }
        controllers.forEach { c ->
            if (isPlaying(c)) pausedAt.remove(c.packageName) else pausedAt.putIfAbsent(c.packageName, now)
        }
        val chosen = controllers.firstOrNull { isPlaying(it) }
            ?: controllers.filter { now - (pausedAt[it.packageName] ?: 0L) < lingerMs() }
                .maxByOrNull { pausedAt[it.packageName] ?: 0L }

        current = chosen
        if (chosen == null) {
            IslandStore.removeActivity(ID)
            // Re-check later so a paused session disappears after the linger time.
            return
        }
        val md = chosen.metadata ?: return
        val state = chosen.playbackState
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        if (title.isBlank() && artist.isBlank()) {
            IslandStore.removeActivity(ID)
            return
        }
        val album = md.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val artKey = chosen.packageName + title + artist + album
        val (art, color) = artCache?.takeIf { it.first == artKey }?.let { it.second to it.third } ?: run {
            val raw = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            val scaled = raw?.let { scale(it) }
            val c = scaled?.let { ColorUtil.dominantColor(it) }
            artCache = Triple(artKey, scaled, c)
            scaled to c
        }
        val actions = state?.actions ?: 0L
        IslandStore.putActivity(
            MediaActivity(
                id = ID,
                sourcePackage = chosen.packageName,
                contentIntent = chosen.sessionActivity,
                appLabel = AppInfo.label(context, chosen.packageName),
                title = title,
                artist = artist,
                album = album,
                art = art,
                artColor = color,
                isPlaying = isPlaying(chosen),
                positionMs = state?.position ?: 0L,
                positionUpdatedAt = state?.lastPositionUpdateTime?.takeIf { it > 0 } ?: now,
                speed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
                durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0),
                canSeek = actions and PlaybackState.ACTION_SEEK_TO != 0L,
                canSkipNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L || actions == 0L,
                canSkipPrev = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L || actions == 0L,
            )
        )
        handler.removeCallbacks(lingerCheck)
        if (!isPlaying(chosen) && lingerMs() != Long.MAX_VALUE) {
            val left = lingerMs() - (now - (pausedAt[chosen.packageName] ?: now))
            handler.postDelayed(lingerCheck, left.coerceAtLeast(0) + 300)
        }
    }

    private val lingerCheck = Runnable { publish() }

    /** How long a paused session stays in the island ("Collapse delay" setting). */
    private fun lingerMs(): Long = SettingsRepository.current.mediaCollapseDelaySec.let { if (it < 0) Long.MAX_VALUE else it * 1000L }

    private fun scale(b: Bitmap): Bitmap {
        val max = 320
        if (b.width <= max && b.height <= max) return b
        val ratio = max.toFloat() / maxOf(b.width, b.height)
        return Bitmap.createScaledBitmap(b, (b.width * ratio).toInt().coerceAtLeast(1), (b.height * ratio).toInt().coerceAtLeast(1), true)
    }

    // ---------------- transport ----------------

    fun playPause() {
        val c = current ?: return
        if (isPlaying(c)) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() { current?.transportControls?.skipToNext() }
    fun previous() { current?.transportControls?.skipToPrevious() }
    fun seekTo(ms: Long) { current?.transportControls?.seekTo(ms) }

    companion object {
        const val ID = "media"
    }
}
