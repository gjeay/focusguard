package app.focusguard.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.focusguard.R
import app.focusguard.apps.AppInfo
import app.focusguard.data.ActivityEntity
import app.focusguard.data.ActivityLog
import app.focusguard.setup.SetupIntents
import app.focusguard.stats.Category
import app.focusguard.stats.CategorySource
import app.focusguard.stats.ItemIcon
import app.focusguard.stats.ItemName
import app.focusguard.stats.ScreenTarget
import app.focusguard.stats.TargetPeriod
import app.focusguard.stats.TargetScope
import app.focusguard.stats.categoryColor
import app.focusguard.stats.categoryName
import app.focusguard.stats.rememberItemInfo
import app.focusguard.ui.formatHours
import app.focusguard.ui.formatTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * Opened from the gear icon (top right of Rules and Stats). Three sections: Rules, Stats, Global.
 * [permissionsDone] / [permissionsTotal]: live state of the authorization check.
 */
@Composable
fun SettingsScreen(
    permissionsDone: Int,
    permissionsTotal: Int,
    onOpenAuthorizationCheck: () -> Unit,
    onOpenBackgroundApps: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val categories by vm.categories.collectAsStateWithLifecycle()
    val targets by vm.targets.collectAsStateWithLifecycle()
    val activity by vm.activity.collectAsStateWithLifecycle()
    val blurred by vm.blurred.collectAsStateWithLifecycle()
    val backgroundInTotals by vm.backgroundInTotals.collectAsStateWithLifecycle()
    val limitWarnings by vm.limitWarnings.collectAsStateWithLifecycle()
    val pauseMessages by vm.pauseMessages.collectAsStateWithLifecycle()

    var showAllActivity by rememberSaveable { mutableStateOf(false) }
    var categoriesOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf<Category?>(null) }
    var addTarget by remember { mutableStateOf(false) }

    if (addTarget) {
        AddTargetDialog(
            apps = categories.orEmpty().map { it.app },
            onDismiss = { addTarget = false },
            onAdd = {
                addTarget = false
                vm.addTarget(it)
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDone) { Text(stringResource(R.string.done)) }
            }
        }

        // ---------- Rules settings ----------
        sectionHeader(R.string.settings_rules, R.string.settings_rules_help, first = true)
        item {
            SettingCard {
                LinkRow(
                    title = stringResource(R.string.background_apps),
                    help = stringResource(R.string.settings_background_apps_help),
                    onClick = onOpenBackgroundApps,
                )
            }
        }
        item {
            SettingCard {
                Text(stringResource(R.string.dns_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.dns_help), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { SetupIntents.open(context, SetupIntents.networkSettings()) }) {
                    Text(stringResource(R.string.dns_open))
                }
            }
        }

        // ---------- Stats settings ----------
        sectionHeader(R.string.settings_stats, R.string.settings_stats_help)
        item {
            SettingCard {
                SwitchRow(
                    title = stringResource(R.string.settings_bg_in_totals),
                    help = stringResource(R.string.settings_bg_in_totals_help),
                    checked = backgroundInTotals,
                    onChange = vm::setBackgroundInTotals,
                )
                Text(
                    stringResource(R.string.settings_reviews_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SettingCard {
                Text(stringResource(R.string.settings_targets), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.settings_targets_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (targets.isEmpty()) {
                    Text(stringResource(R.string.targets_empty), style = MaterialTheme.typography.bodyMedium)
                }
                targets.forEach { t -> TargetSettingRow(t, t.key?.let { it in blurred } == true, vm) }
                OutlinedButton(onClick = { addTarget = true }) { Text(stringResource(R.string.target_add)) }
            }
        }
        item {
            SettingCard {
                Text(stringResource(R.string.settings_activity), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.settings_activity_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (activity.isEmpty()) {
                    Text(stringResource(R.string.settings_activity_empty), style = MaterialTheme.typography.bodyMedium)
                }
                val shown = if (showAllActivity) activity else activity.take(ACTIVITY_PREVIEW)
                shown.forEach { ActivityRow(it, it.item in blurred, vm) }
                if (activity.size > ACTIVITY_PREVIEW) {
                    TextButton(onClick = { showAllActivity = !showAllActivity }) {
                        Text(
                            if (showAllActivity) stringResource(R.string.show_less)
                            else stringResource(R.string.show_all_n, activity.size),
                        )
                    }
                }
            }
        }
        item {
            SettingCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_categories), style = MaterialTheme.typography.titleMedium)
                        categories?.let {
                            Text(
                                stringResource(R.string.settings_categories_count, it.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    TextButton(onClick = { categoriesOpen = !categoriesOpen }) {
                        Text(stringResource(if (categoriesOpen) R.string.show_less else R.string.open))
                    }
                }
                if (categoriesOpen) {
                    Text(stringResource(R.string.settings_categories_help), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.search_apps)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = categoryFilter == null,
                            onClick = { categoryFilter = null },
                            label = { Text(stringResource(R.string.cat_all)) },
                        )
                        Category.values().forEach { c ->
                            FilterChip(
                                selected = categoryFilter == c,
                                onClick = { categoryFilter = if (categoryFilter == c) null else c },
                                label = { Text(categoryName(c)) },
                            )
                        }
                    }
                }
            }
        }
        if (categoriesOpen) {
            val all = categories
            if (all == null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            } else {
                val q = query.trim()
                val shown = all.filter { row ->
                    (q.isEmpty() || row.app.label.contains(q, ignoreCase = true)) &&
                        (categoryFilter == null || row.category == categoryFilter)
                }
                if (shown.isEmpty()) item { Text(stringResource(R.string.no_match), style = MaterialTheme.typography.bodyMedium) }
                items(shown, key = { "cat:" + it.app.packageName }) { row -> CategoryRow(row, row.key in blurred, vm) }
            }
        }

        // ---------- Global settings ----------
        sectionHeader(R.string.settings_global, null)
        item {
            SettingCard {
                LinkRow(
                    title = stringResource(R.string.health_check),
                    help = if (permissionsDone == permissionsTotal) {
                        stringResource(R.string.settings_auth_ok, permissionsTotal)
                    } else {
                        stringResource(R.string.settings_auth_missing, permissionsTotal - permissionsDone, permissionsTotal)
                    },
                    onClick = onOpenAuthorizationCheck,
                    helpColor = if (permissionsDone == permissionsTotal) null else MaterialTheme.colorScheme.error,
                )
                Text(
                    stringResource(R.string.settings_auth_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SettingCard {
                Text(stringResource(R.string.settings_notifications), style = MaterialTheme.typography.titleMedium)
                SwitchRow(
                    title = stringResource(R.string.notif_limit_warn),
                    help = stringResource(R.string.notif_limit_warn_help),
                    checked = limitWarnings,
                    onChange = vm::setLimitWarnings,
                )
                SwitchRow(
                    title = stringResource(R.string.notif_pause_msg),
                    help = stringResource(R.string.notif_pause_msg_help),
                    checked = pauseMessages,
                    onChange = vm::setPauseMessages,
                )
                HorizontalDivider()
                LinkRow(
                    title = stringResource(R.string.notif_system),
                    help = stringResource(R.string.notif_system_help),
                    onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        SetupIntents.open(context, listOf(intent))
                    },
                )
            }
        }
    }
}

private const val ACTIVITY_PREVIEW = 5

private fun LazyListScope.sectionHeader(title: Int, help: Int?, first: Boolean = false) {
    item(key = "section:$title") {
        Column(Modifier.padding(top = if (first) 0.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (help != null) {
                Text(
                    stringResource(help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
        }
    }
}

@Composable
private fun SettingCard(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun LinkRow(
    title: String,
    help: String,
    onClick: () -> Unit,
    helpColor: androidx.compose.ui.graphics.Color? = null,
) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                help,
                style = MaterialTheme.typography.bodySmall,
                color = helpColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onClick) { Text(stringResource(R.string.open)) }
    }
}

@Composable
private fun SwitchRow(title: String, help: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun periodName(period: TargetPeriod): String = stringResource(
    when (period) {
        TargetPeriod.DAY -> R.string.target_period_day
        TargetPeriod.WEEK -> R.string.target_period_week
        TargetPeriod.MONTH -> R.string.target_period_month
    },
)

@Composable
private fun scopeName(scope: TargetScope): String = stringResource(
    when (scope) {
        TargetScope.ALL -> R.string.target_scope_all
        TargetScope.DISTRACTING -> R.string.target_scope_distracting
        TargetScope.APP -> R.string.target_scope_app
    },
)

/** "Weekly · YouTube · 3 h 30 min" with a delete button. */
@Composable
private fun TargetSettingRow(t: ScreenTarget, blurred: Boolean, vm: SettingsViewModel) {
    val appName = t.key?.let { rememberItemInfo(it) { p -> vm.appInfo(p) }.first }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (appName != null) ItemName(appName, blurred, MaterialTheme.typography.bodyLarge)
            else Text(scopeName(t.scope), style = MaterialTheme.typography.bodyLarge)
            Text(
                "${periodName(t.period)} · ${formatHours(t.minutes * 60L)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { vm.deleteTarget(t.id) }) {
            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.target_delete))
        }
    }
}

@Composable
private fun ActivityRow(e: ActivityEntity, blurred: Boolean, vm: SettingsViewModel) {
    val (label, info) = rememberItemInfo(e.item) { p -> vm.appInfo(p) }
    val what = when (e.action) {
        ActivityLog.ACTION_BLOCKED -> stringResource(R.string.act_blocked, e.detail)
        ActivityLog.ACTION_PAUSED -> stringResource(R.string.act_paused, e.detail)
        ActivityLog.ACTION_HIDDEN -> stringResource(R.string.act_hidden)
        ActivityLog.ACTION_UNHIDDEN -> stringResource(R.string.act_unhidden)
        ActivityLog.ACTION_BLURRED -> stringResource(R.string.act_blurred)
        ActivityLog.ACTION_UNBLURRED -> stringResource(R.string.act_unblurred)
        else -> e.action
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ItemIcon(label, info, size = 28, blurred = blurred)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            ItemName(label, blurred, MaterialTheme.typography.bodyMedium)
            Text(
                "$what · ${formatWhen(e.at)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Today 14:05", "Yesterday 09:12", "Mon 28 Nov 14:05". */
private fun formatWhen(epochMs: Long): String {
    val t = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDateTime()
    val today = LocalDate.now()
    val time = formatTime(t.toLocalTime())
    return when (t.toLocalDate()) {
        today -> "Today $time"
        today.minusDays(1) -> "Yesterday $time"
        else -> {
            val d = t.toLocalDate()
            "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${d.dayOfMonth} " +
                "${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} $time"
        }
    }
}

/** App, its category (tap to change) and where the category comes from. */
@Composable
private fun CategoryRow(row: AppCategoryRow, blurred: Boolean, vm: SettingsViewModel) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemIcon(row.app.label, row.app, size = 36, blurred = blurred)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            ItemName(row.app.label, blurred, MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(
                    when (row.source) {
                        CategorySource.DEFAULT -> R.string.src_default
                        CategorySource.AUTO -> R.string.src_auto
                        CategorySource.MANUAL -> R.string.src_manual
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (row.source == CategorySource.MANUAL) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            TextButton(onClick = { menu = true }) {
                Text(categoryName(row.category), color = categoryColor(row.category))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Category.values().forEach { c ->
                    DropdownMenuItem(
                        text = { Text(categoryName(c)) },
                        onClick = {
                            menu = false
                            vm.setCategory(row.key, c)
                        },
                    )
                }
                if (row.source == CategorySource.MANUAL) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cat_reset, categoryName(vm.automaticCategory(row.key)))) },
                        onClick = {
                            menu = false
                            vm.resetCategory(row.key)
                        },
                    )
                }
            }
        }
    }
}

