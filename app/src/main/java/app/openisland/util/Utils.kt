package app.openisland.util

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.TextUtils
import android.util.LruCache
import app.openisland.service.IslandAccessibilityService
import app.openisland.service.IslandNotificationListener
import app.openisland.settings.HapticPattern

object AppInfo {
    private val labels = LruCache<String, String>(200)
    private val icons = LruCache<String, Bitmap>(80)

    fun label(context: Context, pkg: String): String {
        labels.get(pkg)?.let { return it }
        val label = runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
        labels.put(pkg, label)
        return label
    }

    fun icon(context: Context, pkg: String, sizePx: Int = 96): Bitmap? {
        icons.get(pkg)?.let { return it }
        val bmp = runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(sizePx) }.getOrNull()
        if (bmp != null) icons.put(pkg, bmp)
        return bmp
    }

    data class LaunchableApp(val packageName: String, val label: String)

    fun launchableApps(context: Context): List<LaunchableApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val list = pm.queryIntentActivities(intent, 0)
        return list.map { LaunchableApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun launch(context: Context, pkg: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching { context.startActivity(intent); true }.getOrDefault(false)
    }
}

fun Drawable.toBitmap(sizePx: Int): Bitmap {
    if (this is BitmapDrawable && bitmap != null) {
        return Bitmap.createScaledBitmap(bitmap, sizePx, sizePx, true)
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, sizePx, sizePx)
    draw(canvas)
    return bmp
}

fun Icon.toBitmap(context: Context, sizePx: Int = 128): Bitmap? =
    runCatching { loadDrawable(context)?.toBitmap(sizePx) }.getOrNull()

object ColorUtil {
    /** Cheap "vibrant average" of a bitmap, used to tint the visualiser and progress bar from album art. */
    fun dominantColor(bitmap: Bitmap): Int? = runCatching {
        val small = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
        var bestScore = -1f
        var best = 0
        val hsv = FloatArray(3)
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (x in 0 until small.width) for (y in 0 until small.height) {
            val c = small.getPixel(x, y)
            Color.colorToHSV(c, hsv)
            r += Color.red(c); g += Color.green(c); b += Color.blue(c); n++
            val score = hsv[1] * hsv[2] * (if (hsv[2] < 0.25f) 0.2f else 1f)
            if (score > bestScore) { bestScore = score; best = c }
        }
        if (small != bitmap) small.recycle()
        if (bestScore < 0.15f) {
            // Greyscale art: use a light neutral.
            Color.rgb((r / n).toInt().coerceAtLeast(160), (g / n).toInt().coerceAtLeast(160), (b / n).toInt().coerceAtLeast(160))
        } else {
            Color.colorToHSV(best, hsv)
            hsv[2] = hsv[2].coerceAtLeast(0.75f)
            Color.HSVToColor(hsv)
        }
    }.getOrNull()
}

object Haptics {
    fun perform(context: Context, pattern: HapticPattern) {
        if (pattern == HapticPattern.OFF) return
        val vibrator = vibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        val effect = when (pattern) {
            HapticPattern.OFF -> return
            HapticPattern.TICK -> predefined(VibrationEffect.EFFECT_TICK) ?: VibrationEffect.createOneShot(10, 80)
            HapticPattern.CLICK -> predefined(VibrationEffect.EFFECT_CLICK) ?: VibrationEffect.createOneShot(20, 150)
            HapticPattern.HEAVY -> predefined(VibrationEffect.EFFECT_HEAVY_CLICK) ?: VibrationEffect.createOneShot(35, 255)
            HapticPattern.DOUBLE -> predefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
                ?: VibrationEffect.createWaveform(longArrayOf(0, 20, 60, 20), intArrayOf(0, 180, 0, 180), -1)
            HapticPattern.LONG -> VibrationEffect.createOneShot(120, 200)
        }
        runCatching { vibrator.vibrate(effect) }
    }

    fun alarm(context: Context) {
        val v = vibrator(context) ?: return
        runCatching { v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 250, 400, 250, 400), -1)) }
    }

    private fun predefined(id: Int): VibrationEffect? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.createPredefined(id) else null

    @Suppress("DEPRECATION")
    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
}

object PendingIntents {
    /**
     * Sends a PendingIntent, granting our background-activity-start privilege (we hold the overlay
     * permission) so notification content intents can open activities on Android 14+.
     */
    fun send(context: Context, pi: PendingIntent, fillIn: Intent? = null): Boolean = runCatching {
        val options: Bundle? = if (Build.VERSION.SDK_INT >= 34) {
            ActivityOptions.makeBasic().apply {
                @Suppress("DEPRECATION")
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }.toBundle()
        } else null
        pi.send(context, 0, fillIn, null, null, null, options)
        true
    }.getOrDefault(false)
}

object Permissions {
    fun canDrawOverlays(context: Context) = Settings.canDrawOverlays(context)

    fun notificationListenerEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(context, IslandNotificationListener::class.java)
        return flat.split(":").mapNotNull { ComponentName.unflattenFromString(it) }.any { it == me }
    }

    fun accessibilityEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(context, IslandAccessibilityService::class.java)
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(flat)
        for (s in splitter) if (ComponentName.unflattenFromString(s) == me) return true
        return false
    }

    fun canWriteSettings(context: Context) = Settings.System.canWrite(context)

    fun hasDndAccess(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    fun hasRecordAudio(context: Context) =
        context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasPostNotifications(context: Context) =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    // Intents to the right system screens
    fun overlayIntent(context: Context) =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}"))

    fun notificationListenerIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= 30) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(context, IslandNotificationListener::class.java).flattenToString()
            )
        } else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    fun accessibilityIntent() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    fun writeSettingsIntent(context: Context) =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))

    fun dndIntent() = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

    fun batteryOptimizationIntent(context: Context) =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    fun appDetailsIntent(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))
}

fun formatDuration(ms: Long, forceHours: Boolean = false): String {
    val totalSec = (ms + 999) / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0 || forceHours) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatElapsed(ms: Long): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
