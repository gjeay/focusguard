package app.focusguard.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.focusguard.MainActivity
import app.focusguard.R
import app.focusguard.data.BlocklistRepository
import app.focusguard.data.RuleRepository
import app.focusguard.data.UsageRepository
import app.focusguard.data.UsageSlotEntity
import app.focusguard.rules.Condition
import app.focusguard.rules.Rule
import app.focusguard.rules.RuleEngine
import app.focusguard.rules.RuleUsage
import app.focusguard.rules.Slot
import app.focusguard.rules.Totals
import app.focusguard.rules.VisitCounter
import app.focusguard.web.Browsers
import app.focusguard.web.Domains
import dagger.hilt.android.AndroidEntryPoint
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sees which app is in front (and, in browsers, which website), counts usage time, and shows the
 * block screen when a rule applies. Runs fully on the phone, offline. Only the app name and the
 * website host are read: never page content.
 */
@AndroidEntryPoint
class FocusAccessibilityService : AccessibilityService() {

    @Inject lateinit var repository: RuleRepository
    @Inject lateinit var usageRepository: UsageRepository
    @Inject lateinit var blocklist: BlocklistRepository
    @Inject lateinit var liveUsage: LiveUsage

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var rules: List<Rule> = emptyList()
    private var ignored: Set<String> = emptySet()
    private var overlay: BlockOverlay? = null
    private lateinit var cooldowns: CooldownStore

    private var currentPackage: String? = null
    /** Package of the last window event, used when the window list is not available. */
    private var lastEventPackage: String? = null
    /** App shown in a picture-in-picture window (mini player), if any. */
    private var pipPackage: String? = null
    private var lastPipPause = 0L
    /** Website open in the current browser, null outside browsers or when unknown. */
    private var currentHost: String? = null
    private var hostInAdultList = false
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    /** Time per rule (app + its websites together): budgets, opens, sessions. */
    private val ruleTime = VisitCounter<Long>()
    /** Time per app ("app:<package>") or website ("web:<domain>"): analytics. */
    private val itemTime = VisitCounter<String>()
    private var usageLoaded = false
    /** Rules blocking what is in front: time on the block screen is not counted. */
    private var blockedRuleIds: Set<Long> = emptySet()
    private val lastWarning = HashMap<Long, LocalDateTime>()

    private var lastUrlRead = 0L
    private var trailingUrlRead: Job? = null

