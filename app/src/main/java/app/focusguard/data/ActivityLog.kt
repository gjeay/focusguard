package app.focusguard.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * What happened to an app or website: blocked by a rule, hidden from Stats, blurred, shown again.
 * Kept on the phone only, 30 days. Database v7.
 */
@Entity(tableName = "activity_log")
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** "app:<package>" or "web:<domain>". */
    val item: String,
    /** One of [ActivityLog] ACTION_*. */
    val action: String,
    /** Rule name for a block, "" otherwise. */
    val detail: String,
    /** Epoch milliseconds. */
    val at: Long,
)

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_log ORDER BY at DESC LIMIT 300")
    fun observeRecent(): Flow<List<ActivityEntity>>

    @Insert
    suspend fun add(entry: ActivityEntity)

    @Query("DELETE FROM activity_log WHERE at < :before")
    suspend fun deleteBefore(before: Long)
}

@Singleton
class ActivityLog @Inject constructor(private val dao: ActivityDao) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun observeRecent(): Flow<List<ActivityEntity>> = dao.observeRecent()

    fun record(item: String, action: String, detail: String = "") {
        scope.launch {
            runCatching {
                dao.add(ActivityEntity(item = item, action = action, detail = detail, at = System.currentTimeMillis()))
                dao.deleteBefore(Instant.now().minus(KEEP_DAYS, ChronoUnit.DAYS).toEpochMilli())
            }
        }
    }

    companion object {
        const val ACTION_BLOCKED = "blocked"
        /** A background player paused because its app is blocked. */
        const val ACTION_PAUSED = "paused"
        const val ACTION_HIDDEN = "hidden"
        const val ACTION_UNHIDDEN = "unhidden"
        const val ACTION_BLURRED = "blurred"
        const val ACTION_UNBLURRED = "unblurred"
        private const val KEEP_DAYS = 30L
    }
}
