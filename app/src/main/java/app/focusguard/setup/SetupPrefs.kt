package app.focusguard.setup

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Remembers the steps the user confirmed by hand (those Android cannot check). */
@Singleton
class SetupPrefs @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("setup", Context.MODE_PRIVATE)

    fun isConfirmed(id: StepId): Boolean = prefs.getBoolean(key(id), false)

    fun setConfirmed(id: StepId, value: Boolean) {
        prefs.edit().putBoolean(key(id), value).apply()
    }

    private fun key(id: StepId) = "confirmed_${id.name}"
}
