package com.example.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Immutable

enum class AudioRouteType(val shortLabel: String) {
    SPEAKER("SPK"),
    WIRED("WIRED"),
    USB("USB"),
    BLUETOOTH("BT")
}

@Immutable
data class AudioRouteInfo(
    val routeType: AudioRouteType = AudioRouteType.SPEAKER,
    val deviceName: String = "Built-in Speaker",
    val sampleRate: Int = 48000,
    val framesPerBurst: Int = 192,
    val supportedSampleRates: List<Int> = emptyList()
) {
    val isBluetooth: Boolean
        get() = routeType == AudioRouteType.BLUETOOTH

    val isUsbDac: Boolean
        get() = routeType == AudioRouteType.USB
}

/**
 * Pure classification logic for AudioDeviceInfo output descriptors (unit-testable).
 */
data class OutputDeviceDescriptor(
    val id: Int,
    val type: Int,
    val name: String,
    val supportedSampleRates: List<Int> = emptyList()
)

object AudioRouteClassifier {
    fun isBluetoothType(deviceType: Int): Boolean {
        if (deviceType == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            deviceType == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            deviceType == AudioDeviceInfo.TYPE_HEARING_AID
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (deviceType == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                deviceType == AudioDeviceInfo.TYPE_BLE_SPEAKER
            ) {
                return true
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            deviceType == AudioDeviceInfo.TYPE_BLE_BROADCAST
        ) {
            return true
        }
        return false
    }

    fun isWiredType(deviceType: Int): Boolean {
        return deviceType == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            deviceType == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            deviceType == AudioDeviceInfo.TYPE_LINE_ANALOG ||
            deviceType == AudioDeviceInfo.TYPE_AUX_LINE
    }

    fun isUsbType(deviceType: Int): Boolean {
        if (deviceType == AudioDeviceInfo.TYPE_USB_DEVICE ||
            deviceType == AudioDeviceInfo.TYPE_USB_ACCESSORY
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            deviceType == AudioDeviceInfo.TYPE_USB_HEADSET
        ) {
            return true
        }
        return false
    }

    /**
     * Picks the best real-time Bit-Perfect DAC sample rate supported by the USB-C device.
     * Prefers 96kHz/48kHz/44.1kHz native rates within safe DSP bounds (44.1kHz..96kHz).
     */
    fun selectBitPerfectSampleRate(supportedRates: List<Int>, fallbackRate: Int = 48000): Int {
        val valid = supportedRates.filter { it in 44100..96000 }.distinct()
        if (valid.isEmpty()) return fallbackRate.coerceIn(44100, 96000)
        if (fallbackRate in valid && fallbackRate >= 48000) return fallbackRate
        return when {
            48000 in valid -> 48000
            96000 in valid -> 96000
            88200 in valid -> 88200
            44100 in valid -> 44100
            else -> valid.maxOrNull() ?: fallbackRate.coerceIn(44100, 96000)
        }
    }

    /**
     * Resolves the active user-facing audio route category and name from available output devices.
     * Prioritizes USB-C DACs when connected so Bit-Perfect optimization targets the external DAC cleanly.
     */
    fun classify(
        outputs: List<OutputDeviceDescriptor>,
        sampleRate: Int,
        framesPerBurst: Int
    ): AudioRouteInfo {
        val usb = outputs.lastOrNull { isUsbType(it.type) }
        val wired = outputs.lastOrNull { isWiredType(it.type) }
        val bluetooth = outputs.lastOrNull { isBluetoothType(it.type) }

        return when {
            usb != null -> AudioRouteInfo(
                routeType = AudioRouteType.USB,
                deviceName = usb.name.ifBlank { "USB-C DAC Audio" },
                sampleRate = sampleRate,
                framesPerBurst = framesPerBurst,
                supportedSampleRates = usb.supportedSampleRates.filter { it in 8000..192000 }.distinct().sorted()
            )
            wired != null -> AudioRouteInfo(
                routeType = AudioRouteType.WIRED,
                deviceName = wired.name.ifBlank { "Wired Headphones" },
                sampleRate = sampleRate,
                framesPerBurst = framesPerBurst,
                supportedSampleRates = wired.supportedSampleRates.filter { it in 8000..192000 }.distinct().sorted()
            )
            bluetooth != null -> AudioRouteInfo(
                routeType = AudioRouteType.BLUETOOTH,
                deviceName = bluetooth.name.ifBlank { "Bluetooth Audio" },
                sampleRate = sampleRate,
                framesPerBurst = framesPerBurst,
                supportedSampleRates = bluetooth.supportedSampleRates.filter { it in 8000..192000 }.distinct().sorted()
            )
            else -> AudioRouteInfo(
                routeType = AudioRouteType.SPEAKER,
                deviceName = "Built-in Speaker",
                sampleRate = sampleRate,
                framesPerBurst = framesPerBurst
            )
        }
    }
}

/**
 * Monitors headphone plug/unplug and Bluetooth audio route switches using AudioManager.AudioDeviceCallback.
 * Provides hardware sampleRate/framesPerBurst and triggers background stream reopen on route transitions.
 */
class AudioRouteMonitor(
    context: Context,
    private val onRouteChanged: (AudioRouteInfo, shouldReopenStream: Boolean) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastSignature: String? = null
    private var isRegistered = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            handleDeviceInventoryUpdate(addedDevices)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            handleDeviceInventoryUpdate(removedDevices)
        }
    }

    private fun handleDeviceInventoryUpdate(changedDevices: Array<out AudioDeviceInfo>?) {
        val relevantSinkChange = changedDevices?.any { it.isSink } ?: true
        val info = queryCurrentRoute()
        val sig = buildSignature(info)

        val hadPrevious = (lastSignature != null)
        val changed = (sig != lastSignature)
        lastSignature = sig

        // AudioDeviceCallback invokes onAudioDevicesAdded immediately upon registration for existing devices;
        // only reopen the native stream when an actual route change occurs after initial registration.
        val shouldReopen = hadPrevious && relevantSinkChange && changed
        if (!hadPrevious || changed || relevantSinkChange) {
            onRouteChanged(info, shouldReopen)
        }
    }

    fun queryHardwareConfig(): Pair<Int, Int> {
        val rateStr = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
        val burstStr = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
        val sampleRate = rateStr?.toIntOrNull()?.takeIf { it in 8000..192000 } ?: 48000
        val framesPerBurst = burstStr?.toIntOrNull()?.takeIf { it in 16..8192 } ?: 192
        return sampleRate to framesPerBurst
    }

    fun queryCurrentRoute(): AudioRouteInfo {
        val (rate, burst) = queryHardwareConfig()
        val rawDevices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val descriptors = rawDevices?.map { dev ->
            OutputDeviceDescriptor(
                id = dev.id,
                type = dev.type,
                name = dev.productName?.toString()?.trim().orEmpty(),
                supportedSampleRates = dev.sampleRates?.toList().orEmpty()
            )
        }.orEmpty()

        return AudioRouteClassifier.classify(descriptors, rate, burst)
    }

    private fun buildSignature(info: AudioRouteInfo): String {
        val deviceIds = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.filter {
                AudioRouteClassifier.isBluetoothType(it.type) ||
                    AudioRouteClassifier.isWiredType(it.type) ||
                    AudioRouteClassifier.isUsbType(it.type)
            }
            ?.joinToString(",") { "${it.type}:${it.id}" }
            .orEmpty()
        return "${info.routeType.name}|${info.sampleRate}|${info.framesPerBurst}|$deviceIds"
    }

    fun start(): AudioRouteInfo {
        val initial = queryCurrentRoute()
        lastSignature = buildSignature(initial)
        if (!isRegistered) {
            audioManager?.registerAudioDeviceCallback(deviceCallback, mainHandler)
            isRegistered = true
        }
        return initial
    }

    fun stop() {
        if (isRegistered) {
            audioManager?.unregisterAudioDeviceCallback(deviceCallback)
            isRegistered = false
        }
    }
}
