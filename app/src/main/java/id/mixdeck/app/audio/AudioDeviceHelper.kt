package id.mixdeck.app.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import id.mixdeck.app.model.AudioDeviceItem

object AudioDeviceHelper {
    fun listInputDevices(context: Context): List<AudioDeviceItem> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val list = mutableListOf(AudioDeviceItem(0, "System Default Mic", "Auto", false))
        am.getDevices(AudioManager.GET_DEVICES_INPUTS).forEach { dev ->
            if (isRelevantAudioType(dev.type)) {
                val (label, isUsb) = describeType(dev.type, isInput = true)
                val name = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: label
                list.add(AudioDeviceItem(dev.id, name, label, isUsb))
            }
        }
        return list.distinctBy { it.id }
    }

    fun listOutputDevices(context: Context): List<AudioDeviceItem> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val list = mutableListOf(AudioDeviceItem(0, "System Default Output", "Auto", false))
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).forEach { dev ->
            if (isRelevantAudioType(dev.type)) {
                val (label, isUsb) = describeType(dev.type, isInput = false)
                val name = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: label
                list.add(AudioDeviceItem(dev.id, name, label, isUsb))
            }
        }
        return list.distinctBy { it.id }
    }

    fun isBluetoothOutputActive(context: Context, selectedDeviceId: Int): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        if (selectedDeviceId > 0) {
            val match = outputs.firstOrNull { it.id == selectedDeviceId }
            return match != null && isBluetoothType(match.type)
        }
        val hasWiredOrUsb = outputs.any { isWiredOrUsbType(it.type) }
        return !hasWiredOrUsb && outputs.any { isBluetoothType(it.type) }
    }

    fun readNativeAudioProperties(context: Context): Pair<Int, Int> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val sr = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
            ?.toIntOrNull()?.coerceIn(8000, 192000) ?: 48000
        val burst = am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
            ?.toIntOrNull()?.coerceIn(32, 4096) ?: 192
        return sr to burst
    }

    fun registerCallback(context: Context, onChanged: () -> Unit): AudioDeviceCallback {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = onChanged()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = onChanged()
        }
        am.registerAudioDeviceCallback(cb, null)
        return cb
    }

    fun unregisterCallback(context: Context, cb: AudioDeviceCallback?) {
        if (cb == null) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching { am.unregisterAudioDeviceCallback(cb) }
    }

    private fun isBluetoothType(type: Int): Boolean {
        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        ) {
            return true
        }
        return false
    }

    private fun isWiredOrUsbType(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> true
        else -> false
    }

    private fun isRelevantAudioType(type: Int): Boolean {
        if (isBluetoothType(type)) return true
        return when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> true
            else -> false
        }
    }

    private fun describeType(type: Int, isInput: Boolean): Pair<String, Boolean> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        ) {
            return "Bluetooth LE" to false
        }
        return when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Internal Mic" to false
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker" to false
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece" to false
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> (if (isInput) "Wired Mic" else "Wired Headset") to false
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Headphones" to false
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO" to false
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP" to false
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB OTG" to true
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Line" to false
            else -> "Audio" to false
        }
    }
}
