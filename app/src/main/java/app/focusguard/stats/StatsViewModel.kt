package app.focusguard.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focusguard.apps.AppCatalog
import app.focusguard.apps.AppInfo
import app.focusguard.data.UsageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Period { TODAY, WEEK }

data class StatsUi(
    val period: Period,
    val from: LocalDate,
    val to: LocalDate,
    val summary: StatsSummary,
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val usage: UsageRepository,
    private val catalog: AppCatalog,
) : ViewModel() {

    val period = MutableStateFlow(Period.TODAY)

    /** Home screen apps and FocusGuard itself are not "screen time". */
    private val excluded: Set<String> =
        (catalog.homePackages() + catalog.ownPackage).map { "app:$it" }.toSet()

    @OptIn(ExperimentalCoroutinesApi::class)
    val stats: StateFlow<StatsUi?> = period
        .flatMapLatest { p ->
            val today = LocalDate.now()
            val (from, to) = when (p) {
                Period.TODAY -> today to today
                Period.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { it to it.plusDays(6) }
            }
            combine(usage.observeItems(from, to), usage.observeCategories()) { rows, mine ->
                StatsUi(p, from, to, StatsCalculator.compute(rows, from, to, { Categories.of(it, mine) }, excluded))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setCategory(key: String, category: Category) {
        viewModelScope.launch { usage.setCategory(key, category) }
    }

    suspend fun appInfo(packageName: String): AppInfo? = catalog.appInfo(packageName)
}
