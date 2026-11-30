package app.focusguard.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * Foreground time and opens for one hour of one day.
 * kind "rule" (item = rule id, app + websites together, used for budgets),
 * "app" (item = package name) or "web" (item = domain), used for the analytics.
 */
@Entity(tableName = "usage_slots", primaryKeys = ["kind", "item", "day", "hour"])
data class UsageSlotEntity(
    val kind: String,
    val item: String,
    /** ISO date, e.g. 2026-11-30 (local time). */
    val day: String,
    val hour: Int,
    val seconds: Long,
    val opens: Int,
)

@Dao
interface UsageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(slots: List<UsageSlotEntity>)

    @Query("SELECT * FROM usage_slots WHERE day = :day")
    suspend fun forDay(day: String): List<UsageSlotEntity>
}

/** One domain of the adult-content blocklist. */
@Entity(tableName = "blocklist")
data class BlockedDomain(@PrimaryKey val domain: String)

@Dao
interface BlocklistDao {
    @Query("SELECT COUNT(*) FROM blocklist WHERE domain IN (:candidates)")
    suspend fun countMatches(candidates: List<String>): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(domains: List<BlockedDomain>)

    @Query("DELETE FROM blocklist")
    suspend fun clear()
}
