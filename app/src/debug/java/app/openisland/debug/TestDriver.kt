package app.openisland.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import app.openisland.core.Expanded
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.core.MediaActivity

/**
 * Debug builds only. Lets the automated emulator test drive the app over adb:
 *
 *   am broadcast -n app.openisland.debug/app.openisland.debug.TestDriver --es cmd media --es title "Song" --es art late
 *   am broadcast -n app.openisland.debug/app.openisland.debug.TestDriver --es cmd dump --es label open
 *
 * Commands: media (title, artist, art = now|late|none, color = RRGGBB), pause, stop, expand, collapse, dump.
 * "dump" prints one OITEST line to logcat with the island's state and on-screen position.
 */
class TestDriver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getStringExtra("cmd")) {
            "media" -> TestPlayer.play(
                context.applicationContext,
                title = intent.getStringExtra("title") ?: "Test Song",
                artist = intent.getStringExtra("artist") ?: "Test Artist",
                art = intent.getStringExtra("art") ?: "now",
                color = runCatching { (intent.getStringExtra("color") ?: "E0533D").toLong(16).toInt() or (0xFF shl 24) }
                    .getOrDefault(0xFFE0533D.toInt()),
            )
            "pause" -> TestPlayer.setPlaying(false)
            "stop" -> TestPlayer.stop()
            "expand" -> IslandStore.expand(Expanded.Activity("media"))
            "collapse" -> IslandStore.collapse()
            "dump" -> dump(context, intent.getStringExtra("label") ?: "state")
        }
    }

    private fun dump(context: Context, label: String) {
        val r = IslandController.islandOnScreen()
        val cutout = if (android.os.Build.VERSION.SDK_INT >= 30) runCatching {
            context.getSystemService(android.view.WindowManager::class.java).currentWindowMetrics.windowInsets.displayCutout?.boundingRectTop
                ?.takeIf { !it.isEmpty }
        }.getOrNull() else null
        val media = IslandStore.activities.value.values.filterIsInstance<MediaActivity>().firstOrNull()
        val line = buildString {
            append("label=").append(label)
            append(" attached=").append(IslandController.isAttached)
            append(" a11y=").append(IslandController.hostIsAccessibility)
            append(" window=").append(IslandController.windowModeName())
            append(" expanded=").append(IslandStore.expanded.value?.let { it::class.simpleName } ?: "none")
            append(" island=").append(r?.let { "${it.left},${it.top},${it.right},${it.bottom}" } ?: "none")
            append(" cutout=").append(cutout?.let { "${it.left},${it.top},${it.right},${it.bottom}" } ?: "none")
            append(" media=").append(media?.title?.replace(' ', '_') ?: "none")
            append(" art=").append(media?.art != null)
            append(" artColor=").append(media?.artColor?.let { Integer.toHexString(it) } ?: "none")
        }
        Log.i("OITEST", line)
    }
}

/** A fake music player: a real MediaSession whose cover can arrive late, like many streaming apps. */
object TestPlayer {
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var playing = false
    private var startedAt = 0L

    fun play(context: Context, title: String, artist: String, art: String, color: Int) {
        val s = session ?: MediaSession(context, "OpenIslandTestPlayer").also { ms ->
            ms.setCallback(object : MediaSession.Callback() {
                override fun onPlay() = setPlaying(true)
                override fun onPause() = setPlaying(false)
            })
            ms.isActive = true
            session = ms
        }
        handler.removeCallbacksAndMessages(null)
        startedAt = SystemClock.elapsedRealtime()
        s.setMetadata(metadata(title, artist, if (art == "now") cover(color) else null))
        setPlaying(true)
        if (art == "late") {
            handler.postDelayed({ session?.setMetadata(metadata(title, artist, cover(color))) }, 1500)
        }
    }

    fun setPlaying(p: Boolean) {
        playing = p
        val position = SystemClock.elapsedRealtime() - startedAt
        session?.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO
                )
                .setState(if (p) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, position, 1f, SystemClock.elapsedRealtime())
                .build()
        )
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        session?.release()
        session = null
    }

    private fun metadata(title: String, artist: String, art: Bitmap?) = MediaMetadata.Builder()
        .putString(MediaMetadata.METADATA_KEY_TITLE, title)
        .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
        .putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000L)
        .apply { if (art != null) putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art) }
        .build()

    /** A recognisable cover: a diagonal gradient of [color] with a white disc. */
    private fun cover(color: Int): Bitmap {
        val size = 300
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), color, 0xFF101010.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        p.shader = null
        p.color = 0xEEFFFFFF.toInt()
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.22f, p)
        return b
    }
}
