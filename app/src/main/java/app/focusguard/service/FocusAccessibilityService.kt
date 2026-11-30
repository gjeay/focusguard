package app.focusguard.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import app.focusguard.data.RuleRepository
import app.focusguard.rules.Rule
import app.focusguard.rules.RuleEngine
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Sees which app is in front and shows the block screen when a rule applies.
 * Runs fully on the phone, offline. Website detection comes in M3.
 */
@AndroidEntryPoint
class FocusAccessibilityService : AccessibilityService() {

    @Inject lateinit var repository: RuleRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var rules: List<Rule> = emptyList()
    private var currentPackage: String? = null
    private var ignored: Set<String> = emptySet()
    private var overlay: BlockOverlay? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        ignored = ignoredPackages()
        overlay = BlockOverlay(this) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            overlay?.hide()
        }
        scope.launch {
            repository.observeRules().collect {
                rules = it
                check()
            }
        }
        // A schedule can start (or end) while the app stays open: re-check regularly.
        scope.launch {
            while (isActive) {
                delay(CHECK_EVERY_MS)
                check()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in ignored) return
        currentPackage = pkg
        check()
    }

    private fun check() {
        val pkg = currentPackage ?: return
        val now = LocalDateTime.now()
        val block = RuleEngine.blockFor(pkg, now, rules)
        if (block != null) overlay?.show(block, now) else overlay?.hide()
    }

    /**
     * Windows that are not "the app in front": our own block screen, the notification shade, keyboards.
     * Ignoring them keeps the block screen up while they appear.
     */
    private fun ignoredPackages(): Set<String> {
        val keyboards = getSystemService(InputMethodManager::class.java)
            ?.enabledInputMethodList?.map { it.packageName }.orEmpty()
        return setOf(packageName, "com.android.systemui") + keyboards
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scope.cancel()
        overlay?.hide()
        super.onDestroy()
    }

    private companion object {
        const val CHECK_EVERY_MS = 30_000L
    }
}
