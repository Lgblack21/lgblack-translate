package com.lgblack.translate.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrLogicTest {
    private fun line(text: String, top: Int, left: Int = 100, h: Int = 40) = OcrLine(text, Box(left, top, left + 600, top + h))
    private fun result(vararg lines: OcrLine) =
        OcrResult(lines.map { OcrTextBlock(it.text, it.box, listOf(it)) }, 1920, 1080, 10)

    @Test fun extractsOnlySubtitleRegionInReadingOrder() {
        val r = result(
            line("HP 120/300", 20),                   // HUD at the top: ignored
            line("to the boat!", 960, left = 500),    // second line of the subtitle
            line("Run, Ellie! Get", 900, left = 400), // first line
            line("x", 1000),                          // noise: too few letters
        )
        assertEquals("Run, Ellie! Get to the boat!", SubtitleRegionExtractor.extract(r, regionTop = 0.55f))
    }

    @Test fun tinyTextIgnored() {
        val r = result(line("small caption text", 900, h = 10))
        assertEquals("", SubtitleRegionExtractor.extract(r, 0.55f))
    }

    @Test fun regionTopZeroReadsWholeFrame() {
        val r = result(line("Main Menu", 50))
        assertEquals("Main Menu", SubtitleRegionExtractor.extract(r, 0f))
    }

    @Test fun trackerNeedsStableFramesAndDedups() {
        val t = OcrSubtitleTracker(stableFrames = 2)
        assertNull(t.offer("We need to go now"))                  // first sighting
        assertEquals("We need to go now", t.offer("We need to go now"))
        assertNull(t.offer("We need to go n0w"))                  // OCR wobble of the same subtitle
        assertNull(t.offer("We need to go now"))
        assertNull(t.offer("Where is the key?"))                  // new subtitle, first frame
        assertEquals("Where is the key?", t.offer("Where is the key?"))
    }

    @Test fun trackerKeepsMostCompleteReading() {
        val t = OcrSubtitleTracker(stableFrames = 2)
        t.offer("Get to the boa")
        assertEquals("Get to the boat!", t.offer("Get to the boat!"))
    }

    @Test fun sameSubtitleAfterGapIsNewEvent() {
        val t = OcrSubtitleTracker(stableFrames = 2)
        t.offer("Yes."); t.offer("Yes sir"); t.offer("Yes sir")
        t.offer("") // subtitle disappeared
        t.offer("Yes sir")
        assertEquals("Yes sir", t.offer("Yes sir"))
    }

    @Test fun similarity() {
        assertEquals(1f, OcrSubtitleTracker.similarity("Hello, World!", "hello world"), 0.001f)
        assertTrue(OcrSubtitleTracker.similarity("We need to go now", "We need to go n0w") > 0.9f)
        assertTrue(OcrSubtitleTracker.similarity("We need to go now", "Where is the key") < 0.5f)
        assertEquals(0f, OcrSubtitleTracker.similarity("abc", ""), 0f)
    }
}
