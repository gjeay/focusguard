package app.focusguard.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.focusguard.R

/** Onboarding and authorization check in one screen: every step shows its live state. */
@Composable
fun SetupScreen(
    steps: List<SetupStep>,
    onOpen: (StepId) -> Unit,
    onConfirm: (StepId, Boolean) -> Unit,
    onContinue: () -> Unit,
    onOpenNetworkSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** "Set up FocusGuard" the first time, "Authorization check" from Settings. */
    @StringRes title: Int = R.string.setup_title,
) {
    val doneCount = steps.count { it.done }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.setup_progress, doneCount, steps.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(steps, key = { it.id }) { step ->
            StepCard(step, onOpen, onConfirm)
        }
        if (doneCount == steps.size) {
            item {
                Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setup_continue))
                }
            }
        }
        item {
            // Optional, not counted in the steps: network-level filter that works even if FocusGuard is off.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.dns_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.dns_help), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = onOpenNetworkSettings) { Text(stringResource(R.string.dns_open)) }
                }
            }
        }
    }
}

@Composable
private fun StepCard(
    step: SetupStep,
    onOpen: (StepId) -> Unit,
    onConfirm: (StepId, Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (step.done) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = stringResource(if (step.done) R.string.status_done else R.string.status_missing),
                    tint = if (step.done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.width(12.dp))
                Text(stringResource(step.title), style = MaterialTheme.typography.titleMedium)
            }
            if (!step.done) {
                Text(stringResource(step.help), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onOpen(step.id) }) { Text(stringResource(R.string.action_open)) }
                    if (step.manual) {
                        OutlinedButton(onClick = { onConfirm(step.id, true) }) { Text(stringResource(R.string.action_confirm)) }
                    }
                }
            } else if (step.manual) {
                TextButton(onClick = { onConfirm(step.id, false) }) { Text(stringResource(R.string.action_undo)) }
            }
        }
    }
}