/** Period, what it counts (all apps, distracting only, one app) and the amount in hours and minutes. */
@Composable
private fun AddTargetDialog(apps: List<AppInfo>, onDismiss: () -> Unit, onAdd: (ScreenTarget) -> Unit) {
    var period by remember { mutableStateOf(TargetPeriod.DAY) }
    var scope by remember { mutableStateOf(TargetScope.ALL) }
    var app by remember { mutableStateOf<AppInfo?>(null) }
    var appQuery by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("1") }
    var minutes by remember { mutableStateOf("0") }
    val total = (hours.toIntOrNull() ?: 0) * 60 + (minutes.toIntOrNull() ?: 0)
    val valid = total > 0 && (scope != TargetScope.APP || app != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.target_new)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.target_period), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TargetPeriod.values().forEach { p ->
                        FilterChip(selected = period == p, onClick = { period = p }, label = { Text(periodName(p)) })
                    }
                }
                Text(stringResource(R.string.target_counts), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TargetScope.values().forEach { s ->
                        FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text(scopeName(s)) })
                    }
                }
                if (scope == TargetScope.APP) {
                    val chosen = app
                    if (chosen != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(bitmap = chosen.icon, contentDescription = null, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(chosen.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            TextButton(onClick = { app = null }) { Text(stringResource(R.string.target_choose_app)) }
                        }
                    } else {
                        OutlinedTextField(
                            value = appQuery,
                            onValueChange = { appQuery = it },
                            placeholder = { Text(stringResource(R.string.search_apps)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val q = appQuery.trim()
                        apps.filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) }.take(6).forEach { a ->
                            Row(
                                Modifier.fillMaxWidth().clickable { app = a }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(bitmap = a.icon, contentDescription = null, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(a.label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                Text(stringResource(R.string.target_amount), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hours,
                        onValueChange = { v -> hours = v.filter { it.isDigit() }.take(3) },
                        suffix = { Text(stringResource(R.string.unit_h)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = { v -> minutes = v.filter { it.isDigit() }.take(2) },
                        suffix = { Text(stringResource(R.string.unit_min)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onAdd(
                        ScreenTarget(
                            period = period,
                            scope = scope,
                            packageName = app?.packageName?.takeIf { scope == TargetScope.APP },
                            minutes = total,
                        ),
                    )
                },
            ) { Text(stringResource(R.string.add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
