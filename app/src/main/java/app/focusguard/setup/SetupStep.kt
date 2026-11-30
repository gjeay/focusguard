package app.focusguard.setup

import androidx.annotation.StringRes

enum class StepId { RESTRICTED, ACCESSIBILITY, USAGE_ACCESS, BATTERY, AUTO_LAUNCH, NOTIFICATIONS, MEDIA_ACCESS }

data class SetupStep(
    val id: StepId,
    @StringRes val title: Int,
    @StringRes val help: Int,
    val done: Boolean,
    /** Android has no API to check this one, so the user confirms it by hand. */
    val manual: Boolean = false,
)
