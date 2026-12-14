package com.lgblack.translate

import android.content.Context
import com.lgblack.translate.audio.AudioCaptureEngine
import com.lgblack.translate.audio.AudioDeviceRepository
import com.lgblack.translate.dubbing.AndroidTtsDubbingEngine
import com.lgblack.translate.dubbing.DubbingController
import com.lgblack.translate.hardware.CameraRepository
import com.lgblack.translate.output.OutputManager
import com.lgblack.translate.hardware.UsbDeviceScanner
import com.lgblack.translate.ocr.MlKitOcrEngine
import com.lgblack.translate.ocr.OcrController
import com.lgblack.translate.models.AsrModelManager
import com.lgblack.translate.session.TranslationSessionController
import com.lgblack.translate.settings.SettingsRepository
import com.lgblack.translate.subtitle.SubtitleHistoryRepository
import com.lgblack.translate.translation.MlKitTranslationEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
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
    val ttsEngine = AndroidTtsDubbingEngine(app)
    val dubbing = DubbingController(ttsEngine, history, settings.settings.map { it.dubbing }, appScope)
    val session = TranslationSessionController(
        audioEngine, audioDevices, asrModels, translator, history, appScope, dubbing.muteRecognition,
    )
    val outputs = OutputManager(history, session.pipeline, settings.settings, appScope)
    val cameras = CameraRepository(app)
    val ocr = OcrController(app, MlKitOcrEngine(), translator, history, appScope)

    init {
        appScope.launch { translator.refreshModelState() }
    }
}
