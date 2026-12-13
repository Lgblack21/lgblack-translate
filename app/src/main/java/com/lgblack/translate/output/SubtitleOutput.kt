package com.lgblack.translate.output

import com.lgblack.translate.subtitle.SubtitleLine

/**
 * A destination that renders subtitles in addition to the tablet screen (Milestone 4):
 * an Android Presentation on a second display, or a browser page on a smart TV fed over
 * WebSocket. NOT IMPLEMENTED YET.
 */
interface SubtitleOutput {
    val id: String
    val displayName: String
    suspend fun show(line: SubtitleLine)
    suspend fun clear()
}
