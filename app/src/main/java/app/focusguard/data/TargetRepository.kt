package app.focusguard.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import app.focusguard.stats.ScreenTarget
import app.focusguard.stats.TargetPeriod
import app.focusguard.stats.TargetScope
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Screen-time target (Settings → Stats). Tracking only, never blocks. Database v7. */
@Entity(tableName = "targets")
data class TargetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** DAY, WEEK or MONTH. */
    val period: String,
    /** ALL, DISTRACTING or APP. */
    val scope: String,
    /** Package name for APP, "" otherwise. */
    val packageName: String,
    val minutes: Int,
)

@Dao
interface TargetDao {
    @Query("SELECT * FROM targets ORDER BY id")
    fun observeAll(): Flow<List<TargetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(target: TargetEntity): Long

    @Query("DELETE FROM targets WHERE id = :id")
    suspend fun delete(id: Long)
}

@Singleton
class TargetRepository @Inject constructor(private val dao: TargetDao) {

    fun observeTargets(): Flow<List<ScreenTarget>> = dao.observeAll().map { list ->
        list.mapNotNull { e ->
            val period = runCatching { TargetPeriod.valueOf(e.period) }.getOrNull() ?: return@mapNotNull null
            val scope = runCatching { TargetScope.valueOf(e.scope) }.getOrNull() ?: return@mapNotNull null
            ScreenTarget(e.id, period, scope, e.packageName.takeIf { scope == TargetScope.APP && it.isNotEmpty() }, e.minutes)
        }
    }

    suspend fun save(target: ScreenTarget) {
        dao.save(
            TargetEntity(
                id = target.id,
                period = target.period.name,
                scope = target.scope.name,
                packageName = target.packageName.orEmpty(),
                minutes = target.minutes,
            ),
        )
    }

    suspend fun delete(id: Long) = dao.delete(id)
}
