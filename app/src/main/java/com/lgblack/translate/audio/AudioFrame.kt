package com.lgblack.translate.audio

/**
 * One block of captured PCM audio plus its measured level.
 *
 * [pcm] is a fresh copy owned by the receiver; it is safe to keep it in a buffer.
 */
class AudioFrame(
    val pcm: ShortArray,
    val sampleRateHz: Int,
    val timestampNanos: Long,
    val level: AudioLevel,
    val isSpeech: Boolean,
) {
    /** Same timing, all-zero samples (keeps the recogniser's clock running while muted). */
    fun silenced() = AudioFrame(ShortArray(pcm.size), sampleRateHz, timestampNanos, AudioLevel.SILENT, false)
}
