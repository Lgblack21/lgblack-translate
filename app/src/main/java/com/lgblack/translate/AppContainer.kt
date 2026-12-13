package com.lgblack.translate

import android.content.Context
import com.lgblack.translate.audio.AudioCaptureEngine
import com.lgblack.translate.audio.AudioDeviceRepository
import com.lgblack.translate.hardware.UsbDeviceScanner
import com.lgblack.translate.session.TranslationSessionController
import com.lgblack.translate.settings.SettingsRepository
import com.lgblack.translate.subtitle.SubtitleHistoryRepository

/** Manual dependency container (single instance per process). */
class AppContainer(context: Context) {
    private val app = context.applicationContext

    val settings = SettingsRepository(app)
    val audioDevices = AudioDeviceRepository(app)
    val audioEngine = AudioCaptureEngine(app)
    val usbScanner = UsbDeviceScanner(app)
    val history = SubtitleHistoryRepository()
    val session = TranslationSessionController(audioEngine, audioDevices)
}
