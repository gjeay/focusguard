package app.focusguard.editor

import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.focusguard.R
import app.focusguard.apps.AppInfo
import app.focusguard.data.BlocklistStatus
import app.focusguard.ui.formatTime
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Create or edit a rule. [ruleId] 0 = new rule. */
@Composable
fun RuleEditorScreen(ruleId: Long, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val vm: RuleEditorViewModel = hiltViewModel()
    LaunchedEffect(ruleId) { vm.load(ruleId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val blocklist by vm.blocklistStatus.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }

    if (picking) {
        BackHandler { picking = false }
        AppPicker(
            apps = apps,
            selected = state.packages,
            onToggle = vm::togglePackage,
            onDone = { picking = false },
            modifier = modifier,
        )
        return
    }
    BackHandler(onBack = onDone)
    if (state.loading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    EditorForm(
        state = state,
        apps = apps,
        blocklist = blocklist,
        vm = vm,
        onPickApps = { picking = true },
        onDone = onDone,
        modifier = modifier,
    )
}

@Composable
private fun EditorForm(
    state: EditorState,
    apps: List<AppInfo>,
    blocklist: BlocklistStatus,
    vm: RuleEditorViewModel,
    onPickApps: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (state.isNew) R.string.new_rule else R.string.edit_rule),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDone) { Text(stringResource(R.string.cancel)) }
        }

        OutlinedTextField(
            value = state.name,
            onValueChange = { v -> vm.update { it.copy(name = v) } },
            label = { Text(stringResource(R.string.rule_name)) },
            placeholder = { Text(stringResource(R.string.rule_name_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionCard { AppsSection(state, apps, onPickApps) }
        SectionCard { WebsitesSection(state, blocklist, vm) }
        SectionCard { KeywordsSection(state, vm) }
        SectionCard { WhenSection(state, vm) }

        Button(onClick = { vm.save(onDone) }, enabled = state.canSave, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.save))
        }
        if (!state.isNew) {
            TextButton(
                onClick = { vm.delete(onDone) },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.delete_rule)) }
        }
    }
}

/** One framed block per part of the rule (apps, websites, keywords, when), so the parts are clearly apart. */
@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Box(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun AppsSection(state: EditorState, apps: List<AppInfo>, onPickApps: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.section_apps), style = MaterialTheme.typography.titleMedium)
        val labels = apps.filter { it.packageName in state.packages }.map { it.label }
        if (labels.isNotEmpty()) Text(labels.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onPickApps, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (state.packages.isEmpty()) stringResource(R.string.choose_apps)
                else stringResource(R.string.change_apps, state.packages.size),
            )
        }
    }
}

@Composable
private fun WebsitesSection(state: EditorState, blocklist: BlocklistStatus, vm: RuleEditorViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.section_websites), style = MaterialTheme.typography.titleMedium)
        state.domains.sorted().forEach { domain ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(domain, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.removeWebsite(domain) }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove_website, domain))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.websiteInput,
                onValueChange = vm::setWebsiteInput,
                placeholder = { Text(stringResource(R.string.website_hint)) },
                singleLine = true,
                isError = state.websiteError,
                supportingText = if (state.websiteError) {
                    { Text(stringResource(R.string.website_invalid)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.addWebsite() }),
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = vm::addWebsite) { Text(stringResource(R.string.add)) }
        }
        Text(
            stringResource(R.string.websites_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.adult_list_title), style = MaterialTheme.typography.bodyLarge)
                Text(
                    blocklistText(blocklist),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (blocklist.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = state.adultList, onCheckedChange = vm::setAdultList)
        }
        if (state.adultList && !blocklist.updating) {
            TextButton(onClick = vm::updateBlocklist) {
                Text(stringResource(if (blocklist.count == 0) R.string.adult_list_download else R.string.adult_list_update))
            }
        }
    }
}

