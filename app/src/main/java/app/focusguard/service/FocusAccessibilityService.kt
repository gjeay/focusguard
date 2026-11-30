package app.focusguard.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Sees which app (and later which website) is in front.
 * M1: only declared, so the user can enable it during setup. Detection and blocking come in M2.
 */
class FocusAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // M2: foreground app detection + block overlay.
    }

    override fun onInterrupt() = Unit
}
