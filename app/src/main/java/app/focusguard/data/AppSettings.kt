package app.focusguard.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** On/off settings from the Settings screen. */
@Singleton
class AppSettings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _backgroundInTotals = MutableStateFlow(prefs.getBoolean(BACKGROUND_IN_TOTALS, false))
    /** Stats: add background use (audio, mini player) to totals, comparisons and targets. Off by default. */
    val backgroundInTotals: StateFlow<Boolean> = _backgroundInTotals.asStateFlow()

    private val _limitWarnings = MutableStateFlow(prefs.getBoolean(LIMIT_WARNINGS, true))
    /** "1 minute left" message before a daily limit or a session ends. */
    val limitWarnings: StateFlow<Boolean> = _limitWarnings.asStateFlow()

    private val _pauseMessages = MutableStateFlow(prefs.getBoolean(PAUSE_MESSAGES, true))
    /** Message when a background player is paused because its app is blocked. */
    val pauseMessages: StateFlow<Boolean> = _pauseMessages.asStateFlow()

    fun setBackgroundInTotals(on: Boolean) = write(BACKGROUND_IN_TOTALS, _backgroundInTotals, on)
    fun setLimitWarnings(on: Boolean) = write(LIMIT_WARNINGS, _limitWarnings, on)
    fun setPauseMessages(on: Boolean) = write(PAUSE_MESSAGES, _pauseMessages, on)

    private fun write(name: String, flow: MutableStateFlow<Boolean>, on: Boolean) {
        prefs.edit().putBoolean(name, on).apply()
        flow.value = on
    }

    private companion object {
        const val BACKGROUND_IN_TOTALS = "background_in_totals"
        const val LIMIT_WARNINGS = "limit_warnings"
        const val PAUSE_MESSAGES = "pause_messages"
    }
}
