package app.focusguard.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import app.focusguard.R
import app.focusguard.rules.Block
import app.focusguard.ui.describeReason
import app.focusguard.ui.describeUntil
import java.time.LocalDateTime

/**
 * Full-screen block screen drawn above the blocked app (TYPE_ACCESSIBILITY_OVERLAY needs no extra permission).
 * Not focusable: the back gesture still reaches the browser, so going back leaves a blocked page.
 * Plain Android views: Compose needs a lifecycle owner that a service window does not have.
 */
class BlockOverlay(
    private val service: AccessibilityService,
    private val onGoBack: () -> Unit,
    private val onGoHome: (website: Boolean) -> Unit,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val context = ContextThemeWrapper(service, android.R.style.Theme_DeviceDefault)
    private var root: LinearLayout? = null
    private var title: TextView? = null
    private var ruleName: TextView? = null
    private var detail: TextView? = null
    private var backButton: Button? = null
    private var showingWebsite = false

    fun show(block: Block, now: LocalDateTime) {
        if (root == null) {
            val view = buildView()
            windowManager.addView(view, layoutParams())
            root = view
        }
        showingWebsite = block.website != null
        val appName = service.getString(R.string.app_name)
        title?.text = service.getString(
            if (showingWebsite) R.string.block_title_site else R.string.block_title_app,
            appName,
        )
        ruleName?.text = block.rule.name
        detail?.text = listOfNotNull(
            block.website,
            describeReason(service, block.reason),
            describeUntil(service, block.until, now),
        ).joinToString("\n")
        backButton?.visibility = if (showingWebsite) View.VISIBLE else View.GONE
    }

    fun hide() {
        root?.let { windowManager.removeView(it) }
        root = null
    }

    private fun buildView(): LinearLayout {
        val dp = service.resources.displayMetrics.density
        fun px(value: Int) = (value * dp).toInt()

        val titleView = TextView(context).apply {
            setTextColor(0xDDFFFFFF.toInt())
            textSize = 18f
            gravity = Gravity.CENTER
        }
        val ruleView = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, px(8), 0, 0)
        }
        val detailView = TextView(context).apply {
            setTextColor(0xDDFFFFFF.toInt())
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, px(12), 0, px(32))
        }
        val back = Button(context).apply {
            text = service.getString(R.string.block_go_back)
            setOnClickListener { onGoBack() }
        }
        val home = Button(context).apply {
            text = service.getString(R.string.block_go_home)
            setOnClickListener { onGoHome(showingWebsite) }
        }
        title = titleView
        ruleName = ruleView
        detail = detailView
        backButton = back
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF167D3E.toInt()) // brand green of the logo
            setPadding(px(32), px(32), px(32), px(32))
            addView(titleView)
            addView(ruleView)
            addView(detailView)
            addView(back, LinearLayout.LayoutParams(px(220), WRAP_CONTENT).apply { bottomMargin = px(8) })
            addView(home, LinearLayout.LayoutParams(px(220), WRAP_CONTENT))
        }
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        MATCH_PARENT,
        MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.OPAQUE,
    )
}
