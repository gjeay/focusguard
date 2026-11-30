package app.focusguard.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focusguard.apps.AppCatalog
import app.focusguard.apps.AppInfo
import app.focusguard.data.BlocklistRepository
import app.focusguard.data.BlocklistStatus
import app.focusguard.data.RuleRepository
import app.focusguard.rules.Condition
import app.focusguard.rules.Keywords
import app.focusguard.rules.Rule
import app.focusguard.rules.TargetGroup
import app.focusguard.web.Domains
import app.focusguard.web.KnownSites
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorState(
    val loading: Boolean = true,
    val id: Long = 0,
    val name: String = "",
    val packages: Set<String> = emptySet(),
    val domains: Set<String> = emptySet(),
    val adultList: Boolean = false,
    val websiteInput: String = "",
    val websiteError: Boolean = false,
    val keywords: Set<String> = emptySet(),
    val keywordInput: String = "",
    val keywordError: Boolean = false,
    /** Kept as is when the rule is edited. */
    val pausedUntil: LocalDateTime? = null,
    /** true = always blocked; false = the limits below. */
    val always: Boolean = true,
    val scheduleOn: Boolean = false,
    val days: Set<DayOfWeek> = DayOfWeek.values().toSet(),
    val start: LocalTime = LocalTime.of(22, 0),
    val end: LocalTime = LocalTime.of(7, 0),
    val budgetOn: Boolean = false,
    val budgetMinutes: Int = 5,
    val opensOn: Boolean = false,
    val maxOpens: Int = 3,
    val sessionOn: Boolean = false,
    val sessionMinutes: Int = 10,
    val cooldownMinutes: Int = 30,
    val enabled: Boolean = true,
) {
    val isNew: Boolean get() = id == 0L
    private val hasTargets: Boolean
        get() = packages.isNotEmpty() || domains.isNotEmpty() || adultList || keywords.isNotEmpty()
    private val anyLimit: Boolean get() = scheduleOn || budgetOn || opensOn || sessionOn
    val canSave: Boolean
        get() = hasTargets && (always || (anyLimit && (!scheduleOn || days.isNotEmpty())))

    fun toRule(finalName: String): Rule = Rule(
        id = id,
        group = TargetGroup(finalName, packages, domains, adultList, keywords),
        conditions = if (always) {
            listOf(Condition.Always)
        } else {
            buildList {
                if (scheduleOn) add(Condition.Schedule(days, start, end))
                if (budgetOn) add(Condition.DailyBudget(budgetMinutes))
                if (opensOn) add(Condition.OpenLimit(maxOpens))
                if (sessionOn) add(Condition.SessionLimit(sessionMinutes, cooldownMinutes))
            }
        },
        enabled = enabled,
        pausedUntil = pausedUntil,
    )

    companion object {
        fun from(rule: Rule): EditorState {
            var s = EditorState(
                loading = false,
                id = rule.id,
                name = rule.name,
                packages = rule.group.packages,
                domains = rule.group.domains,
                adultList = rule.group.adultList,
                keywords = rule.group.keywords,
                pausedUntil = rule.pausedUntil,
                always = rule.conditions.any { it is Condition.Always },
                enabled = rule.enabled,
            )
            for (c in rule.conditions) {
                s = when (c) {
                    Condition.Always -> s
                    is Condition.Schedule -> s.copy(scheduleOn = true, days = c.days, start = c.start, end = c.end)
                    is Condition.DailyBudget -> s.copy(budgetOn = true, budgetMinutes = c.minutes)
                    is Condition.OpenLimit -> s.copy(opensOn = true, maxOpens = c.maxOpens)
                    is Condition.SessionLimit ->
                        s.copy(sessionOn = true, sessionMinutes = c.maxMinutes, cooldownMinutes = c.cooldownMinutes)
                }
            }
            return s
        }
    }
}

