package app.focusguard.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Foreground time and opens for one hour of one day.
 * kind "rule" (item = rule id, app + websites together, used for budgets), "rulebg" (same, background use),
 * "app" (item = package name), "web" (item = domain) or "bg" (item = package name, background use:
 * audio or mini player while the app is not on screen), used for the analytics.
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

    /** Apps, websites and background use (not rules) between two ISO dates, live: updates when the service saves. */
    @Query("SELECT * FROM usage_slots WHERE kind IN ('app', 'web', 'bg') AND day >= :from AND day <= :to")
    fun observeItems(from: String, to: String): Flow<List<UsageSlotEntity>>

    @Query("SELECT MIN(day) FROM usage_slots WHERE kind IN ('app', 'web', 'bg')")
    fun observeFirstDay(): Flow<String?>

    /** Removes the history of one app or website (rule budgets, kinds rule/rulebg, are kept). */
    @Query("DELETE FROM usage_slots WHERE kind IN (:kinds) AND item = :item")
    suspend fun deleteItem(kinds: List<String>, item: String)
}

/** The user's own category for an app ("app:<package>") or website ("web:<domain>"). Database v4. */
@Entity(tableName = "categories")
data class CategoryEntity(@PrimaryKey val item: String, val category: String)

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(category: CategoryEntity)

    /** Back to the automatic category. */
    @Query("DELETE FROM categories WHERE item = :item")
    suspend fun delete(item: String)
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
