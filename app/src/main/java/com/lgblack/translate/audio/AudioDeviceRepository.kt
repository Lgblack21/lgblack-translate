package com.lgblack.translate.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.lgblack.translate.core.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lists audio *input* devices and keeps the list updated when USB / headset devices are
 * plugged in or removed (AudioDeviceCallback).
 *
 * USB Audio Class devices (e.g. an HDMI capture card that exposes a UAC audio interface)
 * show up here as TYPE_USB_DEVICE / TYPE_USB_HEADSET and can be selected with
 * AudioRecord.setPreferredDevice — no custom USB driver is required for audio.
 */
class AudioDeviceRepository(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val _inputs = MutableStateFlow(query())
    val inputs: StateFlow<List<AudioInputDevice>> = _inputs.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            added.filter { it.isSource }.forEach {
                AppLog.i(TAG, "Input added: type=${it.type} name=${it.productName}")
            }
            refresh()
        }

        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
            removed.filter { it.isSource }.forEach {
                AppLog.i(TAG, "Input removed: type=${it.type} name=${it.productName}")
            }
            refresh()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
    }

    fun refresh() {
        _inputs.value = query()
    }

    /** Returns the platform object for [id], or null if it was unplugged. */
    fun findInfo(id: Int): AudioDeviceInfo? =
        audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.id == id }

    private fun query(): List<AudioInputDevice> =
        audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .filter { it.type != AudioDeviceInfo.TYPE_TELEPHONY && it.type != AudioDeviceInfo.TYPE_REMOTE_SUBMIX }
            .map(AudioInputDevice::from)
            .sortedBy { it.kind.ordinal }

    private companion object { const val TAG = "AudioDevices" }
}
