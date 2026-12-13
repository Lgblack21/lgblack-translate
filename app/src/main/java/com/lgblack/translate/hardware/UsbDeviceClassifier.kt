package com.lgblack.translate.hardware

/**
 * Classifies a USB device from its interface classes (pure logic, unit-tested).
 *
 * USB class codes: 0x01 = Audio (UAC), 0x0E = Video (UVC).
 * A real HDMI capture card exposes a UVC video interface (and usually a UAC audio
 * interface). A plain "HDMI to USB-C" display cable exposes neither — it is an output
 * adapter, not a capture device — so it will never be reported as a capture card.
 */
object UsbDeviceClassifier {
    const val CLASS_AUDIO = 0x01
    const val CLASS_HID = 0x03
    const val CLASS_MASS_STORAGE = 0x08
    const val CLASS_HUB = 0x09
    const val CLASS_VIDEO = 0x0E
    const val CLASS_MISC = 0xEF

    const val SUBCLASS_AUDIO_STREAMING = 0x02
    const val SUBCLASS_VIDEO_STREAMING = 0x02

    data class Interface(val clazz: Int, val subclass: Int)

    enum class Category { CAPTURE_CARD_AV, VIDEO_UVC, AUDIO_UAC, STORAGE, HID, HUB, OTHER }

    fun classify(deviceClass: Int, interfaces: List<Interface>): Category {
        val hasVideo = interfaces.any { it.clazz == CLASS_VIDEO } || deviceClass == CLASS_VIDEO
        val hasAudio = interfaces.any { it.clazz == CLASS_AUDIO } || deviceClass == CLASS_AUDIO
        return when {
            hasVideo && hasAudio -> Category.CAPTURE_CARD_AV
            hasVideo -> Category.VIDEO_UVC
            hasAudio -> Category.AUDIO_UAC
            deviceClass == CLASS_HUB || interfaces.any { it.clazz == CLASS_HUB } -> Category.HUB
            interfaces.any { it.clazz == CLASS_MASS_STORAGE } -> Category.STORAGE
            interfaces.any { it.clazz == CLASS_HID } -> Category.HID
            else -> Category.OTHER
        }
    }

    /** Whether the audio part can feed speech recognition (has an audio *streaming* interface). */
    fun hasAudioStreaming(interfaces: List<Interface>): Boolean =
        interfaces.any { it.clazz == CLASS_AUDIO && it.subclass == SUBCLASS_AUDIO_STREAMING }

    fun hasVideoStreaming(interfaces: List<Interface>): Boolean =
        interfaces.any { it.clazz == CLASS_VIDEO && it.subclass == SUBCLASS_VIDEO_STREAMING }
}
