package app.focusguard.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Per app: does "background use" count (audio playing with the app not on screen, screen on or off,
 * and the picture-in-picture mini player)? On by default for audio and video apps, off for all others
 * (so Waze or Maps navigating in a mini player are not counted).
 */
@Singleton
class BackgroundApps @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("background_apps", Context.MODE_PRIVATE)
    private val _overrides = MutableStateFlow(readOverrides())
    /** Only the apps the user changed. */
    val overrides: StateFlow<Map<String, Boolean>> = _overrides.asStateFlow()

    fun isCounted(packageName: String): Boolean = isCounted(packageName, _overrides.value)

    fun set(packageName: String, counted: Boolean) {
        prefs.edit().putBoolean(packageName, counted).apply()
        _overrides.value = readOverrides()
    }

    private fun readOverrides(): Map<String, Boolean> =
        prefs.all.mapNotNull { (k, v) -> (v as? Boolean)?.let { k to it } }.toMap()

    companion object {
        /** Counted unless the user turns them off. */
        val DEFAULT_ON: Set<String> = setOf(
            "com.google.android.youtube",
            "app.revanced.android.youtube", // YouTube ReVanced
            "app.rvx.android.youtube", // YouTube ReVanced Extended
            "com.google.android.apps.youtube.music",
            "app.revanced.android.apps.youtube.music",
            "com.spotify.music",
            "com.audible.application",
            "au.com.shiftyjelly.pocketcasts",
            "com.bambuna.podcastaddict",
            "deezer.android.app",
        )

        fun isCounted(packageName: String, overrides: Map<String, Boolean>): Boolean =
            overrides[packageName] ?: (packageName in DEFAULT_ON)
    }
}
