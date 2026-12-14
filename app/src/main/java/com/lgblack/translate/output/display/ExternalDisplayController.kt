package com.lgblack.translate.output.display

import android.app.Activity
import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.lgblack.translate.core.AppLog
import com.lgblack.translate.output.SubtitleSnapshot
import com.lgblack.translate.subtitle.SubtitlePosition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shows subtitles full-screen on a secondary display (Android Presentation API): e.g. a TV
 * connected with Samsung Smart View / Miracast or a USB-C → HDMI adapter in a mode where Android
 * exposes it as a presentation display. In plain mirroring or Samsung DeX mode Android may not
 * offer a presentation display; then nothing is shown there and the tablet UI is unaffected.
 */
class ExternalDisplayController(private val activity: Activity) {
    private val displayManager = activity.getSystemService(DisplayManager::class.java)
    private var presentation: SubtitlePresentation? = null
    private var enabled = false
    private var last = SubtitleSnapshot()

    private val _displayName = MutableStateFlow<String?>(null)
    val activeDisplay: StateFlow<String?> = _displayName.asStateFlow()

    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = sync()
        override fun onDisplayRemoved(displayId: Int) = sync()
        override fun onDisplayChanged(displayId: Int) = sync()
    }

    fun onStart() = displayManager.registerDisplayListener(listener, Handler(Looper.getMainLooper())).also { sync() }

    fun onStop() {
        displayManager.unregisterDisplayListener(listener)
        dismiss()
    }

    fun setEnabled(value: Boolean) { enabled = value; sync() }

    fun show(snapshot: SubtitleSnapshot) {
        last = snapshot
        presentation?.render(snapshot)
    }

    private fun sync() {
        val target = if (enabled) displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull() else null
        val current = presentation
        if (current != null && (target == null || current.display.displayId != target.displayId)) dismiss()
        if (target != null && presentation == null && !activity.isFinishing) {
            try {
                presentation = SubtitlePresentation(activity, target).also { it.show(); it.render(last) }
                _displayName.value = target.name
                AppLog.i(TAG, "Presentation shown on '${target.name}' (${target.displayId})")
            } catch (e: WindowManager.InvalidDisplayException) {
                AppLog.w(TAG, "Display vanished", e); presentation = null
            }
        }
    }

    private fun dismiss() {
        presentation?.let { runCatching { it.dismiss() } }
        presentation = null
        _displayName.value = null
    }

    private companion object { const val TAG = "ExtDisplay" }
}

private class SubtitlePresentation(context: Context, display: Display) : Presentation(context, display) {
    private lateinit var root: FrameLayout
    private lateinit var box: LinearLayout
    private lateinit var src: TextView
    private lateinit var dst: TextView
    private lateinit var partial: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val d = context.resources.displayMetrics.density
        root = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }
        partial = TextView(context).apply {
            setTextColor(Color.parseColor("#7FF2C3")); setTypeface(null, Typeface.ITALIC); textSize = 22f
            gravity = Gravity.CENTER
        }
        root.addView(partial, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { topMargin = (24 * d).toInt() })
        src = TextView(context).apply { setTextColor(Color.parseColor("#9AA7A3")); gravity = Gravity.CENTER }
        dst = TextView(context).apply { setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER }
        box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * d).toInt(), (12 * d).toInt(), (24 * d).toInt(), (12 * d).toInt())
            addView(src); addView(dst)
        }
        root.addView(box, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        setContentView(root)
    }

    fun render(s: SubtitleSnapshot) {
        if (!::box.isInitialized) return
        partial.text = s.partial
        val has = s.source.isNotBlank() || s.translated.isNotBlank()
        box.visibility = if (has) View.VISIBLE else View.INVISIBLE
        src.visibility = if (s.style.showSource && s.source.isNotBlank()) View.VISIBLE else View.GONE
        src.text = s.source
        dst.text = s.translated
        // TV is viewed from further away than the tablet: scale fonts up.
        src.textSize = s.style.sourceFontSp * 1.4f
        dst.textSize = s.style.translatedFontSp * 1.4f
        box.setBackgroundColor(Color.argb((s.style.backgroundOpacity * 255).toInt(), 0, 0, 0))
        val lp = box.layoutParams as FrameLayout.LayoutParams
        lp.gravity = Gravity.CENTER_HORIZONTAL or when (s.style.position) {
            SubtitlePosition.TOP -> Gravity.TOP
            SubtitlePosition.CENTER -> Gravity.CENTER_VERTICAL
            SubtitlePosition.BOTTOM -> Gravity.BOTTOM
        }
        val m = (32 * context.resources.displayMetrics.density).toInt()
        lp.setMargins(m, m, m, m)
        box.layoutParams = lp
    }
}
