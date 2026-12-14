package com.lgblack.translate.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lgblack.translate.core.AppLog

enum class MicPermissionStatus { GRANTED, NOT_REQUESTED, DENIED, PERMANENTLY_DENIED }

@Stable
class MicPermissionState internal constructor(
    private val context: Context,
    private val launch: () -> Unit,
) {
    var status by mutableStateOf(MicPermissionStatus.NOT_REQUESTED)
        internal set
    internal var onGrantedOnce: (() -> Unit)? = null

    val isGranted get() = status == MicPermissionStatus.GRANTED

    /** Runs [onGranted] now if permitted, otherwise asks and runs it after the user allows. */
    fun withPermission(onGranted: () -> Unit) {
        if (isGranted) onGranted() else {
            onGrantedOnce = onGranted
            launch()
        }
    }

    fun openAppSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    internal fun refresh(requestedBefore: Boolean) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        status = when {
            granted -> MicPermissionStatus.GRANTED
            !requestedBefore -> MicPermissionStatus.NOT_REQUESTED
            context.findActivity()?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == true ->
                MicPermissionStatus.DENIED
            else -> MicPermissionStatus.PERMANENTLY_DENIED
        }
    }
}

@Composable
fun rememberMicPermissionState(): MicPermissionState {
    val context = LocalContext.current
    var requested by remember { mutableStateOf(false) }
    var state: MicPermissionState? = null
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        AppLog.i("Permission", "RECORD_AUDIO granted=$granted")
        requested = true
        state?.refresh(requestedBefore = true)
        if (granted) state?.onGrantedOnce?.invoke()
        state?.onGrantedOnce = null
    }
    state = remember { MicPermissionState(context) { launcher.launch(Manifest.permission.RECORD_AUDIO) } }
    // Re-check when returning from system settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { state.refresh(requested) }
    return state
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
