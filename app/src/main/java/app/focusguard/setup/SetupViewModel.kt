package app.focusguard.setup

import androidx.lifecycle.ViewModel
import app.focusguard.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class SetupViewModel @Inject constructor(
    private val checker: PermissionChecker,
    private val prefs: SetupPrefs,
) : ViewModel() {

    private val _steps = MutableStateFlow(computeSteps())
    val steps: StateFlow<List<SetupStep>> = _steps.asStateFlow()

    /** Called each time the app comes back to the front (the user may have changed a setting). */
    fun refresh() {
        _steps.value = computeSteps()
    }

    fun setConfirmed(id: StepId, value: Boolean) {
        prefs.setConfirmed(id, value)
        refresh()
    }

    private fun computeSteps(): List<SetupStep> = listOf(
        // Cannot be read directly; once accessibility is on, it was necessarily allowed.
        SetupStep(
            StepId.RESTRICTED,
            R.string.step_restricted_title,
            R.string.step_restricted_help,
            prefs.isConfirmed(StepId.RESTRICTED) || checker.isAccessibilityEnabled(),
            manual = true,
        ),
        SetupStep(
            StepId.ACCESSIBILITY,
            R.string.step_accessibility_title,
            R.string.step_accessibility_help,
            checker.isAccessibilityEnabled(),
        ),
        SetupStep(
            StepId.USAGE_ACCESS,
            R.string.step_usage_title,
            R.string.step_usage_help,
            checker.hasUsageAccess(),
        ),
        SetupStep(
            StepId.BATTERY,
            R.string.step_battery_title,
            R.string.step_battery_help,
            checker.isBatteryUnrestricted(),
        ),
        SetupStep(
            StepId.AUTO_LAUNCH,
            R.string.step_autolaunch_title,
            R.string.step_autolaunch_help,
            prefs.isConfirmed(StepId.AUTO_LAUNCH),
            manual = true,
        ),
        SetupStep(
            StepId.NOTIFICATIONS,
            R.string.step_notifications_title,
            R.string.step_notifications_help,
            checker.areNotificationsEnabled(),
        ),
        SetupStep(
            StepId.MEDIA_ACCESS,
            R.string.step_media_title,
            R.string.step_media_help,
            checker.hasMediaAccess(),
        ),
    )
}
