package com.lgblack.translate

import android.content.Context
import com.lgblack.translate.audio.AudioCaptureEngine
import com.lgblack.translate.audio.AudioDeviceRepository
import com.lgblack.translate.hardware.UsbDeviceScanner
import com.lgblack.translate.models.AsrModelManager
import com.lgblack.translate.session.TranslationSessionController
import com.lgblack.translate.settings.SettingsRepository
import com.lgblack.translate.subtitle.SubtitleHistoryRepository
import com.lgblack.translate.translation.MlKitTranslationEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency container (single instance per process). */
class AppContainer(context: Context) {
    private val app = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = SettingsRepository(app)
    val audioDevices = AudioDeviceRepository(app)
    val audioEngine = AudioCaptureEngine(app)
    val usbScanner = UsbDeviceScanner(app)
    val history = SubtitleHistoryRepository()
    val asrModels = AsrModelManager(app.filesDir, scope = appScope)
    val translator = MlKitTranslationEngine()
    val session = TranslationSessionController(audioEngine, audioDevices, asrModels, translator, history, appScope)

    init {
        appScope.launch { translator.refreshModelState() }
    }
}
