package app.focusguard.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.focusguard.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import app.focusguard.apps.AppInfo
import app.focusguard.ui.formatChange
import app.focusguard.ui.formatHours
import app.focusguard.ui.formatTime
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun StatsScreen(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    vm: StatsViewModel = hiltViewModel(),
) {
    val ui by vm.stats.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val backgroundOverrides by vm.backgroundOverrides.collectAsStateWithLifecycle()
    val blurred by vm.blurred.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.stats_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_open))
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Period.TODAY to R.string.stats_day,
                    Period.WEEK to R.string.stats_week,
                    Period.MONTH to R.string.stats_month,
                ).forEach { (p, label) ->
                    FilterChip(selected = period == p, onClick = { vm.setPeriod(p) }, label = { Text(stringResource(label)) })
                }
            }
        }
        ui?.let { item { PeriodNavigator(it, vm) } }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == null, onClick = { vm.filter.value = null }, label = { Text(stringResource(R.string.cat_all)) })
                Category.values().forEach { c ->
                    FilterChip(
                        selected = filter == c,
                        onClick = { vm.filter.value = if (filter == c) null else c },
                        label = { Text(categoryName(c)) },
                    )
                }
            }
        }

        val current = ui
        if (current == null) {
            item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            return@LazyColumn
        }

        val selectedKey = current.selectedKey
        val trend = current.trend
        if (selectedKey != null && trend != null) {
            item { SelectedCard(selectedKey, trend, backgroundOverrides, selectedKey in blurred, vm) }
        }
        item { TotalCard(current, showSplit = selectedKey == null && current.filter == null) }
        if (current.targets.isNotEmpty()) item { TargetsCard(current, blurred, vm) }
        item { ChartCard(current) }
        item {
            Text(
                stringResource(R.string.stats_all_items, current.items.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (current.items.isEmpty()) {
            item { Text(stringResource(R.string.stats_empty), style = MaterialTheme.typography.bodyMedium) }
        } else {
            item {
                Text(
                    stringResource(R.string.stats_list_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(current.items, key = { it.key }) { item ->
            ItemRow(item, selected = item.key == selectedKey, blurred = item.key in blurred, vm = vm)
        }
        if (current.hiddenItems.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.stats_hidden_title, current.hiddenItems.size),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(current.hiddenItems, key = { "hidden:$it" }) { key -> HiddenRow(key, key in blurred, vm) }
        }
        item {
            Text(
                stringResource(R.string.stats_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Fixed colours, the same in the split bar, the stacked columns and the list (they do not follow
 * the phone's theme). Neutral is teal so it does not blend with grey backgrounds and app icons.
 */
internal fun categoryColor(category: Category): Color = when (category) {
    Category.DISTRACTING -> Color(0xFFF57C00) // orange
    Category.NEUTRAL -> Color(0xFF26A69A) // teal
    Category.PRODUCTIVE -> Color(0xFF1E88E5) // blue
}

/** Bottom to top in the stacked columns. */
private val STACK_ORDER = listOf(Category.PRODUCTIVE, Category.NEUTRAL, Category.DISTRACTING)

@Composable
internal fun categoryName(category: Category): String = stringResource(
    when (category) {
        Category.DISTRACTING -> R.string.cat_distracting
        Category.NEUTRAL -> R.string.cat_neutral
        Category.PRODUCTIVE -> R.string.cat_productive
    },
)

/** Name and icon of an app, or the domain for a website. */
@Composable
private fun rememberItemInfo(key: String, vm: StatsViewModel): Pair<String, AppInfo?> =
    rememberItemInfo(key) { vm.appInfo(it) }

@Composable
internal fun rememberItemInfo(key: String, load: suspend (String) -> AppInfo?): Pair<String, AppInfo?> {
    val isApp = key.startsWith("app:")
    val name = key.substringAfter(':')
    val info by produceState(initialValue = null as AppInfo?, key) {
        value = if (isApp) load(name) else null
    }
    return (info?.label ?: name) to info
}

/** Blur works from Android 12; older phones get a plain grey icon and dots instead. */
private val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
internal fun ItemIcon(name: String, info: AppInfo?, size: Int = 36, blurred: Boolean = false) {
    val icon = info?.icon
    val blur = if (blurred) Modifier.blur(8.dp) else Modifier
    if (icon != null && (!blurred || canBlur)) {
        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(size.dp).then(blur))
    } else {
        Box(
            Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (!blurred) Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** The app or website name, blurred when the user chose so. */
@Composable
internal fun ItemName(label: String, blurred: Boolean, style: androidx.compose.ui.text.TextStyle) {
    when {
        !blurred -> Text(label, style = style, maxLines = 1)
        canBlur -> Text(label, style = style, maxLines = 1, modifier = Modifier.blur(10.dp))
        else -> Text("•".repeat(label.length.coerceIn(4, 12)), style = style, maxLines = 1)
    }
}

@Composable
private fun SelectedCard(
    key: String,
    trend: ItemTrend,
    backgroundOverrides: Map<String, Boolean>,
    blurred: Boolean,
    vm: StatsViewModel,
) {
    val (label, info) = rememberItemInfo(key, vm)
    val packageName = key.takeIf { it.startsWith("app:") }?.removePrefix("app:")
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemIcon(label, info, size = 40, blurred = blurred)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.stats_only), style = MaterialTheme.typography.labelMedium)
                    ItemName(label, blurred, MaterialTheme.typography.titleLarge)
                }
                TextButton(onClick = { vm.select(null) }) { Text(stringResource(R.string.stats_show_all)) }
            }
            TrendLine(stringResource(R.string.trend_this_week), formatHours(trend.thisWeekSeconds))
            TrendLine(stringResource(R.string.trend_avg_week), formatHours(trend.avgPerWeekSeconds))
            TrendLine(stringResource(R.string.trend_avg_day), formatHours(trend.avgPerDaySeconds))
            TrendLine(stringResource(R.string.trend_this_month), formatHours(trend.thisMonthSeconds))
            TrendLine(
                stringResource(
                    R.string.trend_last_month,
                    trend.lastMonth.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
                ),
                formatHours(trend.lastMonthSeconds),
            )
            Text(
                stringResource(R.string.trend_based_on, trend.basedOnDays),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (packageName != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.background_count), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(R.string.background_count_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = vm.isBackgroundCounted(packageName, backgroundOverrides),
                        onCheckedChange = { vm.setBackgroundCounted(packageName, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendLine(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun TotalCard(ui: StatsUi, showSplit: Boolean) {
    val s = ui.summary
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.stats_screen_time), style = MaterialTheme.typography.labelLarge)
            Text(formatHours(s.totalSeconds), style = MaterialTheme.typography.displaySmall)
            val average = ui.dailyAverageSeconds
            if (average != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${stringResource(R.string.stats_daily_average)}: ${formatHours(average)}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(if (ui.offset < 0) R.string.stats_avg_days_full else R.string.stats_avg_days, ui.elapsedDays),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            ChangeLine(ui)
            Text(
                stringResource(R.string.stats_opens, s.totalOpens),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (s.totalBackgroundSeconds > 0) {
                Text(
                    stringResource(
                        if (ui.backgroundInTotals) R.string.stats_background_included else R.string.stats_background_total,
                        formatHours(s.totalBackgroundSeconds),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (showSplit) CategorySplit(s)
        }
    }
}

/** Green = less screen time than before (or under target), red = more (or over). */
private val LESS = Color(0xFF2E7D32)
private val MORE = Color(0xFFC62828)

private fun changeColor(diff: Long): Color? = when {
    diff < 0 -> LESS
    diff > 0 -> MORE
    else -> null
}

/** "+25 min (+12%) vs yesterday until 14:00", like for like. */
@Composable
private fun ChangeLine(ui: StatsUi) {
    val change = ui.change
    if (change.previous == 0L && change.current == 0L) return
    if (change.previous == 0L) {
        Text(
            stringResource(R.string.cmp_none),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val today = LocalDate.now()
    val label = if (ui.offset < 0) {
        stringResource(
            when (ui.period) {
                Period.TODAY -> R.string.cmp_past_day
                Period.WEEK -> R.string.cmp_past_week
                Period.MONTH -> R.string.cmp_past_month
            },
        )
    } else when (ui.period) {
        Period.TODAY -> stringResource(R.string.cmp_today, formatTime(LocalTime.now()))
        Period.WEEK -> stringResource(R.string.cmp_week, today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH))
        Period.MONTH ->
            if (today.dayOfMonth > today.minusMonths(1).lengthOfMonth()) stringResource(R.string.cmp_month_full)
            else stringResource(R.string.cmp_month, ordinal(today.dayOfMonth))
    }
    Column {
        Text(
            formatChange(change.diff, change.percent),
            style = MaterialTheme.typography.titleSmall,
            color = changeColor(change.diff) ?: MaterialTheme.colorScheme.onSurface,
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * "‹  Yesterday · Friday, Dec 4  ›": left = one day/week/month back, right = one step newer.
 * Everything below (totals, targets, chart, list) shows the period chosen here.
 */
@Composable
private fun PeriodNavigator(ui: StatsUi, vm: StatsViewModel) {
    val (title, dates) = periodLabel(ui)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { vm.older() }, enabled = ui.canGoBack) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.stats_older))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(
                    dates,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            IconButton(onClick = { vm.newer() }, enabled = ui.offset < 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.stats_newer))
            }
        }
        if (ui.offset < -1) {
            TextButton(onClick = { vm.latest() }) { Text(stringResource(R.string.stats_latest)) }
        }
    }
}

/** Title ("Today", "Last week", "October") and the dates it covers. */
@Composable
private fun periodLabel(ui: StatsUi): Pair<String, String> {
    val thisYear = LocalDate.now().year
    fun day(d: LocalDate, withYear: Boolean = d.year != thisYear): String =
        "${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${d.dayOfMonth}" + if (withYear) ", ${d.year}" else ""
    fun monthYear(d: LocalDate) = "${d.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${d.year}"
    return when (ui.period) {
        Period.TODAY -> {
            val title = when (ui.offset) {
                0 -> stringResource(R.string.stats_today)
                -1 -> stringResource(R.string.stats_yesterday)
                else -> ui.from.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            }
            val dates = "${ui.from.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}, ${day(ui.from)}"
            title to dates
        }
        Period.WEEK -> {
            val title = when (ui.offset) {
                0 -> stringResource(R.string.stats_this_week)
                -1 -> stringResource(R.string.stats_last_week)
                else -> stringResource(R.string.stats_week_of, day(ui.from, withYear = false))
            }
            val end = if (ui.to.month == ui.from.month) "${ui.to.dayOfMonth}" else day(ui.to, withYear = false)
            val year = if (ui.to.year != thisYear || ui.from.year != ui.to.year) ", ${ui.to.year}" else ""
            title to "${day(ui.from, withYear = ui.from.year != ui.to.year)} – $end$year"
        }
        Period.MONTH -> {
            val title = when (ui.offset) {
                0 -> stringResource(R.string.stats_this_month)
                -1 -> stringResource(R.string.stats_last_month)
                else -> ui.from.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            }
            title to monthYear(ui.from)
        }
    }
}

/** 1st, 2nd, 3rd, 4th, 11th, 12th, 13th, 21st. */
private fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) {
        1 -> "st"
        2 -> "nd"
        3 -> "rd"
        else -> "th"
    }
    return "$n$suffix"
}

/** Targets of this view: all apps and distracting first, then apps from most over target to least. */
@Composable
private fun TargetsCard(ui: StatsUi, blurred: Set<String>, vm: StatsViewModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.stats_targets), style = MaterialTheme.typography.titleMedium)
            ui.targets.forEach { TargetRow(it, ui.period, ui.to.lengthOfMonth(), blurred, vm) }
            Text(
                stringResource(R.string.stats_targets_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "YouTube: 1 h 20 min / 30 min target, +50 min (+167%)" with a progress bar. */
@Composable
private fun TargetRow(p: TargetProgress, view: Period, daysInMonth: Int, blurred: Set<String>, vm: StatsViewModel) {
    val t = p.target
    val key = t.key
    val isBlurred = key != null && key in blurred
    val appName = if (key != null) rememberItemInfo(key, vm).first else ""
    val name = when (t.scope) {
        TargetScope.ALL -> stringResource(R.string.target_scope_all)
        TargetScope.DISTRACTING -> stringResource(R.string.target_scope_distracting)
        TargetScope.APP -> appName
    }
    val amount = if (view == Period.TODAY) {
        stringResource(R.string.target_line, formatHours(p.usedSeconds), formatHours(p.limitSeconds))
    } else {
        stringResource(R.string.target_line_avg, formatHours(p.usedSeconds), formatHours(p.limitSeconds))
    }
    val source = when (t.period) {
        TargetPeriod.DAY -> if (view == Period.TODAY) null else stringResource(R.string.target_daily)
        TargetPeriod.WEEK -> stringResource(R.string.target_from_week, formatHours(t.minutes * 60L))
        TargetPeriod.MONTH ->
            stringResource(R.string.target_from_month, formatHours(t.minutes * 60L), daysInMonth)
    }
    val color = if (p.over) MORE else LESS
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ItemName(name, isBlurred, MaterialTheme.typography.bodyLarge) }
            Text(formatChange(p.diff, p.percent), style = MaterialTheme.typography.titleSmall, color = color)
        }
        LinearProgressIndicator(
            progress = { p.ratio.coerceIn(0f, 1f) },
            color = color,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            listOfNotNull(amount, source).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Distracting / neutral / productive split, as one bar plus a legend. */
@Composable
private fun CategorySplit(s: StatsSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.totalSeconds > 0) {
                Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) {
                    Category.values().forEach { c ->
                        val part = s.byCategory[c] ?: 0L
                        if (part > 0) Box(Modifier.weight(part.toFloat()).fillMaxSize().background(categoryColor(c)))
                    }
                }
            }
            Category.values().forEach { c ->
                val part = s.byCategory[c] ?: 0L
                val percent = if (s.totalSeconds > 0) part * 100 / s.totalSeconds else 0L
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(categoryColor(c)))
                    Spacer(Modifier.width(8.dp))
                    Text(categoryName(c), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("${formatHours(part)} · $percent%", style = MaterialTheme.typography.bodyMedium)
                }
            }
    }
}

@Composable
private fun ChartCard(ui: StatsUi) {
    val byDay = ui.period != Period.TODAY
    val stacks = if (byDay) ui.summary.byDayCategory else ui.summary.byHourCategory
    // Background use is drawn (lighter, on top) only when the setting adds it to the totals.
    val backgroundStacks = when {
        !ui.backgroundInTotals -> emptyList()
        byDay -> ui.summary.byDayBackground
        else -> ui.summary.byHourBackground
    }
    // Column height = screen + background, so both share one scale.
    val values = stacks.indices.map { i ->
        stacks[i].values.sum() + backgroundStacks.getOrNull(i).orEmpty().values.sum()
    }
    val baseColor = MaterialTheme.colorScheme.surfaceVariant
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (byDay) R.string.stats_by_day else R.string.stats_by_hour),
                style = MaterialTheme.typography.titleMedium,
            )
            Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
                val slot = size.width / values.size.coerceAtLeast(1)
                values.forEachIndexed { i, _ ->
                    val x = i * slot + slot * 0.15f
                    drawRect(baseColor, Offset(x, size.height - 2f), Size(slot * 0.7f, 2f))
                    // Stacked column: productive at the bottom, then neutral, then distracting.
                    var top = size.height
                    val parts = stacks.getOrNull(i).orEmpty()
                    for (c in STACK_ORDER) {
                        val part = parts[c] ?: 0L
                        if (part <= 0) continue
                        val h = size.height * part / max
                        top -= h
                        drawRect(categoryColor(c), Offset(x, top), Size(slot * 0.7f, h))
                    }
                    // Background use on top, same colours but lighter.
                    val bgParts = backgroundStacks.getOrNull(i).orEmpty()
                    for (c in STACK_ORDER) {
                        val part = bgParts[c] ?: 0L
                        if (part <= 0) continue
                        val h = size.height * part / max
                        top -= h
                        drawRect(categoryColor(c).copy(alpha = 0.35f), Offset(x, top), Size(slot * 0.7f, h))
                    }
                }
            }
            when (ui.period) {
                Period.WEEK -> Row(Modifier.fillMaxWidth()) {
                    ui.summary.byDay.forEach { (day, _) ->
                        Text(
                            day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Period.MONTH -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(1, 8, 15, 22, ui.to.dayOfMonth).forEach {
                        Text("$it", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Period.TODAY -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("0h", "6h", "12h", "18h", "24h").forEach {
                        Text(it, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 4.dp)) {
                STACK_ORDER.reversed().forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(categoryColor(c)))
                        Spacer(Modifier.width(6.dp))
                        Text(categoryName(c), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (ui.backgroundInTotals) {
                Text(
                    stringResource(R.string.stats_lighter_background),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemRow(item: ItemStat, selected: Boolean, blurred: Boolean, vm: StatsViewModel) {
    val (label, info) = rememberItemInfo(item.key, vm)
    var menu by remember { mutableStateOf(false) }
    var actions by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    if (confirmDelete) {
        DeleteHistoryDialog(
            label = if (blurred) stringResource(R.string.stats_this_item) else label,
            onDismiss = { confirmDelete = false },
            onDelete = {
                confirmDelete = false
                vm.deleteHistory(item.key)
            },
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .combinedClickable(
                onClick = { vm.select(item.key) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    actions = true
                },
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemIcon(label, info, blurred = blurred)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            ItemName(label, blurred, MaterialTheme.typography.bodyLarge)
            // Long-press menu, opened under the name.
            DropdownMenu(expanded = actions, onDismissRequest = { actions = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(if (blurred) R.string.stats_unblur else R.string.stats_blur)) },
                    onClick = {
                        actions = false
                        vm.setBlurred(item.key, !blurred)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.stats_hide)) },
                    onClick = {
                        actions = false
                        vm.setHidden(item.key, true)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.stats_delete), color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        actions = false
                        confirmDelete = true
                    },
                )
            }
            // Background use is extra time (never part of screen time): "45 min + 20 min background".
            Text(
                if (item.backgroundSeconds > 0) {
                    stringResource(
                        R.string.stats_item_line_bg,
                        formatHours(item.seconds),
                        formatHours(item.backgroundSeconds),
                        item.opens,
                    )
                } else {
                    stringResource(R.string.stats_item_line, formatHours(item.seconds), item.opens)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            TextButton(onClick = { menu = true }) {
                Text(categoryName(item.category), color = categoryColor(item.category))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Category.values().forEach { c ->
                    DropdownMenuItem(
                        text = { Text(categoryName(c)) },
                        onClick = {
                            menu = false
                            vm.setCategory(item.key, c)
                        },
                    )
                }
            }
        }
    }
}

/** An item hidden from Stats, with a button to show it again. */
@Composable
private fun HiddenRow(key: String, blurred: Boolean, vm: StatsViewModel) {
    val (label, info) = rememberItemInfo(key, vm)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ItemIcon(label, info, size = 28, blurred = blurred)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) { ItemName(label, blurred, MaterialTheme.typography.bodyMedium) }
        TextButton(onClick = { vm.setHidden(key, false) }) { Text(stringResource(R.string.stats_unhide)) }
    }
}

@Composable
private fun DeleteHistoryDialog(label: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.stats_delete_title)) },
        text = { Text(stringResource(R.string.stats_delete_body, label)) },
        confirmButton = {
            TextButton(
                onClick = onDelete,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.stats_delete_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
