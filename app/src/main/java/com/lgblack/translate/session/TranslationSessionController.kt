package com.lgblack.translate.session

import android.media.AudioDeviceInfo
import com.lgblack.translate.audio.AudioCaptureEngine
import com.lgblack.translate.audio.AudioDeviceRepository
import com.lgblack.translate.audio.AudioInputDevice
import com.lgblack.translate.audio.CaptureState
import com.lgblack.translate.core.AppLog
import com.lgblack.translate.models.AsrModelManager
import com.lgblack.translate.models.ModelState
import com.lgblack.translate.speech.StreamingTranscriber
import com.lgblack.translate.speech.sherpa.SherpaRecognizer
import com.lgblack.translate.subtitle.SubtitleHistoryRepository
import com.lgblack.translate.translation.MlKitTranslationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** State of the recognition + translation pipeline (audio capture has its own state). */
sealed interface PipelineState {
    data object Idle : PipelineState
    /** Audio runs (meter works) but subtitles need models first. */
    data object ModelsMissing : PipelineState
    data object LoadingModel : PipelineState
    data object Listening : PipelineState
    data class Error(val message: String) : PipelineState
}

/**
 * App-wide owner of the live translation session, shared by Home and Live Translate:
 * audio capture → offline ASR (sherpa-onnx) → offline translation (ML Kit) → subtitles.
 */
class TranslationSessionController(
    val audioEngine: AudioCaptureEngine,
    val audioDevices: AudioDeviceRepository,
    val asrModels: AsrModelManager,
    val translator: MlKitTranslationEngine,
    history: SubtitleHistoryRepository,
    private val scope: CoroutineScope,
    /** True while the Indonesian dub is playing: recognition hears silence instead of the mic. */
    private val recognitionMuted: StateFlow<Boolean> = MutableStateFlow(false),
    cloudPending: () -> Boolean = { false },
) {
    val pipeline = SubtitlePipeline(translator, history, cloudPending = cloudPending)

    private val _state = MutableStateFlow<PipelineState>(PipelineState.Idle)
    val state: StateFlow<PipelineState> = _state.asStateFlow()

    /** null = automatic (Android default, normally the built-in microphone). */
    private val _selectedInputId = MutableStateFlow<Int?>(null)
    val selectedInputId: StateFlow<Int?> = _selectedInputId.asStateFlow()

    private val asrDispatcher = Dispatchers.Default.limitedParallelism(1)
    private var recognizer: SherpaRecognizer? = null
    private var pipelineJob: Job? = null

    init {
        // Stop recognition if capture fails (e.g. USB input unplugged).
        scope.launch {
            audioEngine.state.collect { if (it is CaptureState.Error) stopPipeline() }
        }
    }

    fun selectInput(device: AudioInputDevice?) {
        _selectedInputId.value = device?.id
        AppLog.i(TAG, "Input selected: ${device?.label ?: "automatic"}")
        if (audioEngine.isRunning) start() // re-route immediately
    }

    fun modelsReady(): Boolean =
        asrModels.state.value == ModelState.Ready && translator.modelState.value == ModelState.Ready

    fun start() {
        stopPipeline()
        val id = _selectedInputId.value
        val info: AudioDeviceInfo? = id?.let(audioDevices::findInfo)
        if (id != null && info == null) {
            AppLog.w(TAG, "Selected input $id is gone; falling back to automatic")
            _selectedInputId.value = null
        }
        audioEngine.start(info)
        if (audioEngine.state.value is CaptureState.Error) return

        if (!modelsReady()) {
            _state.value = PipelineState.ModelsMissing
            return
        }
        pipelineJob = scope.launch {
            try {
                val rec = recognizer ?: run {
                    _state.value = PipelineState.LoadingModel
                    withContext(asrDispatcher) { SherpaRecognizer.load(asrModels) }.also { recognizer = it }
                }
                _state.value = PipelineState.Listening
                val transcriber = StreamingTranscriber(rec::openSession, asrDispatcher)
                val input = audioEngine.frames.map { if (recognitionMuted.value) it.silenced() else it }
                pipeline.run(transcriber.transcribe(input))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) { // includes UnsatisfiedLinkError from the native library
                AppLog.e(TAG, "Pipeline failed", t)
                _state.value = PipelineState.Error(t.message ?: t.javaClass.simpleName)
            }
        }
    }

    fun stop() {
        stopPipeline()
        audioEngine.stop()
    }

    fun toggle() = if (audioEngine.isRunning) stop() else start()

    private fun stopPipeline() {
        pipelineJob?.cancel()
        pipelineJob = null
        _state.value = PipelineState.Idle
    }

    private companion object { const val TAG = "Session" }
}
