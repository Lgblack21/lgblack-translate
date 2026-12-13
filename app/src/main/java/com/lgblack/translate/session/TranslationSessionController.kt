package com.lgblack.translate.session

import android.media.AudioDeviceInfo
import com.lgblack.translate.audio.AudioCaptureEngine
import com.lgblack.translate.audio.AudioDeviceRepository
import com.lgblack.translate.audio.AudioInputDevice
import com.lgblack.translate.core.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App-wide owner of the live translation session, shared by Home and Live Translate.
 *
 * Milestone 1 scope: audio capture + input selection. Milestone 2 plugs a
 * SpeechRecognitionEngine and TranslationEngine onto [AudioCaptureEngine.frames] here.
 */
class TranslationSessionController(
    val audioEngine: AudioCaptureEngine,
    val audioDevices: AudioDeviceRepository,
) {
    /** null = automatic (Android default, normally the built-in microphone). */
    private val _selectedInputId = MutableStateFlow<Int?>(null)
    val selectedInputId: StateFlow<Int?> = _selectedInputId.asStateFlow()

    fun selectInput(device: AudioInputDevice?) {
        _selectedInputId.value = device?.id
        AppLog.i(TAG, "Input selected: ${device?.label ?: "automatic"}")
        if (audioEngine.isRunning) start() // re-route immediately
    }

    fun start() {
        val id = _selectedInputId.value
        val info: AudioDeviceInfo? = id?.let(audioDevices::findInfo)
        if (id != null && info == null) {
            AppLog.w(TAG, "Selected input $id is gone; falling back to automatic")
            _selectedInputId.value = null
        }
        audioEngine.start(info)
    }

    fun stop() = audioEngine.stop()

    fun toggle() = if (audioEngine.isRunning) stop() else start()

    private companion object { const val TAG = "Session" }
}
