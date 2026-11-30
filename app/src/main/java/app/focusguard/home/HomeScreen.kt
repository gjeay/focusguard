package app.focusguard.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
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
import app.focusguard.rules.Rule
import app.focusguard.rules.RuleEngine
import app.focusguard.ui.describeCondition
import app.focusguard.ui.describeUntil
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class RulesViewModel @Inject constructor(private val repository: RuleRepository) : ViewModel() {
    val rules: StateFlow<List<Rule>> = repository.observeRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.setEnabled(id, enabled) }
    }
}

@Composable
fun HomeScreen(
    onHealthCheck: () -> Unit,
    onNewRule: () -> Unit,
    onEditRule: (Long) -> Unit,
    modifier: Modifier = Modifier,
    vm: RulesViewModel = hiltViewModel(),
) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    val now = LocalDateTime.now()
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
                    TextButton(onClick = onHealthCheck) { Text(stringResource(R.string.health_check)) }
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
            items(rules, key = { it.id }) { rule ->
                RuleCard(
                    rule = rule,
                    now = now,
                    onClick = { onEditRule(rule.id) },
                    onToggle = { vm.setEnabled(rule.id, it) },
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

@Composable
private fun RuleCard(rule: Rule, now: LocalDateTime, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    val activeUntil = RuleEngine.activeUntil(rule, now)
    val apps = rule.group.packages.size
    val sites = rule.group.domains.size
    val appsText = if (apps == 1) stringResource(R.string.rule_one_app) else stringResource(R.string.rule_n_apps, apps)
    val sitesText = if (sites == 1) stringResource(R.string.rule_one_site) else stringResource(R.string.rule_n_sites, sites)
    val adultText = stringResource(R.string.adult_list_short)
    val summary = (
        rule.conditions.map { describeCondition(context, it) } +
            listOfNotNull(
                appsText.takeIf { apps > 0 },
                sitesText.takeIf { sites > 0 },
                adultText.takeIf { rule.group.adultList },
            )
        ).joinToString(" · ")

    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(rule.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (activeUntil != null) {
                    val until = if (activeUntil == LocalDateTime.MAX) "" else " · " + describeUntil(context, activeUntil, now)
                    Text(
                        stringResource(R.string.blocking_now) + until,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = rule.enabled, onCheckedChange = onToggle)
        }
    }
}
