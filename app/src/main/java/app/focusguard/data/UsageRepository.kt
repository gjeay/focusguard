package app.focusguard.data

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UsageRepository @Inject constructor(private val dao: UsageDao) {
    suspend fun save(slots: List<UsageSlotEntity>) = dao.save(slots)

    suspend fun forDay(date: LocalDate): List<UsageSlotEntity> = dao.forDay(date.toString())

    companion object {
        const val KIND_RULE = "rule"
        const val KIND_APP = "app"
        const val KIND_WEB = "web"
    }
}