@HiltViewModel
class RuleEditorViewModel @Inject constructor(
    private val repository: RuleRepository,
    private val catalog: AppCatalog,
    private val blocklist: BlocklistRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    val blocklistStatus: StateFlow<BlocklistStatus> = blocklist.status

    /** Called each time the editor opens. [ruleId] 0 = new rule. */
    fun load(ruleId: Long) {
        _state.value = EditorState()
        viewModelScope.launch { _apps.value = catalog.launchableApps() }
        viewModelScope.launch {
            val rule = if (ruleId == 0L) null else repository.get(ruleId)
            _state.value = if (rule == null) EditorState(loading = false) else EditorState.from(rule)
        }
    }

    fun update(change: (EditorState) -> EditorState) = _state.update(change)

    /** Picking a known app (Instagram, YouTube…) also adds its website; unpicking removes it. */
    fun togglePackage(packageName: String) = _state.update {
        val sites = KnownSites.domainsFor(packageName)
        if (packageName in it.packages) {
            it.copy(packages = it.packages - packageName, domains = it.domains - sites)
        } else {
            it.copy(packages = it.packages + packageName, domains = it.domains + sites)
        }
    }

    fun toggleDay(day: DayOfWeek) = _state.update {
        it.copy(days = if (day in it.days) it.days - day else it.days + day)
    }

    /** "With limits" starts with a daily time limit, the most common choice. */
    fun setAlways(always: Boolean) = _state.update {
        val none = !(it.scheduleOn || it.budgetOn || it.opensOn || it.sessionOn)
        it.copy(always = always, budgetOn = it.budgetOn || (!always && none))
    }

    fun setWebsiteInput(value: String) = _state.update { it.copy(websiteInput = value, websiteError = false) }

    fun addWebsite() = _state.update { s ->
        val domain = Domains.normalize(s.websiteInput)
        if (domain == null) s.copy(websiteError = true)
        else s.copy(domains = s.domains + domain, websiteInput = "", websiteError = false)
    }

    fun removeWebsite(domain: String) = _state.update { it.copy(domains = it.domains - domain) }

    fun setKeywordInput(value: String) = _state.update { it.copy(keywordInput = value, keywordError = false) }

    fun addKeyword() = _state.update { s ->
        val keyword = Keywords.normalize(s.keywordInput)
        if (keyword == null) s.copy(keywordError = true)
        else s.copy(keywords = s.keywords + keyword, keywordInput = "", keywordError = false)
    }

    fun removeKeyword(keyword: String) = _state.update { it.copy(keywords = it.keywords - keyword) }

    /** Turning the adult list on downloads it the first time. */
    fun setAdultList(on: Boolean) {
        _state.update { it.copy(adultList = on) }
        if (on && blocklist.status.value.count == 0) updateBlocklist()
    }

    fun updateBlocklist() {
        viewModelScope.launch { blocklist.update() }
    }

    fun save(onDone: () -> Unit) {
        var s = _state.value
        // A website or keyword typed but not added yet still counts.
        Domains.normalize(s.websiteInput)?.let { s = s.copy(domains = s.domains + it, websiteInput = "") }
        Keywords.normalize(s.keywordInput)?.let { s = s.copy(keywords = s.keywords + it, keywordInput = "") }
        if (!s.canSave) return
        val toSave = s.toRule(s.name.trim().ifEmpty { defaultName(s) })
        viewModelScope.launch {
            repository.save(toSave)
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = _state.value.id
        viewModelScope.launch {
            if (id != 0L) repository.delete(id)
            onDone()
        }
    }

    private fun defaultName(s: EditorState): String {
        val labels = _apps.value.filter { it.packageName in s.packages }.map { it.label }
            .ifEmpty { s.domains.sorted() }
            .ifEmpty { s.keywords.sorted() }
        return when {
            labels.isEmpty() && s.adultList -> "Adult content"
            labels.isEmpty() -> "My rule"
            labels.size == 1 -> labels[0]
            else -> "${labels[0]} +${labels.size - 1}"
        }
    }
}
