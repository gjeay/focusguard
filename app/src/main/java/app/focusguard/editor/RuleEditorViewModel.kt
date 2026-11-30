package app.focusguard.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focusguard.apps.AppCatalog
import app.focusguard.apps.AppInfo
import app.focusguard.data.RuleRepository
import app.focusguard.rules.Condition
import app.focusguard.rules.Rule
import app.focusguard.rules.TargetGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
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
    val always: Boolean = true,
    val days: Set<DayOfWeek> = DayOfWeek.values().toSet(),
    val start: LocalTime = LocalTime.of(22, 0),
    val end: LocalTime = LocalTime.of(7, 0),
    val enabled: Boolean = true,
) {
    val isNew: Boolean get() = id == 0L
    val canSave: Boolean get() = packages.isNotEmpty() && (always || days.isNotEmpty())

    fun toRule(finalName: String): Rule = Rule(
        id = id,
        group = TargetGroup(finalName, packages),
        conditions = listOf(if (always) Condition.Always else Condition.Schedule(days, start, end)),
        enabled = enabled,
    )

    companion object {
        fun from(rule: Rule): EditorState {
            val schedule = rule.conditions.filterIsInstance<Condition.Schedule>().firstOrNull()
            val base = EditorState(
                loading = false,
                id = rule.id,
                name = rule.name,
                packages = rule.group.packages,
                always = schedule == null,
                enabled = rule.enabled,
            )
            return if (schedule == null) base else base.copy(days = schedule.days, start = schedule.start, end = schedule.end)
        }
    }
}

@HiltViewModel
class RuleEditorViewModel @Inject constructor(
    private val repository: RuleRepository,
    private val catalog: AppCatalog,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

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

    fun togglePackage(packageName: String) = _state.update {
        it.copy(packages = if (packageName in it.packages) it.packages - packageName else it.packages + packageName)
    }

    fun toggleDay(day: DayOfWeek) = _state.update {
        it.copy(days = if (day in it.days) it.days - day else it.days + day)
    }

    fun save(onDone: () -> Unit) {
        val s = _state.value
        if (!s.canSave) return
        viewModelScope.launch {
            repository.save(s.toRule(s.name.trim().ifEmpty { defaultName(s.packages) }))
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

    private fun defaultName(packages: Set<String>): String {
        val labels = _apps.value.filter { it.packageName in packages }.map { it.label }
        return when {
            labels.isEmpty() -> "My rule"
            labels.size == 1 -> labels[0]
            else -> "${labels[0]} +${labels.size - 1}"
        }
    }
}
