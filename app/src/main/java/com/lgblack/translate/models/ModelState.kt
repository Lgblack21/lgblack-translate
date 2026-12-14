package com.lgblack.translate.models

/** Install state of an on-device model, shown in the UI. */
sealed interface ModelState {
    data object Checking : ModelState
    data object NotInstalled : ModelState
    /** [progress] in 0..1, or null when the total size is unknown. */
    data class Downloading(val progress: Float?) : ModelState
    data object Ready : ModelState
    data class Error(val message: String) : ModelState
}
