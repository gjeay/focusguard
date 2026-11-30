package app.focusguard.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focusguard.apps.AppCatalog
import app.focusguard.apps.AppInfo
import app.focusguard.data.BackgroundApps
import app.focusguard.data.StatsPrivacy
import app.focusguard.data.UsageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Period { TODAY, WEEK, MONTH }

data class StatsUi(
    val period: Period,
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
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val usage: UsageRepository,
    private val catalog: AppCatalog,
    private val backgroundApps: BackgroundApps,
    private val privacy: StatsPrivacy,
) : ViewModel() {

    /** The user's changes to "count background use" (the rest follows the defaults). */
    val backgroundOverrides: StateFlow<Map<String, Boolean>> = backgroundApps.overrides

    fun isBackgroundCounted(packageName: String, overrides: Map<String, Boolean>): Boolean =
        BackgroundApps.isCounted(packageName, overrides)

    fun setBackgroundCounted(packageName: String, counted: Boolean) = backgroundApps.set(packageName, counted)

    val period = MutableStateFlow(Period.TODAY)
    /** null = all categories. */
    val filter = MutableStateFlow<Category?>(null)
    /** An app or website tapped in the list: the whole dashboard shows only it. */
    val selected = MutableStateFlow<String?>(null)

    /** Home screen apps and FocusGuard itself are not "screen time". */
    private val excluded: Set<String> =
        (catalog.homePackages() + catalog.ownPackage).map { "app:$it" }.toSet()

    private val today = LocalDate.now()

    /** Enough history for every view: this month, last month, the last 4 weeks. */
    private val loadFrom = minOf(today.withDayOfMonth(1).minusMonths(1), today.minusDays(27))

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

    private val rowsAndHidden = combine(usage.observeItems(loadFrom, today), privacy.hidden) { rows, hidden -> rows to hidden }

    val stats: StateFlow<StatsUi?> = combine(
        rowsAndHidden,
        usage.observeCategories(),
        period,
        filter,
        selected,
    ) { (allRows, hidden), mine, p, cat, key ->
        val counted = allRows.filter { it.key !in excluded }
        val rows = counted.filter { it.key !in hidden }
        val (from, to) = range(p)
        val hiddenItems = counted.filter { it.key in hidden && it.date in from..to }.map { it.key }.distinct().sorted()
        val categoryOf = { k: String -> Categories.of(k, mine) }
        val inCategory = if (cat == null) rows else rows.filter { categoryOf(it.key) == cat }
        val shown = if (key == null) inCategory else rows.filter { it.key == key }
        StatsUi(
            period = p,
            from = from,
            to = to,
            summary = StatsCalculator.compute(shown, from, to, categoryOf),
            items = StatsCalculator.compute(inCategory, from, to, categoryOf).items,
            filter = cat,
            selectedKey = key,
            trend = key?.let { k -> Trends.of(rows.filter { it.key == k }, today, rows.minOfOrNull { it.date }) },
            hiddenItems = hiddenItems,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun range(p: Period): Pair<LocalDate, LocalDate> = when (p) {
        Period.TODAY -> today to today
        Period.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { it to it.plusDays(6) }
        Period.MONTH -> today.withDayOfMonth(1).let { it to it.plusMonths(1).minusDays(1) }
    }

    fun select(key: String?) {
        selected.value = if (selected.value == key) null else key
    }

    fun setCategory(key: String, category: Category) {
        viewModelScope.launch { usage.setCategory(key, category) }
    }

    suspend fun appInfo(packageName: String): AppInfo? = catalog.appInfo(packageName)
}
