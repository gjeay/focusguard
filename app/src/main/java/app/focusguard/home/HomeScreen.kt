package app.focusguard.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.IconButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import java.time.Duration
import kotlinx.coroutines.delay
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.focusguard.R
import app.focusguard.data.RuleRepository
import app.focusguard.rules.Condition
import app.focusguard.rules.Rule
import app.focusguard.rules.RuleEngine
import app.focusguard.rules.RuleUsage
import app.focusguard.service.LiveUsage
import app.focusguard.ui.describeCondition
import app.focusguard.ui.describeUntil
import app.focusguard.ui.formatDuration
import app.focusguard.ui.formatTime
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class RulesViewModel @Inject constructor(
    private val repository: RuleRepository,
    liveUsage: LiveUsage,
) : ViewModel() {
    val rules: StateFlow<List<Rule>> = repository.observeRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Updated by the blocking service every few seconds. */
    val usage: StateFlow<Map<Long, RuleUsage>> = liveUsage.usage

    fun setEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.setEnabled(id, enabled) }
    }

    fun pause(id: Long, until: LocalDateTime) {
        viewModelScope.launch { repository.setPausedUntil(id, until) }
    }

    fun resume(id: Long) {
        viewModelScope.launch { repository.setPausedUntil(id, null) }
    }

    fun move(id: Long, delta: Int) {
        viewModelScope.launch { repository.move(id, delta) }
    }

    fun duplicate(id: Long, copySuffix: String) {
        viewModelScope.launch { repository.duplicate(id, copySuffix) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }
}

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onNewRule: () -> Unit,
    onEditRule: (Long) -> Unit,
    modifier: Modifier = Modifier,
    vm: RulesViewModel = hiltViewModel(),
) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    // Refreshed regularly so "Paused until…" and "Blocking now" end on time.
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            now = LocalDateTime.now()
        }
    }
    Box(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_open))
                    }
                }
            }
            if (rules.isEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.home_empty_body), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            itemsIndexed(rules, key = { _, rule -> rule.id }) { index, rule ->
                RuleCard(
                    rule = rule,
                    isFirst = index == 0,
                    isLast = index == rules.lastIndex,
                    onMove = { delta -> vm.move(rule.id, delta) },
                    onDuplicate = { suffix -> vm.duplicate(rule.id, suffix) },
                    onDelete = { vm.delete(rule.id) },
                    usage = usage[rule.id] ?: RuleUsage(),
                    now = now,
                    onClick = { onEditRule(rule.id) },
                    onToggle = { vm.setEnabled(rule.id, it) },
                    onPause = { minutes ->
                        val until = LocalDateTime.now().plusMinutes(minutes)
                        vm.pause(rule.id, until)
                        now = LocalDateTime.now()
                    },
                    onResume = {
                        vm.resume(rule.id)
                        now = LocalDateTime.now()
                    },
                )
            }
        }
        ExtendedFloatingActionButton(
            onClick = onNewRule,
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.new_rule)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RuleCard(
    rule: Rule,
    isFirst: Boolean,
    isLast: Boolean,
    onMove: (delta: Int) -> Unit,
    onDuplicate: (copySuffix: String) -> Unit,
    onDelete: () -> Unit,
    usage: RuleUsage,
    now: LocalDateTime,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onPause: (minutes: Long) -> Unit,
    onResume: () -> Unit,
) {
    val context = LocalContext.current
    val activeUntil = RuleEngine.activeUntil(rule, now, usage)
    val apps = rule.group.packages.size
    val sites = rule.group.domains.size
    val appsText = if (apps == 1) stringResource(R.string.rule_one_app) else stringResource(R.string.rule_n_apps, apps)
    val sitesText = if (sites == 1) stringResource(R.string.rule_one_site) else stringResource(R.string.rule_n_sites, sites)
    val adultText = stringResource(R.string.adult_list_short)
    val words = rule.group.keywords.size
    val keywordsText = if (words == 1) stringResource(R.string.rule_one_keyword) else stringResource(R.string.rule_n_keywords, words)
    // Line 1: when it is blocked. Line 2: what is blocked (counts only, keywords are never shown).
    val whenText = rule.conditions.joinToString(" · ") { describeCondition(context, it) }
    val whatText = listOfNotNull(
        appsText.takeIf { apps > 0 },
        sitesText.takeIf { sites > 0 },
        adultText.takeIf { rule.group.adultList },
        keywordsText.takeIf { words > 0 },
    ).joinToString(" · ")

    // State at a glance: coloured stripe + label. Off rules are greyed out.
    val paused = rule.enabled && rule.isPaused(now)
    val (stateColor, stateLabel) = when {
        !rule.enabled -> MaterialTheme.colorScheme.outline to stringResource(R.string.rule_state_off)
        paused -> STATE_PAUSED to stringResource(R.string.rule_state_paused)
        activeUntil != null -> MaterialTheme.colorScheme.error to stringResource(R.string.blocking_now)
        else -> STATE_ON to stringResource(R.string.rule_state_on)
    }
    val colors = if (rule.enabled) {
        CardDefaults.cardColors()
    } else {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        )
    }

    var actions by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val copySuffix = stringResource(R.string.rule_copy_suffix)
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.rule_delete_title, rule.name)) },
            text = { Text(stringResource(R.string.rule_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.stats_delete_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    // Tap = edit, long press = move, duplicate or delete.
    Box {
    Card(
        Modifier.fillMaxWidth().combinedClickable(
            onClick = onClick,
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                actions = true
            },
        ),
        colors = colors,
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(stateColor))
        Row(Modifier.weight(1f).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Name on the left, state always at the right end of the line: same spot on every card.
                    Text(rule.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    // Soft badge: light tint + coloured text (not a solid block).
                    Text(
                        stateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (paused) STATE_PAUSED_TEXT else stateColor,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(stateColor.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
                if (whenText.isNotEmpty()) {
                    Text(whenText, style = MaterialTheme.typography.bodyMedium)
                }
                if (whatText.isNotEmpty()) {
                    Text(
                        whatText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // "Blocking now" is in the badge; here only when it unlocks.
                if (activeUntil != null && activeUntil != LocalDateTime.MAX) {
                    Text(
                        describeUntil(context, activeUntil, now),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (rule.enabled) Trackers(rule, usage, now)
                if (rule.enabled) PauseControls(rule, now, onPause, onResume)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = rule.enabled, onCheckedChange = onToggle)
        }
        }
    }
    DropdownMenu(expanded = actions, onDismissRequest = { actions = false }) {
        if (!isFirst) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.rule_move_up)) },
                onClick = { actions = false; onMove(-1) },
            )
        }
        if (!isLast) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.rule_move_down)) },
                onClick = { actions = false; onMove(1) },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.rule_duplicate)) },
            onClick = { actions = false; onDuplicate(copySuffix) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.delete_rule), color = MaterialTheme.colorScheme.error) },
            onClick = { actions = false; confirmDelete = true },
        )
    }
    }
}

