package com.lgblack.translate.hardware

import com.lgblack.translate.hardware.UsbDeviceClassifier.Category
import com.lgblack.translate.hardware.UsbDeviceClassifier.Interface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbDeviceClassifierTest {
    private val videoControl = Interface(0x0E, 0x01)
    private val videoStreaming = Interface(0x0E, 0x02)
    private val audioControl = Interface(0x01, 0x01)
    private val audioStreaming = Interface(0x01, 0x02)

    @Test fun typicalHdmiCaptureCardIsAudioVideo() {
        // Composite device (class 0xEF / IAD) with UVC + UAC interfaces.
        val ifaces = listOf(videoControl, videoStreaming, audioControl, audioStreaming)
        assertEquals(Category.CAPTURE_CARD_AV, UsbDeviceClassifier.classify(0xEF, ifaces))
        assertTrue(UsbDeviceClassifier.hasVideoStreaming(ifaces))
        assertTrue(UsbDeviceClassifier.hasAudioStreaming(ifaces))
    }

    @Test fun webcamWithoutAudioIsVideoOnly() {
        assertEquals(Category.VIDEO_UVC, UsbDeviceClassifier.classify(0xEF, listOf(videoControl, videoStreaming)))
    }

    @Test fun usbMicIsAudio() {
        assertEquals(Category.AUDIO_UAC, UsbDeviceClassifier.classify(0x00, listOf(audioControl, audioStreaming)))
    }

    @Test fun audioControlOnlyHasNoStream() {
        assertFalse(UsbDeviceClassifier.hasAudioStreaming(listOf(audioControl)))
    }

    @Test fun hidAndStorageAndUnknown() {
        assertEquals(Category.HID, UsbDeviceClassifier.classify(0, listOf(Interface(0x03, 0))))
        assertEquals(Category.STORAGE, UsbDeviceClassifier.classify(0, listOf(Interface(0x08, 6))))
        assertEquals(Category.HUB, UsbDeviceClassifier.classify(0x09, emptyList()))
        // e.g. a USB-C → HDMI *output* adapter exposing only a billboard/vendor interface
        assertEquals(Category.OTHER, UsbDeviceClassifier.classify(0x11, listOf(Interface(0x11, 0))))
    }
}
