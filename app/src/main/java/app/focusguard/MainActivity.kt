package app.focusguard

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import app.focusguard.stats.BackgroundAppsScreen
import app.focusguard.stats.StatsScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.focusguard.editor.RuleEditorScreen
import app.focusguard.home.HomeScreen
import app.focusguard.setup.SetupIntents
import app.focusguard.setup.SetupScreen
import app.focusguard.setup.SetupViewModel
import app.focusguard.setup.StepId
import app.focusguard.ui.theme.FocusGuardTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FocusGuardTheme { AppRoot() }
        }
    }
}

private sealed interface Screen {
    data object Home : Screen
    data object Stats : Screen
    data object BackgroundApps : Screen
    data object Setup : Screen
    /** ruleId 0 = new rule. */
    data class Editor(val ruleId: Long) : Screen
}

@Composable
private fun AppRoot(setupVm: SetupViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val steps by setupVm.steps.collectAsStateWithLifecycle()

    // The user comes back from Settings: re-check every permission.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { setupVm.refresh() }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // Refused before: Android no longer shows the dialog, so open the settings instead.
        if (!granted) SetupIntents.open(context, SetupIntents.forStep(context, StepId.NOTIFICATIONS))
        setupVm.refresh()
    }

    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    val allDone = steps.all { it.done }
    val current = if (!allDone) Screen.Setup else screen

    Scaffold(
        bottomBar = {
            if (current == Screen.Home || current == Screen.Stats) {
                NavigationBar {
                    NavigationBarItem(
                        selected = current == Screen.Home,
                        onClick = { screen = Screen.Home },
                        icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_rules)) },
                    )
                    NavigationBarItem(
                        selected = current == Screen.Stats,
                        onClick = { screen = Screen.Stats },
                        icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_stats)) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (current) {
            Screen.Setup -> {
                BackHandler(enabled = allDone) { screen = Screen.Home }
                SetupScreen(
                    steps = steps,
                    onOpen = { id ->
                        if (id == StepId.NOTIFICATIONS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            SetupIntents.open(context, SetupIntents.forStep(context, id))
                        }
                    },
                    onConfirm = setupVm::setConfirmed,
                    onContinue = { screen = Screen.Home },
                    onOpenNetworkSettings = { SetupIntents.open(context, SetupIntents.networkSettings()) },
                    modifier = modifier,
                )
            }
            is Screen.Editor -> RuleEditorScreen(
                ruleId = current.ruleId,
                onDone = { screen = Screen.Home },
                modifier = modifier,
            )
            Screen.Stats -> {
                BackHandler { screen = Screen.Home }
                StatsScreen(onOpenBackgroundApps = { screen = Screen.BackgroundApps }, modifier = modifier)
            }
            Screen.BackgroundApps -> {
                BackHandler { screen = Screen.Stats }
                BackgroundAppsScreen(onDone = { screen = Screen.Stats }, modifier = modifier)
            }
            Screen.Home -> HomeScreen(
                onHealthCheck = { screen = Screen.Setup },
                onNewRule = { screen = Screen.Editor(0) },
                onEditRule = { screen = Screen.Editor(it) },
                modifier = modifier,
            )
        }
    }
}
