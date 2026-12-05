package app.focusguard.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focusguard.apps.AppCatalog
import app.focusguard.apps.AppInfo
import app.focusguard.data.AppSettings
import app.focusguard.data.BackgroundApps
import app.focusguard.data.StatsPrivacy
import app.focusguard.data.TargetRepository
import app.focusguard.data.UsageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StatsUi(
    val period: Period,
    /** 0 = the current day/week/month, -1 = the one before, ... (arrows above the chart). */
    val offset: Int,
    /** An older period has data: the left arrow is enabled. */
    val canGoBack: Boolean,
    val from: LocalDate,
    val to: LocalDate,
    /** Totals and chart: everything, one category, or the selected app only. */
    val summary: StatsSummary,
    /** The list: every app and website of the period (in the chosen category). */
    val items: List<ItemStat>,
    val filter: Category?,
    val selectedKey: String?,
    val trend: ItemTrend?,
    /** Items hidden from Stats that have usage in this period, to show them again. */
    val hiddenItems: List<String>,
    /** This period so far against the same stretch of the previous one (what [summary] shows). */
    val change: Change,
    /** Week and month views: average per day so far. */
    val dailyAverageSeconds: Long?,
    /** Days the average is based on. */
    val elapsedDays: Int,
    /** Screen-time targets for this view, worst app targets first. */
    val targets: List<TargetProgress>,
    /** Setting: background use added to totals, comparisons and targets. */
    val backgroundInTotals: Boolean,
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val usage: UsageRepository,
    private val catalog: AppCatalog,
    private val backgroundApps: BackgroundApps,
    private val privacy: StatsPrivacy,
    targetRepository: TargetRepository,
    settings: AppSettings,
) : ViewModel() {

    /** The user's changes to "count background use" (the rest follows the defaults). */
    val backgroundOverrides: StateFlow<Map<String, Boolean>> = backgroundApps.overrides

    fun isBackgroundCounted(packageName: String, overrides: Map<String, Boolean>): Boolean =
        BackgroundApps.isCounted(packageName, overrides)

    fun setBackgroundCounted(packageName: String, counted: Boolean) = backgroundApps.set(packageName, counted)

    val period = MutableStateFlow(Period.TODAY)
    /** 0 = current period, negative = that many periods back. */
    val offset = MutableStateFlow(0)

    /** Day / Week / Month: always opens on the current one. */
    fun setPeriod(p: Period) {
        period.value = p
        offset.value = 0
    }

    fun older() { offset.value -= 1 }

    fun newer() { if (offset.value < 0) offset.value += 1 }

    fun latest() { offset.value = 0 }
    /** null = all categories. */
    val filter = MutableStateFlow<Category?>(null)
    /** An app or website tapped in the list: the whole dashboard shows only it. */
    val selected = MutableStateFlow<String?>(null)

    /** Home screen apps and FocusGuard itself are not "screen time". */
    private val excluded: Set<String> =
        (catalog.homePackages() + catalog.ownPackage).map { "app:$it" }.toSet()

    private val today = LocalDate.now()

    /** Enough history for the item trends (this month, last month, the last 4 weeks)... */
    private val baseLoadFrom = minOf(today.withDayOfMonth(1).minusMonths(1), today.minusDays(27))

    private data class View(val period: Period, val offset: Int)

    private val view = combine(period, offset) { p, o -> View(p, o) }

    /** Long press in the list: blur the name, hide from Stats, or delete the history. */
    val blurred: StateFlow<Set<String>> = privacy.blurred

    fun setBlurred(key: String, on: Boolean) = privacy.setBlurred(key, on)

    fun setHidden(key: String, on: Boolean) {
        privacy.setHidden(key, on)
        if (on && selected.value == key) selected.value = null
    }

    fun deleteHistory(key: String) {
        if (selected.value == key) selected.value = null
        privacy.announceDeleted(key)
        viewModelScope.launch { usage.deleteItem(key) }
    }

    /** ...and for the period shown plus the one before it (comparison). */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val historyRows = view
        .map { v -> minOf(baseLoadFrom, PeriodNav.range(v.period, today, v.offset - 1).first) }
        .distinctUntilChanged()
        .flatMapLatest { from -> usage.observeItems(from, today) }

    private val rowsAndHidden = combine(historyRows, privacy.hidden) { rows, hidden -> rows to hidden }

    private data class Inputs(
        val mine: Map<String, Category>,
        val targets: List<ScreenTarget>,
        val backgroundInTotals: Boolean,
        val firstDay: LocalDate?,
    )

    /** Categories are read from the same table as Settings → App categories: a change on either side shows on both. */
    private val inputs = combine(
        usage.observeCategories(),
        targetRepository.observeTargets(),
        settings.backgroundInTotals,
        usage.observeFirstDay(),
    ) { mine, targets, bg, first ->
        Inputs(mine, targets, bg, first)
    }

    val stats: StateFlow<StatsUi?> = combine(
        rowsAndHidden,
        inputs,
        view,
        filter,
        selected,
    ) { (allRows, hidden), input, v, cat, key ->
        val p = v.period
        val past = v.offset < 0
        // Current period: stays on the day the screen was opened. Past period: counted in full.
        val anchor = PeriodNav.anchor(p, today, v.offset)
        val now = if (past) anchor.atTime(23, 59, 59)
        else LocalDateTime.now().let { if (it.toLocalDate() == today) it else today.atTime(23, 59, 59) }
        val counted = allRows.filter { it.key !in excluded }
        val rows = counted.filter { it.key !in hidden }
        val (from, to) = PeriodNav.range(p, today, v.offset)
        val hiddenItems = counted.filter { it.key in hidden && it.date in from..to }.map { it.key }.distinct().sorted()
        val categoryOf = { k: String -> Categories.of(k, input.mine) }
        val inCategory = if (cat == null) rows else rows.filter { categoryOf(it.key) == cat }
        val shown = if (key == null) inCategory else rows.filter { it.key == key }
        val bg = input.backgroundInTotals
        // Comparisons and targets: screen time only, unless the setting adds background use.
        fun totalled(list: List<UsageRow>) = if (bg) list else list.filter { !it.background }
        val summary = StatsCalculator.compute(shown, from, to, categoryOf, backgroundInTotals = bg)
        StatsUi(
            period = p,
            offset = v.offset,
            canGoBack = PeriodNav.canGoBack(p, today, v.offset, input.firstDay),
            from = from,
            to = to,
            summary = summary,
            items = StatsCalculator.compute(inCategory, from, to, categoryOf, backgroundInTotals = bg).items,
            filter = cat,
            selectedKey = key,
            trend = key?.let { k -> Trends.of(totalled(rows.filter { it.key == k }), today, rows.minOfOrNull { it.date }) },
            hiddenItems = hiddenItems,
            change = Comparisons.compare(totalled(shown), p, now, complete = past),
            dailyAverageSeconds = if (p == Period.TODAY) null else Comparisons.dailyAverage(summary.totalSeconds, p, anchor),
            elapsedDays = Comparisons.elapsedDays(p, anchor),
            targets = TargetsCalc.evaluate(input.targets, totalled(rows), p, anchor, categoryOf),
            backgroundInTotals = bg,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun select(key: String?) {
        selected.value = if (selected.value == key) null else key
    }

    fun setCategory(key: String, category: Category) {
        viewModelScope.launch { usage.setCategory(key, category) }
    }

    suspend fun appInfo(packageName: String): AppInfo? = catalog.appInfo(packageName)
}
