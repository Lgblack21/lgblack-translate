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
import com.lgblack.translate.settings.AppSettings
import com.lgblack.translate.translation.MlKitTranslationEngine
import com.lgblack.translate.translation.cloud.CloudTranslationRefiner
import com.lgblack.translate.translation.cloud.CloudUsageStore
import com.lgblack.translate.translation.cloud.CloudUsageSummary
import com.lgblack.translate.translation.cloud.HttpGatewayClient
import com.lgblack.translate.subtitle.autoHide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
    private val currentSettings = settings.settings.stateIn(appScope, SharingStarted.Eagerly, AppSettings())
    val cloudUsageStore = CloudUsageStore(app)
    /** Cloud cost so far and the estimated remaining Claude balance. */
    val cloudUsage = cloudUsageStore.summary.stateIn(appScope, SharingStarted.Eagerly, CloudUsageSummary())
    val gateway = HttpGatewayClient(
        baseUrl = { currentSettings.value.gatewayUrl },
        appToken = { currentSettings.value.cloud.appToken },
        onUsage = { cloudUsageStore.record(it) },
    )
    /** Optional Claude Haiku upgrade of ML Kit translations (off by default). */
    val cloud = CloudTranslationRefiner(
        history, gateway, settings.settings.map { it.cloud }, settings.settings.map { it.gatewayUrl }, appScope,
    )
    val ttsEngine = AndroidTtsDubbingEngine(app)
    val dubbing = DubbingController(ttsEngine, history, settings.settings.map { it.dubbing }, appScope)
    val session = TranslationSessionController(
        audioEngine, audioDevices, asrModels, translator, history, appScope, dubbing.muteRecognition,
        cloudPending = cloud::shouldRefine,
    )
    /** Subtitle lines visible right now (newest first): history minus lines whose time is up. */
    val onScreen = history.lines
        .autoHide(settings.settings.map { it.subtitleStyle.autoHideSeconds })
        .stateIn(appScope, SharingStarted.Eagerly, emptyList())
    val outputs = OutputManager(onScreen, session.pipeline, settings.settings, appScope)
    val cameras = CameraRepository(app)
    val ocr = OcrController(app, MlKitOcrEngine(), translator, history, appScope, cloud::shouldRefine)

    init {
        appScope.launch { translator.refreshModelState() }
    }
}
