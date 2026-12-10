package app.openisland.debug

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.TextView
import app.openisland.R
import app.openisland.core.Expanded
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.core.MediaActivity
import app.openisland.integrations.Flashlight
import app.openisland.integrations.NotificationParser
import app.openisland.integrations.Tools
import app.openisland.settings.GestureAction
import app.openisland.settings.GestureBinding
import app.openisland.settings.SettingsRepository

/**
 * Debug builds only. Lets the automated emulator test drive the app over adb:
 *
 *   am broadcast -n app.openisland.debug/app.openisland.debug.TestDriver --es cmd media --es title Song --es art late
 *   am broadcast -n app.openisland.debug/app.openisland.debug.TestDriver --es cmd dump --es label open
 *
 * "dump" prints one OITEST line to logcat with the island's state and on-screen position.
 * "tile" runs exactly what tapping that shortcut tile runs.
 */
class TestDriver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.getStringExtra("cmd")) {
            "media" -> TestPlayer.play(
                app,
                title = intent.getStringExtra("title") ?: "TestSong",
                artist = intent.getStringExtra("artist") ?: "TestArtist",
                art = intent.getStringExtra("art") ?: "now",
                color = runCatching { (intent.getStringExtra("color") ?: "E0533D").toLong(16).toInt() or (0xFF shl 24) }
                    .getOrDefault(0xFFE0533D.toInt()),
            )
            "pause" -> TestPlayer.setPlaying(false)
            "stop" -> TestPlayer.stop()
            "expand" -> IslandStore.expand(Expanded.Activity("media"))
            "expand_notification" -> IslandStore.notification.value?.let { IslandStore.expand(Expanded.Notification(it.key)) }
            "collapse" -> IslandStore.collapse()
            "tile" -> tile(app, intent.getStringExtra("id") ?: "")
            "unhide" -> IslandStore.unhide()
            "timer" -> Tools.startTimer((intent.getStringExtra("ms") ?: "60000").toLong())
            "cancel_timer" -> Tools.cancelTimer()
            "stopwatch" -> Tools.startStopwatch()
            "stopwatch_reset" -> { Tools.pauseStopwatch(); Tools.resetStopwatch() }
            "hide_in_fullscreen" -> SettingsRepository.update { it.copy(hideInFullscreen = intent.getStringExtra("on") == "true") }
            "autocollapse" -> SettingsRepository.update { it.copy(autoCollapseSec = (intent.getStringExtra("sec") ?: "0").toInt()) }
            "notify" -> postMessage(app)
            "reply" -> replyToCurrent(intent.getStringExtra("text") ?: "ok")
            "replied" -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY_KEY)
                Log.i("OITEST", "label=replied text=${text?.toString()?.replace(' ', '_') ?: "none"}")
                app.getSystemService(NotificationManager::class.java).cancel(MESSAGE_ID)
            }
            // Wait two frames so the island has finished any layout in flight before measuring it.
            "dump" -> {
                val label = intent.getStringExtra("label") ?: "state"
                android.view.Choreographer.getInstance().postFrameCallback {
                    android.view.Choreographer.getInstance().postFrameCallback { dump(app, label) }
                }
            }
        }
    }

    /** Same actions as the shortcut tiles on the island's shortcuts page (ControlCards.BuiltInTile). */
    private fun tile(context: Context, id: String) {
        fun run(action: GestureAction) = IslandController.perform(GestureBinding(action))
        when (id) {
            "torch" -> if (!Flashlight.toggle(context)) IslandController.message("No flashlight on this device")
            "sound" -> run(GestureAction.CYCLE_SOUND_MODE)
            "volume" -> IslandStore.expand(Expanded.Volume)
            "brightness" -> IslandStore.expand(Expanded.Brightness)
            "timer" -> IslandStore.expand(Expanded.Timer)
            "screenshot" -> run(GestureAction.SCREENSHOT)
            "widget" -> run(GestureAction.WIDGET_CARD)
            "assistant" -> { IslandStore.collapse(); run(GestureAction.ASSISTANT) }
            "lock" -> run(GestureAction.LOCK_SCREEN)
            "shade" -> run(GestureAction.NOTIFICATION_SHADE)
            "recents" -> run(GestureAction.RECENTS)
            "hide" -> run(GestureAction.HIDE_TEMPORARILY)
        }
    }

    /** A chat message with a Reply button, posted on the channel the island treats as another app's. */
    private fun postMessage(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(NotificationParser.TEST_CHANNEL, "Device test", NotificationManager.IMPORTANCE_DEFAULT))
        val replyIntent = Intent(context, TestDriver::class.java).putExtra("cmd", "replied")
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val pi = PendingIntent.getBroadcast(context, 7, replyIntent, flags)
        @Suppress("DEPRECATION")
        val action = Notification.Action.Builder(null as android.graphics.drawable.Icon?, "Reply", pi)
            .addRemoteInput(RemoteInput.Builder(REPLY_KEY).setLabel("Reply").build())
            .build()
        val n = Notification.Builder(context, NotificationParser.TEST_CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Aisha")
            .setContentText("Are you coming tonight?")
            .setCategory(Notification.CATEGORY_MESSAGE)
            .addAction(action)
            .build()
        nm.notify(MESSAGE_ID, n)
    }

    /** What pressing Send in the island's reply box does. */
    private fun replyToCurrent(text: String) {
        val item = IslandStore.notification.value ?: run { Log.i("OITEST", "label=reply_failed reason=no_notification"); return }
        val action = item.actions.firstOrNull { it.isReply } ?: run { Log.i("OITEST", "label=reply_failed reason=no_reply_action"); return }
        IslandController.reply(action, item.key, text)
    }

    private fun dump(context: Context, label: String) {
        val r = IslandController.islandOnScreen()
        val cutout = if (Build.VERSION.SDK_INT >= 30) runCatching {
            context.getSystemService(android.view.WindowManager::class.java).currentWindowMetrics.windowInsets.displayCutout?.boundingRectTop
                ?.takeIf { !it.isEmpty }
        }.getOrNull() else null
        val media = IslandStore.activities.value.values.filterIsInstance<MediaActivity>().firstOrNull()
        val am = context.getSystemService(AudioManager::class.java)
        val line = buildString {
            append("label=").append(label)
            append(" attached=").append(IslandController.isAttached)
            append(" a11y=").append(IslandController.hostIsAccessibility)
            append(" svc=").append(app.openisland.service.IslandAccessibilityService.instance != null)
            append(" errs=").append(
                app.openisland.core.EventLog.snapshot().filter { it.contains("fail") || it.contains("rror") }.takeLast(2)
                    .joinToString("|") { it.substringAfter("  ") }.replace(' ', '_').ifEmpty { "none" }
            )
            append(" window=").append(IslandController.windowModeName())
            append(" win=").append(IslandController.windowSize())
            append(" expanded=").append(IslandStore.expanded.value?.let { it::class.simpleName } ?: "none")
            append(" island=").append(r?.let { "${it.left},${it.top},${it.right},${it.bottom}" } ?: "none")
            append(" width=").append(r?.width() ?: 0)
            append(" shown=").append(IslandController.islandShown())
            append(" cutout=").append(cutout?.let { "${it.left},${it.top},${it.right},${it.bottom}" } ?: "none")
            append(" media=").append(media?.title?.replace(' ', '_') ?: "none")
            append(" art=").append(media?.art != null)
            append(" artColor=").append(media?.artColor?.let { Integer.toHexString(it) } ?: "none")
            append(" acts=").append(IslandStore.activities.value.keys.sorted().joinToString(",").ifEmpty { "none" }.replace(' ', '_'))
            append(" transient=").append(IslandStore.transient.value?.let { it::class.simpleName } ?: "none")
            append(" notif=").append(IslandStore.notification.value?.title?.replace(' ', '_') ?: "none")
            append(" hidden=").append(IslandStore.hiddenUntil.value > 0)
            append(" locked=").append(IslandStore.locked.value)
            append(" landscape=").append(IslandStore.landscape.value)
            append(" ringer=").append(am.ringerMode)
            append(" player=").append(TestPlayer.events.joinToString(",").ifEmpty { "none" })
            append(" sb=").append(IslandStore.statusBarVisible.value)
            append(" fg=").append(IslandStore.foregroundPackage.value ?: "none")
            append(" log=").append(
                app.openisland.core.EventLog.snapshot().takeLast(6).joinToString("|") { it.substringAfter("  ") }.replace(' ', '_').ifEmpty { "none" }
            )
        }
        Log.i("OITEST", line)
    }

    companion object {
        const val REPLY_KEY = "reply_text"
        const val MESSAGE_ID = 4242
    }
}

