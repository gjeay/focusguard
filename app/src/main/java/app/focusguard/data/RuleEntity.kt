package app.focusguard.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One rule = one target group + one condition (ALWAYS or SCHEDULE) for now.
 * Budgets and open limits (M4) will add columns.
 */
@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Package names, comma-separated. */
    val packages: String,
    /** Website domains (subdomains included), comma-separated. Added in database version 2. */
    val domains: String = "",
    /** "ALWAYS" or "SCHEDULE". */
    val kind: String,
    /** Bit 0 = Monday ... bit 6 = Sunday. */
    val days: Int,
    val startMinute: Int,
    val endMinute: Int,
    val enabled: Boolean = true,
)
