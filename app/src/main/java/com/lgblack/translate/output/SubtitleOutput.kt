package com.lgblack.translate.output

import com.lgblack.translate.subtitle.SubtitleStyle

/**
 * What every subtitle output (tablet, external display, TV browser) shows at a given moment.
 * [seq] increases on every change so receivers can ignore stale updates.
 */
data class SubtitleSnapshot(
    val seq: Long = 0,
    val source: String = "",
    val translated: String = "",
    val partial: String = "",
    val style: SubtitleStyle = SubtitleStyle(),
) {
    fun toJson(): String = buildString {
        append('{')
        append("\"seq\":").append(seq).append(',')
        append("\"source\":").append(jsonString(source)).append(',')
        append("\"translated\":").append(jsonString(translated)).append(',')
        append("\"partial\":").append(jsonString(partial)).append(',')
        append("\"sourceSize\":").append(style.sourceFontSp).append(',')
        append("\"translatedSize\":").append(style.translatedFontSp).append(',')
        append("\"bgOpacity\":").append(style.backgroundOpacity).append(',')
        append("\"position\":").append(jsonString(style.position.name.lowercase())).append(',')
        append("\"showSource\":").append(style.showSource)
        append('}')
    }

    companion object {
        fun jsonString(s: String): String = buildString {
            append('"')
            for (ch in s) when {
                ch == '"' -> append("\\\"")
                ch == '\\' -> append("\\\\")
                ch == '\n' -> append("\\n")
                ch == '\r' -> append("\\r")
                ch == '\t' -> append("\\t")
                ch < ' ' || ch == ' ' || ch == ' ' -> append("\\u%04x".format(ch.code))
                else -> append(ch)
            }
            append('"')
        }
    }
}
