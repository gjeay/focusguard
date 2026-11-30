package app.focusguard.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules ORDER BY position, id")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules WHERE id = :id")
    suspend fun get(id: Long): RuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(rule: RuleEntity): Long

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE rules SET pausedUntil = :until WHERE id = :id")
    suspend fun setPausedUntil(id: Long, until: String)

    @Query("SELECT * FROM rules ORDER BY position, id")
    suspend fun all(): List<RuleEntity>

    @Query("SELECT COALESCE(MAX(position), 0) FROM rules")
    suspend fun maxPosition(): Int

    @Query("UPDATE rules SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)
}
