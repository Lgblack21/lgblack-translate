package com.lgblack.translate.hardware

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import com.lgblack.translate.core.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Snapshot of an attached USB device as shown on the Devices screen. */
data class UsbDeviceSummary(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val productName: String,
    val manufacturer: String,
    val category: UsbDeviceClassifier.Category,
    val hasAudioStreaming: Boolean,
    val hasVideoStreaming: Boolean,
) {
    val vidPid: String get() = "%04X:%04X".format(vendorId, productId)
}

/**
 * Enumerates USB devices via the USB Host API and tracks attach / detach broadcasts.
 *
 * Detection only: it reads descriptors the system already exposes and never opens the
 * device, so no USB permission dialog is needed here. Opening a UVC stream is Milestone 4.
 */
class UsbDeviceScanner(private val context: Context) {
    private val usbManager: UsbManager? = context.getSystemService(UsbManager::class.java)

    private val _devices = MutableStateFlow<List<UsbDeviceSummary>>(emptyList())
    val devices: StateFlow<List<UsbDeviceSummary>> = _devices.asStateFlow()

    val isUsbHostSupported: Boolean =
        usbManager != null && context.packageManager.hasSystemFeature("android.hardware.usb.host")

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            AppLog.i(TAG, "USB event: ${intent.action}")
            refresh()
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        // System broadcasts are delivered to non-exported receivers.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
    }

    fun refresh() {
        val list = try {
            usbManager?.deviceList?.values?.map(::summarize).orEmpty()
        } catch (e: Exception) {
            AppLog.e(TAG, "USB enumeration failed", e)
            emptyList()
        }
        list.forEach { AppLog.d(TAG, "USB ${it.vidPid} ${it.productName} → ${it.category}") }
        _devices.value = list
    }

    private fun summarize(device: UsbDevice): UsbDeviceSummary {
        val interfaces = (0 until device.interfaceCount).map {
            val i = device.getInterface(it)
            UsbDeviceClassifier.Interface(i.interfaceClass, i.interfaceSubclass)
        }
        return UsbDeviceSummary(
            deviceName = device.deviceName,
            vendorId = device.vendorId,
            productId = device.productId,
            // productName / manufacturerName can throw SecurityException without permission on some OEM builds.
            productName = runCatching { device.productName }.getOrNull() ?: "USB device",
            manufacturer = runCatching { device.manufacturerName }.getOrNull().orEmpty(),
            category = UsbDeviceClassifier.classify(device.deviceClass, interfaces),
            hasAudioStreaming = UsbDeviceClassifier.hasAudioStreaming(interfaces),
            hasVideoStreaming = UsbDeviceClassifier.hasVideoStreaming(interfaces),
        )
    }

    private companion object { const val TAG = "UsbScanner" }
}
