package app.focusguard

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.focusguard.setup.SetupIntents
import app.focusguard.setup.SetupScreen
import app.focusguard.setup.SetupViewModel
import app.focusguard.setup.StepId
import app.focusguard.ui.HomeScreen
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

@Composable
private fun AppRoot(vm: SetupViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val steps by vm.steps.collectAsStateWithLifecycle()

    // The user comes back from Settings: re-check every permission.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // Refused before: Android no longer shows the dialog, so open the settings instead.
        if (!granted) SetupIntents.open(context, SetupIntents.forStep(context, StepId.NOTIFICATIONS))
        vm.refresh()
    }

    var showSetup by rememberSaveable { mutableStateOf(false) }
    val allDone = steps.all { it.done }

    Scaffold { padding ->
        val modifier = Modifier.padding(padding)
        if (!allDone || showSetup) {
            SetupScreen(
                steps = steps,
                onOpen = { id ->
                    if (id == StepId.NOTIFICATIONS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        SetupIntents.open(context, SetupIntents.forStep(context, id))
                    }
                },
                onOpenAppInfo = { SetupIntents.open(context, listOf(SetupIntents.appInfo(context))) },
                onConfirm = vm::setConfirmed,
                onContinue = { showSetup = false },
                modifier = modifier,
            )
        } else {
            HomeScreen(onHealthCheck = { showSetup = true }, modifier = modifier)
        }
    }
}
