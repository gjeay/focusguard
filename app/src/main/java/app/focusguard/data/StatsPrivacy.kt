package app.focusguard.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stats only (rules and limits are never affected), per item key ("app:<package>" or "web:<domain>"):
 * - blurred: name and icon blurred in the Stats list,
 * - hidden: left out of Stats (totals, charts, list) until shown again,
 * - deleted: its counted history is removed; [deleted] tells the service to drop what it holds in memory.
 */
@Singleton
class StatsPrivacy @Inject constructor(
    @ApplicationContext context: Context,
    private val log: ActivityLog,
) {
    private val prefs = context.getSharedPreferences("stats_privacy", Context.MODE_PRIVATE)

    private val _blurred = MutableStateFlow(read(BLURRED))
    val blurred: StateFlow<Set<String>> = _blurred.asStateFlow()

    private val _hidden = MutableStateFlow(read(HIDDEN))
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    private val _deleted = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val deleted: SharedFlow<String> = _deleted.asSharedFlow()

    fun setBlurred(key: String, on: Boolean) {
        if (write(BLURRED, _blurred, key, on)) {
            log.record(key, if (on) ActivityLog.ACTION_BLURRED else ActivityLog.ACTION_UNBLURRED)
        }
    }

    fun setHidden(key: String, on: Boolean) {
        if (write(HIDDEN, _hidden, key, on)) {
            log.record(key, if (on) ActivityLog.ACTION_HIDDEN else ActivityLog.ACTION_UNHIDDEN)
        }
    }

    fun announceDeleted(key: String) {
        _deleted.tryEmit(key)
    }

    private fun read(name: String): Set<String> = prefs.getStringSet(name, emptySet()).orEmpty().toSet()

    /** True if something changed. */
    private fun write(name: String, flow: MutableStateFlow<Set<String>>, key: String, on: Boolean): Boolean {
        val next = if (on) flow.value + key else flow.value - key
        if (next == flow.value) return false
        prefs.edit().putStringSet(name, next).apply()
        flow.value = next
        return true
    }

    private companion object {
        const val BLURRED = "blurred"
        const val HIDDEN = "hidden"
    }
}
