package app.focusguard.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.focusguard.R
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun StatsScreen(modifier: Modifier = Modifier, vm: StatsViewModel = hiltViewModel()) {
    val ui by vm.stats.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(stringResource(R.string.stats_title), style = MaterialTheme.typography.headlineSmall)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = period == Period.TODAY,
                    onClick = { vm.period.value = Period.TODAY },
                    label = { Text(stringResource(R.string.stats_today)) },
                )
                FilterChip(
                    selected = period == Period.WEEK,
                    onClick = { vm.period.value = Period.WEEK },
                    label = { Text(stringResource(R.string.stats_week)) },
                )
            }
        }
        val current = ui
        if (current == null) {
            item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            return@LazyColumn
        }
        val s = current.summary
        item { TotalCard(s) }
        item { ChartCard(current) }
        item { TopCard(s, vm) }
        item {
            Text(
                stringResource(R.string.stats_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun categoryColor(category: Category): Color = when (category) {
    Category.DISTRACTING -> MaterialTheme.colorScheme.error
    Category.NEUTRAL -> MaterialTheme.colorScheme.outline
    Category.PRODUCTIVE -> MaterialTheme.colorScheme.primary
}

@Composable
private fun categoryName(category: Category): String = stringResource(
    when (category) {
        Category.DISTRACTING -> R.string.cat_distracting
        Category.NEUTRAL -> R.string.cat_neutral
        Category.PRODUCTIVE -> R.string.cat_productive
    },
)

@Composable
private fun TotalCard(s: StatsSummary) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.stats_screen_time), style = MaterialTheme.typography.labelLarge)
            Text(formatHours(s.totalSeconds), style = MaterialTheme.typography.displaySmall)
            Text(
                stringResource(R.string.stats_opens, s.totalOpens),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Distracting / neutral / productive split, as one bar.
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
                val percent = if (s.totalSeconds > 0) (part * 100 / s.totalSeconds) else 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(categoryColor(c)))
                    Spacer(Modifier.width(8.dp))
                    Text(categoryName(c), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("${formatHours(part)} · $percent%", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun ChartCard(ui: StatsUi) {
    val week = ui.period == Period.WEEK
    val values = if (week) ui.summary.byDay.map { it.second } else ui.summary.byHour
    val barColor = MaterialTheme.colorScheme.primary
    val baseColor = MaterialTheme.colorScheme.surfaceVariant
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (week) R.string.stats_by_day else R.string.stats_by_hour),
                style = MaterialTheme.typography.titleMedium,
            )
            Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
                val slot = size.width / values.size
                values.forEachIndexed { i, v ->
                    val h = size.height * v / max
                    drawRect(baseColor, Offset(i * slot + slot * 0.15f, size.height - 2f), Size(slot * 0.7f, 2f))
                    if (v > 0) drawRect(barColor, Offset(i * slot + slot * 0.15f, size.height - h), Size(slot * 0.7f, h))
                }
            }
            if (week) {
                Row(Modifier.fillMaxWidth()) {
                    ui.summary.byDay.forEach { (day, _) ->
                        Text(
                            day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("0h", "6h", "12h", "18h", "24h").forEach {
                        Text(it, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun TopCard(s: StatsSummary, vm: StatsViewModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.stats_top), style = MaterialTheme.typography.titleMedium)
            if (s.items.isEmpty()) {
                Text(stringResource(R.string.stats_empty), style = MaterialTheme.typography.bodyMedium)
            }
            s.items.take(5).forEach { item -> ItemRow(item, vm) }
            if (s.items.isNotEmpty()) {
                Text(
                    stringResource(R.string.stats_category_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ItemRow(item: ItemStat, vm: StatsViewModel) {
    val isApp = item.key.startsWith("app:")
    val name = item.key.substringAfter(':')
    val info by produceState(initialValue = null as app.focusguard.apps.AppInfo?, item.key) {
        value = if (isApp) vm.appInfo(name) else null
    }
    var menu by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        val icon = info?.icon
        if (icon != null) {
            Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(36.dp))
        } else {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) { Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(info?.label ?: name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(
                stringResource(R.string.stats_item_line, formatHours(item.seconds), item.opens),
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

/** "2 h 15 min", "45 min", "30 s". */
private fun formatHours(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return when {
        h > 0 -> "$h h $m min"
        m > 0 -> "$m min"
        else -> "${seconds} s"
    }
}
