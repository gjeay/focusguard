package app.focusguard.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import app.focusguard.R
import app.focusguard.rules.Block
import app.focusguard.ui.describeUntil
import java.time.LocalDateTime

/**
 * Full-screen block screen drawn above the blocked app (TYPE_ACCESSIBILITY_OVERLAY needs no extra permission).
 * Plain Android views: Compose needs a lifecycle owner that a service window does not have.
 */
class BlockOverlay(
    private val service: AccessibilityService,
    private val onGoHome: () -> Unit,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val context = ContextThemeWrapper(service, android.R.style.Theme_DeviceDefault)
    private var root: LinearLayout? = null
    private var title: TextView? = null
    private var detail: TextView? = null

    fun show(block: Block, now: LocalDateTime) {
        if (root == null) {
            val view = buildView()
            windowManager.addView(view, layoutParams())
            root = view
        }
        title?.text = service.getString(R.string.block_title, block.rule.name)
        detail?.text = describeUntil(service, block.until, now)
    }

    fun hide() {
        root?.let { windowManager.removeView(it) }
        root = null
    }

    private fun buildView(): LinearLayout {
        val dp = service.resources.displayMetrics.density
        val titleView = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val detailView = TextView(context).apply {
            setTextColor(0xDDFFFFFF.toInt())
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(0, (12 * dp).toInt(), 0, (32 * dp).toInt())
        }
        val button = Button(context).apply {
            text = service.getString(R.string.block_go_home)
            setOnClickListener { onGoHome() }
        }
        title = titleView
        detail = detailView
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF1E5B4F.toInt())
            val pad = (32 * dp).toInt()
            setPadding(pad, pad, pad, pad)
            addView(titleView)
            addView(detailView)
            addView(button)
        }
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        MATCH_PARENT,
        MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.OPAQUE,
    )
}
