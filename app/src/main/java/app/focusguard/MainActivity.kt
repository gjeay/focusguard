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
import app.focusguard.settings.SettingsScreen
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
    /** Gear icon, top right of Rules and Stats. */
    data object Settings : Screen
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
    /** Tab to go back to when Settings is closed. */
    var settingsFrom by remember { mutableStateOf<Screen>(Screen.Home) }
    /** The authorization check was opened from Settings (not the first setup). */
    var setupFromSettings by remember { mutableStateOf(false) }
    val openSettings = { from: Screen ->
        settingsFrom = from
        screen = Screen.Settings
    }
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
                val back = {
                    screen = if (setupFromSettings) Screen.Settings else Screen.Home
                    setupFromSettings = false
                }
                BackHandler(enabled = allDone) { back() }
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
                    onContinue = { back() },
                    title = if (setupFromSettings) R.string.health_check else R.string.setup_title,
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
                StatsScreen(onOpenSettings = { openSettings(Screen.Stats) }, modifier = modifier)
            }
            Screen.BackgroundApps -> {
                BackHandler { screen = Screen.Settings }
                BackgroundAppsScreen(onDone = { screen = Screen.Settings }, modifier = modifier)
            }
            Screen.Settings -> {
                BackHandler { screen = settingsFrom }
                SettingsScreen(
                    permissionsDone = steps.count { it.done },
                    permissionsTotal = steps.size,
                    onOpenAuthorizationCheck = {
                        setupFromSettings = true
                        screen = Screen.Setup
                    },
                    onOpenBackgroundApps = { screen = Screen.BackgroundApps },
                    onDone = { screen = settingsFrom },
                    modifier = modifier,
                )
            }
            Screen.Home -> HomeScreen(
                onOpenSettings = { openSettings(Screen.Home) },
                onNewRule = { screen = Screen.Editor(0) },
                onEditRule = { screen = Screen.Editor(it) },
                modifier = modifier,
            )
        }
    }
}
