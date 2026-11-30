package app.focusguard.setup

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import app.focusguard.service.MediaListenerService

/** Settings screens for each step. Each list is tried in order; App info is the last resort. */
object SetupIntents {

    fun forStep(context: Context, id: StepId): List<Intent> {
        val pkg = packageUri(context)
        return when (id) {
            StepId.RESTRICTED -> listOf(appInfo(context))
            StepId.ACCESSIBILITY -> listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            StepId.USAGE_ACCESS -> listOf(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkg),
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
            )
            StepId.BATTERY -> listOf(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            )
            StepId.AUTO_LAUNCH -> listOf(appInfo(context))
            StepId.MEDIA_ACCESS -> listOfNotNull(
                // Android 11+: straight to FocusGuard's switch.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        ComponentName(context, MediaListenerService::class.java).flattenToString(),
                    )
                } else {
                    null
                },
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            )
            StepId.NOTIFICATIONS -> listOf(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }

    /** Android has no public shortcut to Private DNS: open the network settings (OnePlus: Connection & sharing). */
    fun networkSettings(): List<Intent> = listOf(
        Intent(Settings.ACTION_WIRELESS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )

    fun appInfo(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context))

    fun open(context: Context, intents: List<Intent>) {
        for (intent in intents + appInfo(context)) {
            try {
                context.startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                // Not on this phone: try the next screen.
            } catch (e: SecurityException) {
                // Some OEM screens are protected: try the next screen.
            }
        }
    }

    private fun packageUri(context: Context): Uri = Uri.fromParts("package", context.packageName, null)
}
