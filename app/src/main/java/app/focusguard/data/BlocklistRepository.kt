package app.focusguard.data

import android.content.Context
import androidx.room.withTransaction
import app.focusguard.web.Domains
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

data class BlocklistStatus(
    val count: Int = 0,
    val updatedAtMillis: Long = 0,
    val updating: Boolean = false,
    val failed: Boolean = false,
)

/**
 * Public adult-content blocklist, stored on the phone (lookups work offline).
 * Source: StevenBlack/hosts "porn-only" alternate (about 77,000 domains on 2026-11-30), refreshed weekly.
 */
@Singleton
class BlocklistRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val db: FocusDatabase,
) {
    private val dao = db.blocklistDao()
    private val prefs = context.getSharedPreferences("blocklist", Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(savedStatus())
    val status: StateFlow<BlocklistStatus> = _status.asStateFlow()

    suspend fun contains(host: String): Boolean = dao.countMatches(Domains.parents(host)) > 0

    /** Downloads the list again. Returns false (and keeps the old list) if it fails. */
    suspend fun update(): Boolean = withContext(Dispatchers.IO) {
        if (_status.value.updating) return@withContext false
        _status.update { it.copy(updating = true, failed = false) }
        val domains = runCatching { download() }.getOrNull()
        if (domains == null || domains.size < MIN_EXPECTED) {
            _status.update { it.copy(updating = false, failed = true) }
            return@withContext false
        }
        db.withTransaction {
            dao.clear()
            domains.chunked(500).forEach { chunk -> dao.insertAll(chunk.map { BlockedDomain(it) }) }
        }
        prefs.edit().putLong(KEY_UPDATED, System.currentTimeMillis()).putInt(KEY_COUNT, domains.size).apply()
        _status.value = savedStatus()
        true
    }

    /** Weekly refresh, only once the user has downloaded the list. */
    suspend fun refreshIfStale() {
        val s = _status.value
        if (s.count > 0 && System.currentTimeMillis() - s.updatedAtMillis > WEEK_MS) update()
    }

    private fun download(): Set<String> {
        val connection = URL(SOURCE_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000
        try {
            check(connection.responseCode == HttpURLConnection.HTTP_OK) { "HTTP ${connection.responseCode}" }
            val domains = HashSet<String>(100_000)
            connection.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line -> Domains.parseBlocklistLine(line)?.let { domains += it } }
            }
            return domains
        } finally {
            connection.disconnect()
        }
    }

    private fun savedStatus() = BlocklistStatus(
        count = prefs.getInt(KEY_COUNT, 0),
        updatedAtMillis = prefs.getLong(KEY_UPDATED, 0),
    )

    private companion object {
        const val SOURCE_URL = "https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/porn-only/hosts"
        const val MIN_EXPECTED = 1_000
        const val WEEK_MS = 7L * 24 * 60 * 60 * 1000
        const val KEY_UPDATED = "updated"
        const val KEY_COUNT = "count"
    }
}
