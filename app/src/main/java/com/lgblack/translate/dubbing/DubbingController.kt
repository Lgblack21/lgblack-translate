package com.lgblack.translate.dubbing

import com.lgblack.translate.core.AppLog
import com.lgblack.translate.settings.DubbingSettings
import com.lgblack.translate.subtitle.SubtitleHistoryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Speaks each new translated subtitle line when dubbing is enabled (Milestone 5) and tells the
 * speech recogniser when to stop listening so the tablet microphone does not transcribe the dub.
 */
class DubbingController(
    private val engine: AndroidTtsDubbingEngine,
    private val history: SubtitleHistoryRepository,
    settings: Flow<DubbingSettings>,
    private val scope: CoroutineScope,
    private val policy: DubbingQueuePolicy = DubbingQueuePolicy(),
) {
    private var current = DubbingSettings()

    /** True while the dub plays (+300 ms tail) and the user wants recognition muted meanwhile. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val muteRecognition: StateFlow<Boolean> = combine(engine.speaking, settings) { speaking, s ->
        speaking && s.enabled && s.muteRecognitionWhileSpeaking
    }.distinctUntilChanged().flatMapLatest { muted ->
        flow { if (!muted) delay(300); emit(muted) }
    }.stateIn(scope, SharingStarted.Eagerly, false)

    init {
        scope.launch {
            settings.collect { s ->
                val wasEnabled = current.enabled
                current = s
                engine.duckOtherAudio = s.duckOtherAudio
                engine.configure(s.voiceName, s.speechRate, s.pitch)
                if (s.enabled && !wasEnabled) {
                    policy.markSeen(history.lines.value.map { it.id }) // don't read out old history
                    AppLog.i("Dubbing", "Enabled")
                }
                if (!s.enabled && wasEnabled) engine.stop()
            }
        }
        scope.launch {
            engine.state.collect { if (it is TtsState.Ready) engine.configure(current.voiceName, current.speechRate, current.pitch) }
        }
        scope.launch {
            history.lines.collect { lines ->
                if (!current.enabled) return@collect
                // Oldest first so several lines arriving together are spoken in order.
                for (line in lines.take(5).asReversed()) {
                    // Wait for the cloud translation (or its fallback) so the better text is spoken once.
                    if (line.translationFailed || line.awaitingCloud) continue
                    when (val d = policy.decide(line.id, line.translated, line.timestampMillis,
                        System.currentTimeMillis(), engine.pendingCount)) {
                        is DubbingQueuePolicy.Decision.Speak -> engine.speak(d.text, line.id, d.flush)
                        DubbingQueuePolicy.Decision.Skip -> Unit
                    }
                }
            }
        }
    }

    fun test(text: String = "Halo! Ini suara dubbing LGBlack Translate.") = engine.speak(text, "test-${System.nanoTime()}", true)
}
