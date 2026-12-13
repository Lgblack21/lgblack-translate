package com.lgblack.translate.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.audiofx.NoiseSuppressor
import androidx.core.content.ContextCompat
import com.lgblack.translate.core.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Lifecycle of the capture engine, observed by the UI. */
sealed interface CaptureState {
    data object Idle : CaptureState
    data object Starting : CaptureState
    data class Running(
        /** Device Android actually routed the recording to (may differ from the requested one). */
        val routedDevice: AudioInputDevice?,
        val requestedDevice: AudioInputDevice?,
        val noiseSuppression: Boolean,
        val startedAtMillis: Long,
    ) : CaptureState
    data class Error(val message: String) : CaptureState
}

/**
 * Captures PCM16 mono audio with [AudioRecord] on a background coroutine.
 *
 * Outputs:
 *  - [state]  : lifecycle (idle / running / error)
 *  - [level]  : latest frame level for meters (conflated, UI-friendly)
 *  - [frames] : every frame for downstream consumers (speech recognition in Milestone 2).
 *               Buffered with DROP_OLDEST so a slow consumer can never stall capture.
 */
class AudioCaptureEngine(
    private val context: Context,
    private val config: AudioCaptureConfig = AudioCaptureConfig(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null

    private val _state = MutableStateFlow<CaptureState>(CaptureState.Idle)
    val state: StateFlow<CaptureState> = _state.asStateFlow()

    private val _level = MutableStateFlow(AudioLevel.SILENT)
    val level: StateFlow<AudioLevel> = _level.asStateFlow()

    private val _speech = MutableStateFlow(false)
    val speechDetected: StateFlow<Boolean> = _speech.asStateFlow()

    private val _frames = MutableSharedFlow<AudioFrame>(
        extraBufferCapacity = 250, // ~5 s of 20 ms frames
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val frames: SharedFlow<AudioFrame> = _frames.asSharedFlow()

    val isRunning: Boolean get() = captureJob?.isActive == true

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Start capturing. [preferredDevice] = null lets Android choose (normally the built-in mic).
     * Safe to call while running: the current capture is stopped first.
     */
    fun start(preferredDevice: AudioDeviceInfo?) {
        val previous = captureJob
        stop()
        if (!hasPermission()) {
            _state.value = CaptureState.Error("Izin mikrofon belum diberikan.")
            AppLog.w(TAG, "start() refused: RECORD_AUDIO not granted")
            return
        }
        _state.value = CaptureState.Starting
        captureJob = scope.launch {
            // Make sure the previous AudioRecord is fully released before opening a new one.
            previous?.join()
            captureLoop(preferredDevice)
        }
    }

    fun stop() {
        val job = captureJob ?: return
        captureJob = null
        job.cancel()
        _level.value = AudioLevel.SILENT
        _speech.value = false
        if (_state.value !is CaptureState.Error) _state.value = CaptureState.Idle
        AppLog.i(TAG, "Capture stop requested")
    }

    @SuppressLint("MissingPermission") // Checked in start(); SecurityException handled below.
    private suspend fun captureLoop(preferredDevice: AudioDeviceInfo?) {
        val minBuffer = AudioRecord.getMinBufferSize(config.sampleRateHz, config.channelMask, config.encoding)
        if (minBuffer <= 0) {
            fail("Format audio 16 kHz mono tidak didukung perangkat ini (kode $minBuffer).")
            return
        }
        val frameBytes = config.samplesPerFrame * 2
        val bufferBytes = maxOf(minBuffer * 2, frameBytes * 10)

        val record = try {
            AudioRecord.Builder()
                .setAudioSource(config.audioSource)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(config.sampleRateHz)
                        .setChannelMask(config.channelMask)
                        .setEncoding(config.encoding)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .build()
        } catch (e: SecurityException) {
            fail("Izin mikrofon ditolak oleh sistem.", e); return
        } catch (e: Exception) {
            fail("Gagal membuat AudioRecord: ${e.message}", e); return
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            fail("Mikrofon tidak dapat diinisialisasi. Mungkin sedang dipakai aplikasi lain.")
            return
        }

        if (preferredDevice != null && !record.setPreferredDevice(preferredDevice)) {
            AppLog.w(TAG, "setPreferredDevice(${preferredDevice.productName}) rejected; using default route")
        }

        val suppressor = if (config.enableNoiseSuppressor && NoiseSuppressor.isAvailable()) {
            runCatching { NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true } }
                .onFailure { AppLog.w(TAG, "NoiseSuppressor unavailable", it) }
                .getOrNull()
        } else null

        val vad = VoiceActivityDetector()
        val buffer = ShortArray(config.samplesPerFrame)

        try {
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                fail("Perekaman tidak dimulai. Mikrofon mungkin sedang dipakai aplikasi lain.")
                return
            }
            val routed = record.routedDevice?.let(AudioInputDevice::from)
            _state.value = CaptureState.Running(
                routedDevice = routed,
                requestedDevice = preferredDevice?.let(AudioInputDevice::from),
                noiseSuppression = suppressor?.enabled == true,
                startedAtMillis = System.currentTimeMillis(),
            )
            AppLog.i(
                TAG,
                "Capture started: ${config.sampleRateHz} Hz mono PCM16, buffer=$bufferBytes B, " +
                    "routed=${routed?.label ?: "unknown"}, ns=${suppressor?.enabled == true}"
            )

            // read() blocks for at most one 20 ms frame, so cancellation is honoured promptly.
            while (currentCoroutineContext().isActive) {
                val read = record.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                if (read < 0) {
                    fail("Kesalahan membaca audio (kode $read). Perangkat input mungkin terlepas.")
                    break
                }
                if (read == 0) continue
                val level = AudioLevelMeter.measure(buffer, read)
                val speech = vad.process(level.rmsDbfs)
                _level.value = level
                _speech.value = speech
                _frames.tryEmit(
                    AudioFrame(
                        pcm = buffer.copyOf(read),
                        sampleRateHz = config.sampleRateHz,
                        timestampNanos = System.nanoTime(),
                        level = level,
                        isSpeech = speech,
                    )
                )
            }
        } catch (e: IllegalStateException) {
            fail("Perekaman gagal: ${e.message}", e)
        } finally {
            runCatching { record.stop() }
            suppressor?.release()
            record.release()
            AppLog.i(TAG, "AudioRecord released")
        }
    }

    private fun fail(message: String, t: Throwable? = null) {
        AppLog.e(TAG, message, t)
        _state.value = CaptureState.Error(message)
        _level.value = AudioLevel.SILENT
        _speech.value = false
    }

    /** Clears an error so the UI returns to idle. */
    fun clearError() {
        if (_state.value is CaptureState.Error) _state.value = CaptureState.Idle
    }

    private companion object { const val TAG = "AudioEngine" }
}
