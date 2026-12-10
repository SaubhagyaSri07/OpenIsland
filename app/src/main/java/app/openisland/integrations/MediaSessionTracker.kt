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
        val (art, color) = artFor(chosen.packageName, md, artKey)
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

    private var loadingUriFor: String? = null

    /**
     * Cover art for the current track. Tries, in order: bitmaps in the session metadata, the cover
     * on the player's media notification, then an art URI loaded in the background. Only a found
     * cover is cached, so art that arrives a moment after the track changes still shows up.
     */
    private fun artFor(pkg: String, md: MediaMetadata, key: String): Pair<Bitmap?, Int?> {
        val raw = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: notificationArt(pkg)
        if (raw != null) {
            // Many players send the new song's title while still holding the previous cover, then the
            // right cover a moment later for the same title. Key the cache on the picture itself too,
            // so that later cover replaces the stale one.
            val fullKey = key + "#" + fingerprint(raw)
            artCache?.takeIf { it.first == fullKey && it.second != null }?.let { return it.second to it.third }
            val scaled = scale(raw)
            val c = ColorUtil.dominantColor(scaled)
            artCache = Triple(fullKey, scaled, c)
            return scaled to c
        }
        // No picture in the metadata: use one loaded from the track's art URI, if we have it.
        artCache?.takeIf { it.first == key && it.second != null }?.let { return it.second to it.third }
        val uri = listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
        ).firstNotNullOfOrNull { k -> md.getString(k)?.takeIf { it.isNotBlank() } }
        if (uri != null && loadingUriFor != key) loadUriArt(uri, key)
        return null to null
    }

    /** Cheap content fingerprint: an 8×8 downscale of the picture. */
    private fun fingerprint(b: Bitmap): Int = runCatching {
        val small = Bitmap.createScaledBitmap(b, 8, 8, true)
        val px = IntArray(64)
        small.getPixels(px, 0, 8, 0, 0, 8, 8)
        if (small !== b) small.recycle()
        px.contentHashCode()
    }.getOrDefault(System.identityHashCode(b))

    private fun notificationArt(pkg: String): Bitmap? = runCatching {
        val sbn = app.openisland.service.IslandNotificationListener.instance?.activeNotifications
            ?.firstOrNull { it.packageName == pkg && it.notification.extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION) }
            ?: return null
        val n = sbn.notification
        n.getLargeIcon()?.loadDrawable(context)?.let { d ->
            val w = d.intrinsicWidth.coerceIn(1, 512)
            val h = d.intrinsicHeight.coerceIn(1, 512)
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(b)
            d.setBounds(0, 0, w, h)
            d.draw(canvas)
            b
        } ?: @Suppress("DEPRECATION") (n.extras.getParcelable(android.app.Notification.EXTRA_LARGE_ICON) as? Bitmap)
    }.getOrNull()

    /** Local (content:// or file://) art URIs only; OpenIsland doesn't use the internet. */
    private fun loadUriArt(uri: String, key: String) {
        val parsed = runCatching { android.net.Uri.parse(uri) }.getOrNull() ?: return
        if (parsed.scheme !in setOf("content", "file", "android.resource")) return
        loadingUriFor = key
        Thread {
            val bmp = runCatching {
                context.contentResolver.openInputStream(parsed)?.use { input ->
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                    android.graphics.BitmapFactory.decodeStream(input, null, opts)
                }
            }.getOrNull()
            handler.post {
                if (bmp != null) {
                    val scaled = scale(bmp)
                    artCache = Triple(key, scaled, ColorUtil.dominantColor(scaled))
                    publish()
                }
            }
        }.start()
    }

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
