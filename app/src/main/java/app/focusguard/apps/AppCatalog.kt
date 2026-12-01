package app.focusguard.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class AppInfo(val packageName: String, val label: String, val icon: ImageBitmap)

/**
 * Apps that appear in the launcher (what the user can pick in a rule, and the App categories list).
 * Visible thanks to the LAUNCHER <queries> entry in the manifest. Apps installed or removed later
 * refresh the list ([changes]).
 */
@Singleton
class AppCatalog @Inject constructor(@ApplicationContext private val context: Context) {
    private val mutex = Mutex()
    @Volatile private var cache: List<AppInfo>? = null

    private val infoCache = HashMap<String, AppInfo?>()

    private val _changes = MutableStateFlow(0)
    /** Goes up each time an app is installed, updated or removed. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                cache = null
                intent.data?.schemeSpecificPart?.let { pkg -> synchronized(infoCache) { infoCache.remove(pkg) } }
                _changes.value = _changes.value + 1
            }
        }
        // System broadcasts still arrive with NOT_EXPORTED.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    suspend fun launchableApps(): List<AppInfo> = mutex.withLock {
        cache ?: load().also { cache = it }
    }

    /** Name and icon of any installed app, or null if it is not installed any more. */
    suspend fun appInfo(packageName: String): AppInfo? = withContext(Dispatchers.IO) {
        synchronized(infoCache) { if (infoCache.containsKey(packageName)) return@withContext infoCache[packageName] }
        val pm = context.packageManager
        val info = try {
            val ai = pm.getApplicationInfo(packageName, 0)
            AppInfo(packageName, pm.getApplicationLabel(ai).toString(), pm.getApplicationIcon(ai).toBitmap(96, 96).asImageBitmap())
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
        synchronized(infoCache) { infoCache[packageName] = info }
        info
    }

    /** Home screen apps (launchers): not counted as screen time in the stats. */
    fun homePackages(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet()
    }

    val ownPackage: String get() = context.packageName

    private suspend fun load(): List<AppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { info ->
                AppInfo(
                    packageName = info.packageName,
                    label = pm.getApplicationLabel(info).toString(),
                    icon = pm.getApplicationIcon(info).toBitmap(96, 96).asImageBitmap(),
                )
            }
            .sortedBy { it.label.lowercase() }
    }
}
