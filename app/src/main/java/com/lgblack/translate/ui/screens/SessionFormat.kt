package com.lgblack.translate.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lgblack.translate.audio.CaptureState
import com.lgblack.translate.ui.components.StatusTone
import kotlinx.coroutines.delay

/** Ticking "mm:ss" since capture started, or null when not running. */
@Composable
fun rememberElapsed(state: CaptureState): String? {
    val startedAt = (state as? CaptureState.Running)?.startedAtMillis ?: return null
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val s = ((now - startedAt) / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

fun CaptureState.describe(): Pair<String, StatusTone> = when (this) {
    CaptureState.Idle -> "Berhenti" to StatusTone.IDLE
    CaptureState.Starting -> "Memulai…" to StatusTone.WARN
    is CaptureState.Running -> "Merekam · ${routedDevice?.label ?: "input default"}" to StatusTone.OK
    is CaptureState.Error -> "Error" to StatusTone.ERROR
}