    /** Only to react at once; the real state is read in [userPresent] (some phones skip these broadcasts). */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            tick()
            if (intent.action == Intent.ACTION_SCREEN_OFF) scope.launch { flushUsage() }
        }
    }

    /** Screen on and unlocked: only then is time counted. */
    private fun userPresent(): Boolean = power.isInteractive && !keyguard.isKeyguardLocked

    override fun onServiceConnected() {
        super.onServiceConnected()
        ignored = ignoredPackages()
        cooldowns = CooldownStore(this)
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
        startStatusNotification()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        scope.launch {
            loadTodayUsage()
            usageLoaded = true
            repository.observeRules().collect {
                rules = it
                tick()
            }
        }
        // Counting and schedules: every few seconds while the phone is in use, rarely otherwise.
        scope.launch {
            while (isActive) {
                delay(if (userPresent()) TICK_IN_USE_MS else TICK_IDLE_MS)
                tick()
            }
        }
        scope.launch {
            while (isActive) {
                delay(FLUSH_EVERY_MS)
                flushUsage()
            }
        }
        scope.launch { blocklist.refreshIfStale() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            tick()
            return
        }
        val pkg = event.packageName?.toString() ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                // Only a hint: system pop-ups also send these. tick() checks which window really has focus.
                val ownOther = pkg == packageName && event.className?.toString() != MainActivity::class.java.name
                if (pkg !in ignored && !ownOther) lastEventPackage = pkg
                tick()
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (pkg == currentPackage && Browsers.isBrowser(pkg)) onBrowserChanged(pkg)
            }
        }
    }

    /**
     * The app in front = the focused application window. Window events alone are not reliable:
     * OxygenOS system windows send them too, which made the counter pause.
     */
    private class Front(val focused: String?, val pictureInPicture: String?)

    /**
     * The focused app window, plus a picture-in-picture window (YouTube mini player…) if there is one.
     * Null when the window list is not available. [Front.focused] is null when that window cannot be
     * read (e.g. some full-screen videos): then the last known app is kept.
     */
    private fun readWindows(): Front? = try {
        val appWindows = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        if (appWindows.isEmpty()) {
            null
        } else {
            val pip = appWindows.firstOrNull { it.isInPictureInPictureMode }
            val normal = appWindows.filter { !it.isInPictureInPictureMode }
            val focused = normal.firstOrNull { it.isFocused } ?: normal.firstOrNull { it.isActive }
            Front(focused?.root?.packageName?.toString(), pip?.root?.packageName?.toString())
        }
    } catch (e: RuntimeException) {
        null
    }

    /** Updates [currentPackage] and [pipPackage]; returns true when the app in front changed. */
    private fun refreshForeground(): Boolean {
        val front = readWindows()
        pipPackage = front?.pictureInPicture?.takeIf { it !in ignored }
        // Window events are only used when the window list is not available at all.
        val pkg = (if (front == null) lastEventPackage else front.focused) ?: return false
        if (pkg in ignored || pkg == currentPackage) return false
        currentPackage = pkg
        currentHost = null
        hostInAdultList = false
        return true
    }

    /**
     * Content events come in bursts. Read the address bar right away (at most every
     * [URL_MIN_GAP_MS]) and once more at the end of the burst, so the final address is never missed.
     */
    private fun onBrowserChanged(pkg: String) {
        if (SystemClock.uptimeMillis() - lastUrlRead >= URL_MIN_GAP_MS) readUrlNow(pkg)
        if (trailingUrlRead?.isActive != true) {
            trailingUrlRead = scope.launch {
                delay(URL_MIN_GAP_MS)
                if (pkg == currentPackage) readUrlNow(pkg)
            }
        }
    }

    private fun readUrlNow(pkg: String) {
        lastUrlRead = SystemClock.uptimeMillis()
        val host = when (val bar = readAddressBar(pkg)) {
            // A non-address text (new tab hint, search page) means no website.
            is AddressBar.Shown -> Domains.hostOf(bar.text)
            // Typing in the bar, or bar hidden while scrolling / in full screen: keep the last site.
            AddressBar.Editing, AddressBar.NotFound -> return
        }
        if (host == currentHost) return
        currentHost = host
        hostInAdultList = false
        if (host != null && rules.any { it.enabled && it.group.adultList }) {
            scope.launch {
                val listed = blocklist.contains(host)
                if (currentHost == host && listed) {
                    hostInAdultList = true
                    tick()
                }
            }
        }
        tick()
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

    /** Counts time, then shows or hides the block screen. Called on every change and on a timer. */
    private fun tick() {
        if (!usageLoaded) return
        if (refreshForeground()) {
            currentPackage?.takeIf { Browsers.isBrowser(it) }?.let { browser ->
                // Read the address bar right after this tick (not inside it).
                scope.launch { onBrowserChanged(browser) }
            }
        }
        val now = LocalDateTime.now()
        val present = userPresent()
        val pkg = currentPackage.takeIf { present }
        val host = currentHost.takeIf { pkg != null }
        // A mini player of another app counts as used too (watching a video in picture-in-picture).
        val pip = pipPackage.takeIf { present && it != pkg }

        val matching = if (pkg == null) emptySet() else matchingRules(pkg, host, hostInAdultList)
        val matchingPip = if (pip == null) emptySet() else matchingRules(pip, null, false)
        ruleTime.update((matching + matchingPip) - blockedRuleIds, now)
        val item = when {
            pkg == null || blockedRuleIds.any { it in matching } -> null
            host != null -> "web:$host"
            else -> "app:$pkg"
        }
        val pipItem = pip?.takeIf { blockedRuleIds.none { it in matchingPip } }?.let { "app:$it" }
        itemTime.update(setOfNotNull(item, pipItem), now)

        val block = if (pkg == null) null else RuleEngine.blockFor(pkg, host, now, rules, hostInAdultList) { usageOf(it, now) }
        val pipBlock = if (pip == null) null else RuleEngine.blockFor(pip, null, now, rules) { usageOf(it, now) }
        blockedRuleIds = (if (block != null) matching else emptySet()) + (if (pipBlock != null) matchingPip else emptySet())

        for (b in listOfNotNull(block, pipBlock)) {
            if (b.reason is Condition.SessionLimit && cooldowns.get(b.rule.id)?.isAfter(now) != true) {
                cooldowns.set(b.rule.id, b.until)
                ruleTime.endSession(b.rule.id)
            }
        }
        if (block != null) overlay?.show(block, now) else overlay?.hide()
        // The block screen cannot cover a mini player usefully: pause its video or music instead.
        if (pipBlock != null) pausePictureInPicture(pipBlock.rule.name)
        if (block == null) warnIfAlmostOut(matching + matchingPip, now)
        liveUsage.publish(rules.filter { it.hasTimeLimits }.associate { it.id to usageOf(it, now) })
    }

    private fun matchingRules(pkg: String, host: String?, inAdultList: Boolean): Set<Long> =
        rules.filter { it.enabled && RuleEngine.matches(it, pkg, host, inAdultList) }.map { it.id }.toSet()

    /** Sends "pause" to the app playing media (no extra permission needed), at most every 10 s. */
    private fun pausePictureInPicture(ruleName: String) {
        val nowMs = SystemClock.uptimeMillis()
        if (nowMs - lastPipPause < PIP_PAUSE_EVERY_MS) return
        lastPipPause = nowMs
        val audio = getSystemService(AudioManager::class.java) ?: return
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
        Toast.makeText(this, getString(R.string.pip_paused, ruleName), Toast.LENGTH_LONG).show()
    }

    private fun usageOf(rule: Rule, now: LocalDateTime): RuleUsage {
        val today = ruleTime.dayTotals(rule.id, now.toLocalDate())
        return RuleUsage(
            secondsToday = today.seconds,
            opensToday = today.opens,
            sessionSeconds = ruleTime.sessionSeconds(rule.id, now),
            inSession = ruleTime.isActive(rule.id),
            cooldownUntil = cooldowns.get(rule.id),
        )
    }

    /** "1 minute left" once, when a daily budget or a session is about to run out. */
    private fun warnIfAlmostOut(matching: Set<Long>, now: LocalDateTime) {
        for (rule in rules) {
            if (rule.id !in matching) continue
            val left = RuleEngine.secondsLeft(rule, usageOf(rule, now)) ?: continue
            if (left !in 1..WARN_AT_SECONDS) continue
            val last = lastWarning[rule.id]
            if (last != null && Duration.between(last, now).toMinutes() < 5) continue
            lastWarning[rule.id] = now
            Toast.makeText(this, getString(R.string.warning_one_minute, rule.name), Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun loadTodayUsage() {
        val today = LocalDate.now()
        runCatching { usageRepository.forDay(today) }.getOrDefault(emptyList()).forEach { row ->
            val totals = Totals(row.seconds * 1000, row.opens)
            if (row.kind == UsageRepository.KIND_RULE) {
                row.item.toLongOrNull()?.let { ruleTime.restore(Slot(it, today, row.hour), totals) }
            } else {
                itemTime.restore(Slot("${row.kind}:${row.item}", today, row.hour), totals)
            }
        }
    }

    private suspend fun flushUsage() {
        val rows = ruleTime.takeDirty().map { (slot, t) ->
            UsageSlotEntity(UsageRepository.KIND_RULE, slot.key.toString(), slot.date.toString(), slot.hour, t.seconds, t.opens)
        } + itemTime.takeDirty().map { (slot, t) ->
            val (kind, item) = slot.key.split(":", limit = 2)
            UsageSlotEntity(kind, item, slot.date.toString(), slot.hour, t.seconds, t.opens)
        }
        if (rows.isNotEmpty()) runCatching { usageRepository.save(rows) }
        val yesterday = LocalDate.now().minusDays(1)
        ruleTime.forgetBefore(yesterday)
        itemTime.forgetBefore(yesterday)
    }

    /** Persistent notification: makes OxygenOS much less likely to stop FocusGuard. */
    private fun startStatusNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setOngoing(true)
            .setContentIntent(open)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        } catch (e: Exception) {
            // Blocking still works without it; the notification only helps against battery killers.
            Log.w(TAG, "Could not start the status notification", e)
        }
    }

    /**
     * Windows that are not "the app in front": our own block screen, the notification shade, keyboards.
     * Ignoring them keeps the block screen up while they appear.
     */
    private fun ignoredPackages(): Set<String> {
        val keyboards = getSystemService(InputMethodManager::class.java)
            ?.enabledInputMethodList?.map { it.packageName }.orEmpty()
        return setOf("com.android.systemui") + keyboards
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        overlay?.hide()
        // Save the last minutes before stopping.
        scope.launch { withContext(NonCancellable) { flushUsage() } }
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "FocusGuard"
        const val TICK_IN_USE_MS = 5_000L
        const val TICK_IDLE_MS = 15_000L
        const val FLUSH_EVERY_MS = 30_000L
        const val URL_MIN_GAP_MS = 150L
        const val WARN_AT_SECONDS = 60L
        const val PIP_PAUSE_EVERY_MS = 10_000L
        const val CHANNEL_ID = "status"
        const val NOTIFICATION_ID = 1
    }
}
