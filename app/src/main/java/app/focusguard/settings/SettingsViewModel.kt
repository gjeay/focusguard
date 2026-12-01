package app.focusguard.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focusguard.apps.AppCatalog
import app.focusguard.apps.AppInfo
import app.focusguard.data.ActivityEntity
import app.focusguard.data.ActivityLog
import app.focusguard.data.AppSettings
import app.focusguard.data.StatsPrivacy
import app.focusguard.data.TargetRepository
import app.focusguard.data.UsageRepository
import app.focusguard.stats.Categories
import app.focusguard.stats.Category
import app.focusguard.stats.CategorySource
import app.focusguard.stats.ScreenTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi

/** One installed app in Settings → App categories. */
data class AppCategoryRow(val app: AppInfo, val category: Category, val source: CategorySource) {
    val key: String get() = "app:${app.packageName}"
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val catalog: AppCatalog,
    private val usage: UsageRepository,
    private val targetRepository: TargetRepository,
    activityLog: ActivityLog,
    private val settings: AppSettings,
    privacy: StatsPrivacy,
) : ViewModel() {

    /** Every launcher app, reloaded when an app is installed or removed. Home screen apps are left out (never counted). */
    private val apps = catalog.changes.flatMapLatest {
        flow {
            val home = catalog.homePackages()
            emit(catalog.launchableApps().filter { it.packageName !in home })
        }
    }

    /** Same table as the category picker on the Stats screen: both always show the same thing. */
    val categories: StateFlow<List<AppCategoryRow>?> = combine(apps, usage.observeCategories()) { list, mine ->
        list.map { app ->
            val key = "app:${app.packageName}"
            AppCategoryRow(app, Categories.of(key, mine), Categories.sourceOf(key, mine))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val targets: StateFlow<List<ScreenTarget>> = targetRepository.observeTargets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activity: StateFlow<List<ActivityEntity>> = activityLog.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val blurred: StateFlow<Set<String>> = privacy.blurred
    val backgroundInTotals: StateFlow<Boolean> = settings.backgroundInTotals
    val limitWarnings: StateFlow<Boolean> = settings.limitWarnings
    val pauseMessages: StateFlow<Boolean> = settings.pauseMessages

    fun setBackgroundInTotals(on: Boolean) = settings.setBackgroundInTotals(on)
    fun setLimitWarnings(on: Boolean) = settings.setLimitWarnings(on)
    fun setPauseMessages(on: Boolean) = settings.setPauseMessages(on)

    fun setCategory(key: String, category: Category) {
        viewModelScope.launch { usage.setCategory(key, category) }
    }

    /** Removes the hand-made choice: back to the automatic or default category. */
    fun resetCategory(key: String) {
        viewModelScope.launch { usage.clearCategory(key) }
    }

    fun automaticCategory(key: String): Category = Categories.automatic(key)

    fun addTarget(target: ScreenTarget) {
        viewModelScope.launch { targetRepository.save(target) }
    }

    fun deleteTarget(id: Long) {
        viewModelScope.launch { targetRepository.delete(id) }
    }

    suspend fun appInfo(packageName: String): AppInfo? = catalog.appInfo(packageName)
}
