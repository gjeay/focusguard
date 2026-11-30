package app.focusguard.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import app.focusguard.data.RuleRepository
import app.focusguard.rules.Rule
import app.focusguard.rules.RuleEngine
import app.focusguard.web.Browsers
import app.focusguard.web.Domains
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Sees which app is in front (and, in browsers, which website) and shows the block screen
 * when a rule applies. Runs fully on the phone, offline. Only the app name and the website
 * host are read: never page content.
 */
@AndroidEntryPoint
class FocusAccessibilityService : AccessibilityService() {

    @Inject lateinit var repository: RuleRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var rules: List<Rule> = emptyList()
    private var currentPackage: String? = null
    /** Website open in the current browser, null outside browsers or when unknown. */
    private var currentHost: String? = null
    private var urlJob: Job? = null
    private var ignored: Set<String> = emptySet()
    private var overlay: BlockOverlay? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        ignored = ignoredPackages()
        overlay = BlockOverlay(
            service = this,
            // The overlay is not focusable, so "back" goes to the browser and leaves the page.
            onGoBack = { performGlobalAction(GLOBAL_ACTION_BACK) },
            onGoHome = { website ->
                // Leave the blocked page first, so the browser does not reopen on it.
                if (website) performGlobalAction(GLOBAL_ACTION_BACK)
                performGlobalAction(GLOBAL_ACTION_HOME)
                overlay?.hide()
            },
        )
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
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (pkg in ignored) return
                if (pkg != currentPackage) {
                    currentPackage = pkg
                    currentHost = null
                }
                check()
                if (Browsers.isBrowser(pkg)) readUrlSoon(pkg)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (pkg == currentPackage && Browsers.isBrowser(pkg)) readUrlSoon(pkg)
            }
        }
    }

    /** Content events come in bursts: read the address bar at most once per [URL_READ_DELAY_MS]. */
    private fun readUrlSoon(pkg: String) {
        if (urlJob?.isActive == true) return
        urlJob = scope.launch {
            delay(URL_READ_DELAY_MS)
            if (pkg != currentPackage) return@launch
            when (val bar = readAddressBar(pkg)) {
                // A non-address text (new tab hint, search page) means no website: clear it.
                is AddressBar.Shown -> currentHost = Domains.hostOf(bar.text)
                // Typing in the bar, or bar hidden while scrolling / in full screen: keep the last site.
                AddressBar.Editing, AddressBar.NotFound -> Unit
            }
            check()
        }
    }

    private sealed interface AddressBar {
        data class Shown(val text: String) : AddressBar
        data object Editing : AddressBar
        data object NotFound : AddressBar
    }

    private fun readAddressBar(pkg: String): AddressBar {
        val ids = Browsers.addressBarIds[pkg] ?: return AddressBar.NotFound
        val root = rootInActiveWindow ?: return AddressBar.NotFound
        if (root.packageName?.toString() != pkg) return AddressBar.NotFound
        for (id in ids) {
            val node = root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").firstOrNull() ?: continue
            if (node.isFocused) return AddressBar.Editing
            return AddressBar.Shown(node.text?.toString().orEmpty())
        }
        return AddressBar.NotFound
    }

    private fun check() {
        val pkg = currentPackage ?: return
        val now = LocalDateTime.now()
        val block = RuleEngine.blockFor(pkg, currentHost, now, rules)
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
        const val URL_READ_DELAY_MS = 300L
    }
}
