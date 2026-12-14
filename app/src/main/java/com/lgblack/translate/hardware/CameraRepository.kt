package com.lgblack.translate.hardware

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.os.Handler
import android.os.Looper
import com.lgblack.translate.core.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CameraOption(val id: String, val facing: Facing) {
    enum class Facing { BACK, FRONT, EXTERNAL }

    val label: String
        get() = when (facing) {
            Facing.BACK -> "Kamera belakang"
            Facing.FRONT -> "Kamera depan"
            Facing.EXTERNAL -> "Kamera USB / capture card (#$id)"
        }
}

/**
 * Lists cameras through Camera2, including EXTERNAL ones. On Android, a UVC HDMI capture card
 * appears here only if the device's camera HAL supports external USB cameras
 * (feature android.hardware.camera.external). If it does not, the card can still provide
 * audio (USB Audio Class) but its video cannot be read by this app.
 */
class CameraRepository(context: Context) {
    private val manager = context.getSystemService(CameraManager::class.java)
    val externalCameraSupported: Boolean =
        context.packageManager.hasSystemFeature("android.hardware.camera.external")

    private val _cameras = MutableStateFlow<List<CameraOption>>(emptyList())
    val cameras: StateFlow<List<CameraOption>> = _cameras.asStateFlow()

    private val callback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(cameraId: String) = refresh()
        override fun onCameraUnavailable(cameraId: String) = refresh()
    }

    init {
        refresh()
        manager.registerAvailabilityCallback(callback, Handler(Looper.getMainLooper()))
    }

    fun refresh() {
        _cameras.value = try {
            manager.cameraIdList.mapNotNull { id ->
                val facing = when (manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)) {
                    CameraMetadata.LENS_FACING_BACK -> CameraOption.Facing.BACK
                    CameraMetadata.LENS_FACING_FRONT -> CameraOption.Facing.FRONT
                    CameraMetadata.LENS_FACING_EXTERNAL -> CameraOption.Facing.EXTERNAL
                    else -> return@mapNotNull null
                }
                CameraOption(id, facing)
            }.sortedBy { it.facing.ordinal }
        } catch (e: Exception) {
            AppLog.e("Cameras", "Camera enumeration failed", e)
            emptyList()
        }
    }
}
