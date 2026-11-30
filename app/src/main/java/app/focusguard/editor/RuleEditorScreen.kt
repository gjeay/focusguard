package app.focusguard.editor

import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.focusguard.R
import app.focusguard.apps.AppInfo
import app.focusguard.ui.formatTime
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

/** Create or edit a rule. [ruleId] 0 = new rule. */
@Composable
fun RuleEditorScreen(ruleId: Long, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val vm: RuleEditorViewModel = hiltViewModel()
    LaunchedEffect(ruleId) { vm.load(ruleId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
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
    vm: RuleEditorViewModel,
    onPickApps: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    fun pickTime(initial: LocalTime, onPicked: (LocalTime) -> Unit) {
        TimePickerDialog(context, { _, h, m -> onPicked(LocalTime.of(h, m)) }, initial.hour, initial.minute, true).show()
    }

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
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.section_when), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.always,
                    onClick = { vm.update { it.copy(always = true) } },
                    label = { Text(stringResource(R.string.when_always)) },
                )
                FilterChip(
                    selected = !state.always,
                    onClick = { vm.update { it.copy(always = false) } },
                    label = { Text(stringResource(R.string.when_schedule)) },
                )
            }
            if (!state.always) {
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
        }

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

@Composable
private fun DayPicker(days: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.values().forEach { day ->
            val on = day in days
            Box(
                modifier = Modifier
                    .size(40.dp)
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
