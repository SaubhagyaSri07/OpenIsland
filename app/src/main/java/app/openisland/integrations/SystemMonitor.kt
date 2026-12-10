package app.openisland.integrations

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import app.openisland.core.ChargingActivity
import app.openisland.core.FlashlightActivity
import app.openisland.core.IslandStore
import app.openisland.core.TransientEvent
import app.openisland.settings.Integration
import app.openisland.settings.SettingsRepository

/**
 * Watches battery, charger, ringer mode, audio output devices, torch and volume.
 * Everything here uses public broadcasts / callbacks that need no special permission.
 */
class SystemMonitor(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val camera = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

    private var lastCharging: Boolean? = null
    private var lastLevel = -1
    private var lowAlertShown = false
    private var fullAlertShown = false
    private var lastRinger = -1
    private var started = false
    private var startTime = 0L

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> onBattery(intent)
                Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED -> {
                    // ACTION_BATTERY_CHANGED follows shortly with the details.
                    BatteryState.refresh(context)?.let { onBattery(it) }
                }
            }
        }
    }

    private val audioReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val mode = intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, audio.ringerMode)
                    if (mode != lastRinger && lastRinger != -1 && IslandStore.isEnabled(Integration.SOUND_MODE)) {
                        IslandStore.showTransient(TransientEvent.SoundMode(mode))
                    }
                    lastRinger = mode
                }
                VOLUME_CHANGED -> {
                    if (!SettingsRepository.current.volumeHud) return
                    val stream = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
                    if (stream != AudioManager.STREAM_MUSIC && stream != AudioManager.STREAM_RING) return
                    IslandStore.showTransient(
                        TransientEvent.Volume(audio.getStreamVolume(stream), audio.getStreamMaxVolume(stream)),
                        1500
                    )
                }
            }
        }
    }

    private val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            // SCREEN_OFF usually locks immediately, but the keyguard may lag; re-check shortly after.
            updateLocked()
            handler.postDelayed({ updateLocked() }, 600)
        }
    }

    private fun updateLocked() {
        IslandStore.locked.value = keyguard.isKeyguardLocked
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = report(addedDevices, true)
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = report(removedDevices, false)

        private fun report(devices: Array<out AudioDeviceInfo>, connected: Boolean) {
            // Initial callback fires with already-connected devices: ignore the first second.
            if (System.currentTimeMillis() - startTime < 1500) return
            if (!IslandStore.isEnabled(Integration.AUDIO_DEVICE)) return
            val d = devices.firstOrNull { it.isSink && it.type in INTERESTING_DEVICES } ?: return
            val bt = d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || d.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= 31 && d.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            val name = d.productName?.toString()?.takeIf { it.isNotBlank() && it != Build.MODEL } ?: when (d.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headphones"
                AudioDeviceInfo.TYPE_USB_HEADSET -> "USB headset"
                else -> if (bt) "Bluetooth audio" else "Audio device"
            }
            IslandStore.showTransient(TransientEvent.AudioDevice(name, connected, bt))
        }
    }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != Flashlight.cameraId(context)) return
            Flashlight.isOn.value = enabled
            if (enabled) {
                IslandStore.putActivity(FlashlightActivity(Flashlight.currentStrength(context), Flashlight.maxStrength(context)))
            } else {
                IslandStore.removeActivity("flashlight")
            }
        }

        override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
            if (cameraId != Flashlight.cameraId(context) || !Flashlight.isOn.value) return
            IslandStore.putActivity(FlashlightActivity(newStrengthLevel, Flashlight.maxStrength(context)))
        }
    }

    fun start() {
        if (started) return
        started = true
        startTime = System.currentTimeMillis()
        lastRinger = audio.ringerMode

        val batteryFilter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        // These are protected system broadcasts (only Android itself can send them), so EXPORTED is safe.
        // NOT_EXPORTED makes AndroidX add a custom permission on Android 8–12, and the system then
        // refuses to deliver the battery state to us (seen in Firebase Test Lab on Android 11).
        ContextCompat.registerReceiver(context, batteryReceiver, batteryFilter, ContextCompat.RECEIVER_EXPORTED)
        // Read the current battery state straight away instead of waiting for the next change.
        BatteryState.refresh(context)?.let { onBattery(it) }

        val audioFilter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(VOLUME_CHANGED)
        }
        ContextCompat.registerReceiver(context, audioReceiver, audioFilter, ContextCompat.RECEIVER_EXPORTED)

        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(context, screenReceiver, screenFilter, ContextCompat.RECEIVER_EXPORTED)
        updateLocked()

        audio.registerAudioDeviceCallback(deviceCallback, handler)
        runCatching { camera.registerTorchCallback(torchCallback, handler) }
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.unregisterReceiver(batteryReceiver) }
        runCatching { context.unregisterReceiver(audioReceiver) }
        runCatching { context.unregisterReceiver(screenReceiver) }
        runCatching { audio.unregisterAudioDeviceCallback(deviceCallback) }
        runCatching { camera.unregisterTorchCallback(torchCallback) }
    }

    private fun onBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else return
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val charging = plugged != 0 && (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
        val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }?.let { it / 10f }
        val voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1).takeIf { it > 0 }
        val plugLabel = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "Charging"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB charging"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless charging"
            else -> if (Build.VERSION.SDK_INT >= 33 && plugged == BatteryManager.BATTERY_PLUGGED_DOCK) "Docked" else ""
        }
        val remaining = if (charging && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            batteryManager.computeChargeTimeRemaining().takeIf { it > 0 }
        } else null

        val s = SettingsRepository.current
        BatteryState.update(pct, charging, temp)

        val activity = ChargingActivity(pct, charging, plugLabel, temp, voltage, remaining)
        if (charging && s.showWhileCharging && s.isOn(Integration.CHARGING)) IslandStore.putActivity(activity)
        else IslandStore.removeActivity("charging")

        val prev = lastCharging
        if (prev != null && prev != charging && s.isOn(Integration.CHARGING)) {
            if (charging) {
                IslandStore.showTransient(TransientEvent.ChargingStarted(pct, plugLabel), (s.chargingAnimationSec * 1000).toLong())
            } else {
                IslandStore.showTransient(TransientEvent.ChargingStopped(pct))
            }
        }
        lastCharging = charging

        if (s.isOn(Integration.LOW_BATTERY)) {
            if (!charging && pct <= s.lowBatteryThreshold && !lowAlertShown && lastLevel > pct) {
                lowAlertShown = true
                IslandStore.showTransient(TransientEvent.LowBattery(pct), 4000)
            }
            if (charging && pct >= 100 && !fullAlertShown && lastLevel in 0..99) {
                fullAlertShown = true
                IslandStore.showTransient(TransientEvent.FullyCharged(pct), 4000)
            }
        }
        if (charging || pct > s.lowBatteryThreshold + 2) lowAlertShown = false
        if (!charging || pct < 97) fullAlertShown = false
        lastLevel = pct
    }

    companion object {
        /** Undocumented but long-standing broadcast; used only for the optional volume HUD. */
        private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"

        private val INTERESTING_DEVICES = buildSet {
            add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
            add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            add(AudioDeviceInfo.TYPE_USB_HEADSET)
            if (Build.VERSION.SDK_INT >= 31) {
                add(AudioDeviceInfo.TYPE_BLE_HEADSET)
                add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
            }
        }
    }
}

/** Latest battery reading, for the idle "battery" mode and quick panel. */
object BatteryState {
    val level = kotlinx.coroutines.flow.MutableStateFlow(-1)
    val charging = kotlinx.coroutines.flow.MutableStateFlow(false)
    val temperature = kotlinx.coroutines.flow.MutableStateFlow<Float?>(null)

    /**
     * Reads the sticky battery broadcast (no receiver needed) and updates the state.
     * Lets the settings app and a freshly started island show the real level immediately.
     */
    fun refresh(context: Context): Intent? {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level >= 0 && scale > 0) {
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = plugged != 0 &&
                (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
            val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                .takeIf { it != Int.MIN_VALUE }?.let { it / 10f }
            update(level * 100 / scale, charging, temp)
        }
        return intent
    }

    fun update(pct: Int, isCharging: Boolean, temp: Float?) {
        level.value = pct
        charging.value = isCharging
        temperature.value = temp
    }
}
