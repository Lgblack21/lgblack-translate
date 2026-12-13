package com.lgblack.translate.audio

import android.media.AudioDeviceInfo

/** UI/domain view of an Android audio input device. */
data class AudioInputDevice(
    val id: Int,
    val type: Int,
    val name: String,
    val kind: Kind,
    val address: String,
) {
    enum class Kind { BUILT_IN_MIC, USB, WIRED_HEADSET, BLUETOOTH, HDMI, OTHER }

    val label: String
        get() = when (kind) {
            Kind.BUILT_IN_MIC -> "Mikrofon bawaan" + if (address.isNotBlank()) " ($address)" else ""
            Kind.USB -> "USB Audio · $name"
            Kind.WIRED_HEADSET -> "Headset kabel · $name"
            Kind.BLUETOOTH -> "Bluetooth · $name"
            Kind.HDMI -> "HDMI · $name"
            Kind.OTHER -> name
        }

    companion object {
        fun kindOf(type: Int): Kind = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> Kind.BUILT_IN_MIC
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> Kind.USB
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> Kind.WIRED_HEADSET
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> Kind.BLUETOOTH
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_HDMI_EARC -> Kind.HDMI
            else -> Kind.OTHER
        }

        fun from(info: AudioDeviceInfo) = AudioInputDevice(
            id = info.id,
            type = info.type,
            name = info.productName?.toString().orEmpty().ifBlank { "Perangkat #${info.id}" },
            kind = kindOf(info.type),
            address = info.address.orEmpty(),
        )
    }
}
