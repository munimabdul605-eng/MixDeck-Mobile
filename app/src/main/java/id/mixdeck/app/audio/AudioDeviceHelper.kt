package id.mixdeck.app.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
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

    private fun isRelevantAudioType(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_MIC,
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> true
        else -> false
    }

    private fun describeType(type: Int, isInput: Boolean): Pair<String, Boolean> = when (type) {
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
