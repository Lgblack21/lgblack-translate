package com.lgblack.translate.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceActivityDetectorTest {

    @Test fun backgroundNoiseIsNotSpeech() {
        val vad = VoiceActivityDetector()
        repeat(200) { assertFalse(vad.process(-58f + (it % 3))) }
    }

    @Test fun loudBurstAfterNoiseIsSpeech() {
        val vad = VoiceActivityDetector()
        repeat(100) { vad.process(-60f) }
        vad.process(-25f)
        assertTrue(vad.process(-25f)) // attack = 2 frames
    }

    @Test fun singleClickDoesNotTrigger() {
        val vad = VoiceActivityDetector()
        repeat(100) { vad.process(-60f) }
        assertFalse(vad.process(-20f))
        assertFalse(vad.process(-60f))
    }

    @Test fun hangoverBridgesShortPausesThenReleases() {
        val vad = VoiceActivityDetector(hangoverFrames = 5)
        repeat(100) { vad.process(-60f) }
        repeat(10) { vad.process(-25f) }
        repeat(5) { assertTrue("pause should be bridged", vad.process(-60f)) }
        assertFalse(vad.process(-60f))
    }

    @Test fun noiseFloorStaysLowDuringNaturalSpeech() {
        val vad = VoiceActivityDetector()
        repeat(100) { vad.process(-60f) }
        val before = vad.noiseFloorDb
        // 10 s of speech: 400 ms phrases separated by 100 ms pauses.
        repeat(100) {
            repeat(20) { vad.process(-25f) }
            repeat(5) { assertTrue("short pause stays speech", vad.process(-60f)) }
        }
        assertTrue(vad.noiseFloorDb < before + 3f)
        assertTrue(vad.isSpeech)
    }

    @Test fun adaptsToLouderRoom() {
        val vad = VoiceActivityDetector()
        // Steady fan noise at -40 dBFS for 10 s eventually becomes the floor, not speech.
        repeat(500) { vad.process(-40f) }
        assertFalse(vad.process(-40f))
        // ...and real speech on top of that noise is still detected.
        vad.process(-20f)
        assertTrue(vad.process(-20f))
    }
}