/** Fixed state colours (they do not follow the phone's theme). */
private val STATE_ON = Color(0xFF2E7D32) // green: rule on, nothing blocked right now
private val STATE_PAUSED = Color(0xFFF9A825) // amber: paused
private val STATE_PAUSED_TEXT = Color(0xFFB26A00) // darker amber, readable on the light tint

/** "Pause" with a choice of durations, or "Paused until 14:35 · Resume". */
@Composable
private fun PauseControls(rule: Rule, now: LocalDateTime, onPause: (Long) -> Unit, onResume: () -> Unit) {
    val pausedUntil = rule.pausedUntil?.takeIf { rule.isPaused(now) }
    if (pausedUntil != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.paused_until, describePausedUntil(pausedUntil, now)),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onResume) { Text(stringResource(R.string.resume)) }
        }
        return
    }
    var menu by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { menu = true }) { Text(stringResource(R.string.pause)) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            listOf(5L, 10L, 30L, 60L, 120L).forEach { minutes ->
                DropdownMenuItem(
                    text = { Text(formatPause(minutes)) },
                    onClick = {
                        menu = false
                        onPause(minutes)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.pause_until_tomorrow)) },
                onClick = {
                    menu = false
                    val untilMidnight = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMinutes() + 1
                    onPause(untilMidnight)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.pause_custom)) },
                onClick = {
                    menu = false
                    custom = true
                },
            )
        }
    }
    if (custom) CustomPauseDialog(onDismiss = { custom = false }, onPause = { custom = false; onPause(it) })
}

@Composable
private fun CustomPauseDialog(onDismiss: () -> Unit, onPause: (Long) -> Unit) {
    var text by remember { mutableStateOf("15") }
    val minutes = text.toLongOrNull()?.takeIf { it in 1..1440 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pause_custom_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() }.take(4) },
                suffix = { Text(stringResource(R.string.pause_minutes)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = {
            TextButton(onClick = { minutes?.let(onPause) }, enabled = minutes != null) {
                Text(stringResource(R.string.pause))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun formatPause(minutes: Long): String =
    if (minutes < 60) stringResource(R.string.pause_minutes_n, minutes) else stringResource(R.string.pause_hours_n, minutes / 60)

@Composable
private fun describePausedUntil(until: LocalDateTime, now: LocalDateTime): String =
    if (until.toLocalDate() == now.toLocalDate()) formatTime(until.toLocalTime())
    else stringResource(R.string.tomorrow_at, formatTime(until.toLocalTime()))

/** Live counters: time left today, opens left, session time left or pause. */
@Composable
private fun Trackers(rule: Rule, usage: RuleUsage, now: LocalDateTime) {
    for (condition in rule.conditions) {
        when (condition) {
            is Condition.DailyBudget -> {
                val total = condition.minutes * 60L
                val left = total - usage.secondsToday
                Tracker(
                    text = if (left <= 0) {
                        stringResource(R.string.tracker_budget_done, condition.minutes)
                    } else {
                        stringResource(R.string.tracker_budget_left, formatDuration(left), condition.minutes)
                    },
                    progress = usage.secondsToday.toFloat() / total,
                )
            }
            is Condition.OpenLimit -> {
                val left = (condition.maxOpens - usage.opensToday).coerceAtLeast(0)
                Tracker(
                    text = stringResource(R.string.tracker_opens_left, left, condition.maxOpens),
                    progress = usage.opensToday.toFloat() / condition.maxOpens,
                )
            }
            is Condition.SessionLimit -> {
                val pause = usage.cooldownUntil?.takeIf { it > now }
                when {
                    pause != null -> Tracker(stringResource(R.string.tracker_pause_until, formatTime(pause.toLocalTime())), null)
                    usage.inSession -> {
                        val total = condition.maxMinutes * 60L
                        Tracker(
                            text = stringResource(R.string.tracker_session_left, formatDuration(total - usage.sessionSeconds)),
                            progress = usage.sessionSeconds.toFloat() / total,
                        )
                    }
                    else -> Unit
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun Tracker(text: String, progress: Float?) {
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text, style = MaterialTheme.typography.bodySmall)
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