@Composable
private fun KeywordsSection(state: EditorState, vm: RuleEditorViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.section_keywords), style = MaterialTheme.typography.titleMedium)
        state.keywords.sorted().forEach { keyword ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(keyword, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.removeKeyword(keyword) }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove_website, keyword))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.keywordInput,
                onValueChange = vm::setKeywordInput,
                placeholder = { Text(stringResource(R.string.keyword_hint)) },
                singleLine = true,
                isError = state.keywordError,
                supportingText = if (state.keywordError) {
                    { Text(stringResource(R.string.keyword_invalid)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.addKeyword() }),
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = vm::addKeyword) { Text(stringResource(R.string.add)) }
        }
        Text(
            stringResource(R.string.keywords_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun blocklistText(status: BlocklistStatus): String = when {
    status.updating -> stringResource(R.string.adult_list_downloading)
    status.failed -> stringResource(R.string.adult_list_failed)
    status.count == 0 -> stringResource(R.string.adult_list_empty)
    else -> {
        val date = Instant.ofEpochMilli(status.updatedAtMillis).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
        stringResource(R.string.adult_list_status, NumberFormat.getIntegerInstance(Locale.ENGLISH).format(status.count), date)
    }
}

@Composable
private fun WhenSection(state: EditorState, vm: RuleEditorViewModel) {
    val context = LocalContext.current
    fun pickTime(initial: LocalTime, onPicked: (LocalTime) -> Unit) {
        TimePickerDialog(context, { _, h, m -> onPicked(LocalTime.of(h, m)) }, initial.hour, initial.minute, true).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.section_when), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.always,
                onClick = { vm.setAlways(true) },
                label = { Text(stringResource(R.string.when_always)) },
            )
            FilterChip(
                selected = !state.always,
                onClick = { vm.setAlways(false) },
                label = { Text(stringResource(R.string.when_limits)) },
            )
        }
        if (!state.always) LimitOptions(state, vm, ::pickTime)
    }
}

@Composable
private fun LimitOptions(
    state: EditorState,
    vm: RuleEditorViewModel,
    pickTime: (LocalTime, (LocalTime) -> Unit) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LimitOption(R.string.limit_budget, state.budgetOn, { on -> vm.update { it.copy(budgetOn = on) } }) {
            NumberField(state.budgetMinutes, { n -> vm.update { it.copy(budgetMinutes = n) } }, R.string.unit_min_per_day)
        }
        LimitOption(R.string.limit_opens, state.opensOn, { on -> vm.update { it.copy(opensOn = on) } }) {
            NumberField(state.maxOpens, { n -> vm.update { it.copy(maxOpens = n) } }, R.string.unit_opens_per_day)
        }
        LimitOption(R.string.limit_session, state.sessionOn, { on -> vm.update { it.copy(sessionOn = on) } }) {
            NumberField(state.sessionMinutes, { n -> vm.update { it.copy(sessionMinutes = n) } }, R.string.unit_min_per_session)
            NumberField(state.cooldownMinutes, { n -> vm.update { it.copy(cooldownMinutes = n) } }, R.string.unit_min_pause)
        }
        LimitOption(R.string.limit_schedule, state.scheduleOn, { on -> vm.update { it.copy(scheduleOn = on) } }) {
            DayPicker(days = state.days, onToggle = vm::toggleDay)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickTime(state.start) { t -> vm.update { it.copy(start = t) } } }) {
                    Text(stringResource(R.string.time_from, formatTime(state.start)))
                }
                OutlinedButton(onClick = { pickTime(state.end) { t -> vm.update { it.copy(end = t) } } }) {
                    Text(stringResource(R.string.time_to, formatTime(state.end)))
                }
            }
            val hint = when {
                state.start == state.end -> R.string.all_day
                state.end < state.start -> R.string.ends_next_day
                else -> null
            }
            if (hint != null) {
                Text(
                    stringResource(hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            stringResource(R.string.limits_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A checkbox line; its settings show below it when checked. */
@Composable
private fun LimitOption(
    @StringRes label: Int,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onChecked(!checked) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = onChecked)
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        }
        if (checked) {
            Column(Modifier.padding(start = 48.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        }
    }
}

@Composable
private fun NumberField(value: Int, onChange: (Int) -> Unit, @StringRes unit: Int) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { v ->
                val digits = v.filter { it.isDigit() }.take(4)
                text = digits
                digits.toIntOrNull()?.takeIf { it > 0 }?.let { onChange(it.coerceAtMost(1440)) }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(96.dp),
        )
        Text(stringResource(unit), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun DayPicker(days: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.values().forEach { day ->
            val on = day in days
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onToggle(day) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    day.getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
