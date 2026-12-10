package app.openisland.integrations

import android.app.NotificationManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import app.openisland.settings.SettingsRepository
import app.openisland.util.Permissions
import kotlinx.coroutines.flow.MutableStateFlow

/** Torch on/off and, on Android 13+, brightness levels. */
object Flashlight {
    val isOn = MutableStateFlow(false)
    private var cachedId: String? = null
    private var looked = false

    fun cameraId(context: Context): String? {
        if (looked) return cachedId
        looked = true
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        cachedId = runCatching {
            cm.cameraIdList.firstOrNull { id ->
                val c = cm.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
        return cachedId
    }

    fun isAvailable(context: Context) = cameraId(context) != null

    fun maxStrength(context: Context): Int {
        if (Build.VERSION.SDK_INT < 33) return 1
        val id = cameraId(context) ?: return 1
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return runCatching {
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        }.getOrDefault(1)
    }

    fun currentStrength(context: Context): Int {
        if (Build.VERSION.SDK_INT < 33) return 1
        val id = cameraId(context) ?: return 1
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return runCatching { cm.getTorchStrengthLevel(id) }.getOrDefault(1)
    }

    fun supportsStrength(context: Context) = maxStrength(context) > 1

    fun set(context: Context, on: Boolean): Boolean {
        val id = cameraId(context) ?: return false
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return runCatching {
            val saved = SettingsRepository.current.flashlightStrength
            if (on && Build.VERSION.SDK_INT >= 33 && saved > 0 && supportsStrength(context)) {
                cm.turnOnTorchWithStrengthLevel(id, saved.coerceIn(1, maxStrength(context)))
            } else {
                cm.setTorchMode(id, on)
            }
            true
        }.getOrDefault(false)
    }

    fun toggle(context: Context) = set(context, !isOn.value)

    fun setStrength(context: Context, level: Int): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val id = cameraId(context) ?: return false
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        SettingsRepository.update { it.copy(flashlightStrength = level) }
        return runCatching { cm.turnOnTorchWithStrengthLevel(id, level.coerceIn(1, maxStrength(context))); true }.getOrDefault(false)
    }
}

/** Volume streams and sound profile. */
object SoundControls {
    data class StreamInfo(val stream: Int, val label: String)

    val streams = listOf(
        StreamInfo(AudioManager.STREAM_MUSIC, "Media"),
        StreamInfo(AudioManager.STREAM_RING, "Ring"),
        StreamInfo(AudioManager.STREAM_NOTIFICATION, "Notifications"),
        StreamInfo(AudioManager.STREAM_ALARM, "Alarm"),
        StreamInfo(AudioManager.STREAM_VOICE_CALL, "Calls"),
    )

    private fun am(context: Context) = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun volume(context: Context, stream: Int) = am(context).getStreamVolume(stream)
    fun max(context: Context, stream: Int) = am(context).getStreamMaxVolume(stream)
    fun min(context: Context, stream: Int) =
        if (Build.VERSION.SDK_INT >= 28) am(context).getStreamMinVolume(stream) else 0

    /** Returns false if Android refused (e.g. ring volume while in Do Not Disturb without access). */
    fun setVolume(context: Context, stream: Int, value: Int): Boolean =
        runCatching { am(context).setStreamVolume(stream, value, 0); true }.getOrDefault(false)

    fun ringerMode(context: Context) = am(context).ringerMode

    /**
     * Normal -> Vibrate -> Silent -> Normal. Silent needs Do Not Disturb access on Android 7+;
     * without it we skip Silent and report that.
     */
    fun cycleRingerMode(context: Context): Pair<Int, Boolean> {
        val audio = am(context)
        val next = when (audio.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        return setRingerMode(context, next)
    }

    /** @return the mode actually applied and whether it is what was requested. */
    fun setRingerMode(context: Context, mode: Int): Pair<Int, Boolean> {
        val audio = am(context)
        val needsDnd = mode == AudioManager.RINGER_MODE_SILENT || audio.ringerMode == AudioManager.RINGER_MODE_SILENT
        if (needsDnd && !Permissions.hasDndAccess(context)) {
            val fallback = if (mode == AudioManager.RINGER_MODE_SILENT && audio.ringerMode != AudioManager.RINGER_MODE_SILENT) {
                AudioManager.RINGER_MODE_NORMAL
            } else audio.ringerMode
            runCatching { audio.ringerMode = fallback }
            return audio.ringerMode to false
        }
        val ok = runCatching { audio.ringerMode = mode; true }.getOrDefault(false)
        return audio.ringerMode to ok
    }

    fun dndOn(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
    }
}

/** Screen brightness via Settings.System (needs "Modify system settings" special access). */
object Brightness {
    fun canWrite(context: Context) = Permissions.canWriteSettings(context)

    /** 0..255 */
    fun get(context: Context): Int =
        runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)

    fun set(context: Context, value: Int): Boolean {
        if (!canWrite(context)) return false
        return runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value.coerceIn(1, 255))
        }.getOrDefault(false)
    }

    fun isAdaptive(context: Context): Boolean = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE) ==
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    }.getOrDefault(false)

    fun setAdaptive(context: Context, on: Boolean): Boolean {
        if (!canWrite(context)) return false
        return runCatching {
            Settings.System.putInt(
                context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
        }.getOrDefault(false)
    }

    /**
     * Brightness sliders feel linear when mapped through a gamma curve, like the system slider.
     * fraction (0..1) <-> raw (1..255).
     */
    fun fractionToRaw(f: Float): Int = (Math.pow(f.coerceIn(0f, 1f).toDouble(), 2.2) * 254 + 1).toInt()
    fun rawToFraction(raw: Int): Float = Math.pow(((raw - 1).coerceAtLeast(0) / 254.0), 1 / 2.2).toFloat()
}
