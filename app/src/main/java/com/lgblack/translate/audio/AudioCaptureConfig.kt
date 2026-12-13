package com.lgblack.translate.audio

import android.media.AudioFormat
import android.media.MediaRecorder

/**
 * Capture format used across the pipeline: 16 kHz, mono, signed 16-bit PCM.
 * This is the format most streaming speech-recognition APIs expect, so no resampling
 * is needed before upload in Milestone 2.
 */
data class AudioCaptureConfig(
    val sampleRateHz: Int = 16_000,
    val channelMask: Int = AudioFormat.CHANNEL_IN_MONO,
    val encoding: Int = AudioFormat.ENCODING_PCM_16BIT,
    /** Duration of one frame delivered to consumers (meter, VAD, future ASR uploader). */
    val frameDurationMs: Int = 20,
    /**
     * VOICE_RECOGNITION gives a clean, un-AGC'd signal tuned for ASR and lets us enable
     * NoiseSuppressor separately. Good default for listening to TV speakers.
     */
    val audioSource: Int = MediaRecorder.AudioSource.VOICE_RECOGNITION,
    val enableNoiseSuppressor: Boolean = true,
) {
    val samplesPerFrame: Int get() = sampleRateHz * frameDurationMs / 1000
}
