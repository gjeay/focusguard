package app.focusguard.data

import app.focusguard.stats.Category
import app.focusguard.stats.UsageRow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class UsageRepository @Inject constructor(
    private val dao: UsageDao,
    private val categoryDao: CategoryDao,
) {
    suspend fun save(slots: List<UsageSlotEntity>) = dao.save(slots)

    suspend fun forDay(date: LocalDate): List<UsageSlotEntity> = dao.forDay(date.toString())

    /** App and website usage between [from] and [to] (included), live. */
    fun observeItems(from: LocalDate, to: LocalDate): Flow<List<UsageRow>> =
        dao.observeItems(from.toString(), to.toString()).map { list ->
            list.mapNotNull { row ->
                val date = runCatching { LocalDate.parse(row.day) }.getOrNull() ?: return@mapNotNull null
                if (row.kind == KIND_BACKGROUND) {
                    UsageRow("app:${row.item}", date, row.hour, row.seconds, 0, background = true)
                } else {
                    UsageRow("${row.kind}:${row.item}", date, row.hour, row.seconds, row.opens)
                }
            }
        }

    /** First day with app or website usage (null = nothing counted yet). Limits the Stats arrows. */
    fun observeFirstDay(): Flow<LocalDate?> =
        dao.observeFirstDay().map { day -> day?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }

    /** The user's own categories, by item key. */
    fun observeCategories(): Flow<Map<String, Category>> =
        categoryDao.observeAll().map { list ->
            list.mapNotNull { e -> runCatching { Category.valueOf(e.category) }.getOrNull()?.let { e.item to it } }.toMap()
        }

    suspend fun setCategory(key: String, category: Category) =
        categoryDao.save(CategoryEntity(key, category.name))

    /** Removes the user's own category: the item goes back to the automatic one. */
    suspend fun clearCategory(key: String) = categoryDao.delete(key)

    /** Deletes the Stats history of "app:<package>" (screen + background) or "web:<domain>". */
    suspend fun deleteItem(key: String) {
        val item = key.substringAfter(':')
        val kinds = if (key.startsWith("app:")) listOf(KIND_APP, KIND_BACKGROUND) else listOf(KIND_WEB)
        dao.deleteItem(kinds, item)
    }

    companion object {
        const val KIND_RULE = "rule"
        const val KIND_RULE_BACKGROUND = "rulebg"
        const val KIND_BACKGROUND = "bg"
        const val KIND_APP = "app"
        const val KIND_WEB = "web"
    }
}
