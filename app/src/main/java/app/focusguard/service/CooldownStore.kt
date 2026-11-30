package app.focusguard.service

import android.content.Context
import java.time.LocalDateTime

/** Session-limit cooldowns, kept across service restarts (so restarting does not lift a pause). */
class CooldownStore(context: Context) {
    private val prefs = context.getSharedPreferences("cooldowns", Context.MODE_PRIVATE)

    fun get(ruleId: Long): LocalDateTime? =
        prefs.getString(ruleId.toString(), null)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }

    fun set(ruleId: Long, until: LocalDateTime) {
        prefs.edit().putString(ruleId.toString(), until.toString()).apply()
    }
}