/** A fake music player: a real MediaSession whose cover can arrive late, like many streaming apps. */
object TestPlayer {
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var startedAt = 0L

    /** Transport commands received (next, previous, play, pause), for checking gestures. */
    val events = mutableListOf<String>()

    fun play(context: Context, title: String, artist: String, art: String, color: Int) {
        val s = session ?: MediaSession(context, "OpenIslandTestPlayer").also { ms ->
            ms.setCallback(object : MediaSession.Callback() {
                override fun onPlay() { events += "play"; setPlaying(true) }
                override fun onPause() { events += "pause"; setPlaying(false) }
                override fun onSkipToNext() { events += "next" }
                override fun onSkipToPrevious() { events += "previous" }
            })
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                ms.setSessionActivity(PendingIntent.getActivity(context, 1, launch, PendingIntent.FLAG_IMMUTABLE))
            }
            ms.isActive = true
            session = ms
        }
        handler.removeCallbacksAndMessages(null)
        startedAt = SystemClock.elapsedRealtime()
        val first = when (art) {
            "now" -> cover(color)
            "stale" -> lastCover
            else -> null
        }
        s.setMetadata(metadata(title, artist, first))
        setPlaying(true)
        if (art == "late" || art == "stale") {
            handler.postDelayed({ session?.setMetadata(metadata(title, artist, cover(color))) }, 1500)
        }
    }

    fun setPlaying(p: Boolean) {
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
        events.clear()
    }

    private fun metadata(title: String, artist: String, art: Bitmap?) = MediaMetadata.Builder()
        .putString(MediaMetadata.METADATA_KEY_TITLE, title)
        .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
        .putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000L)
        .apply { if (art != null) putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art) }
        .build()

    private var lastCover: Bitmap? = null

    /** A recognisable cover: a diagonal gradient of [color] with a white disc. */
    private fun cover(color: Int): Bitmap = drawCover(color).also { lastCover = it }

    private fun drawCover(color: Int): Bitmap {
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

/** A full-screen (immersive) screen, like a video or game, for the "hide in full screen" test. */
class FullscreenTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply { text = "Full-screen test"; textSize = 28f; setBackgroundColor(0xFF202830.toInt()); setTextColor(-1) })
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
}
