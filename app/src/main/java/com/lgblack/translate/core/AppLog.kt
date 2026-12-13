package com.lgblack.translate.core

import android.util.Log

/**
 * Thin logging facade so every module logs with a consistent "LGB/<module>" tag.
 * Filter in logcat with: adb logcat | grep LGB/.
 */
object AppLog {
    private const val PREFIX = "LGB/"

    fun d(module: String, msg: String) = Log.d(PREFIX + module, msg)
    fun i(module: String, msg: String) = Log.i(PREFIX + module, msg)
    fun w(module: String, msg: String, t: Throwable? = null) = Log.w(PREFIX + module, msg, t)
    fun e(module: String, msg: String, t: Throwable? = null) = Log.e(PREFIX + module, msg, t)
}
