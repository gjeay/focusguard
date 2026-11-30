package app.focusguard.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One rule = one target group (apps + websites + optional adult list) + its conditions.
 * kind "ALWAYS" = always blocked; otherwise the enabled limits below apply (0 = off).
 */
@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Package names, comma-separated. */
    val packages: String,
    /** Website domains (subdomains included), comma-separated. Database v2. */
    val domains: String = "",
    /** Also every site of the adult-content blocklist. Database v3. */
    val adultList: Boolean = false,
    /** "ALWAYS", or "LIMITS" (v1–v2 rules used "SCHEDULE"). */
    val kind: String,
    val scheduleOn: Boolean = false,
    /** Bit 0 = Monday ... bit 6 = Sunday. */
    val days: Int,
    val startMinute: Int,
    val endMinute: Int,
    val budgetMinutes: Int = 0,
    val openLimit: Int = 0,
    val sessionMinutes: Int = 0,
    val cooldownMinutes: Int = 0,
    val enabled: Boolean = true,
    /** Keywords, comma-separated. Database v5. */
    val keywords: String = "",
    /** ISO local date-time until which the rule is paused, "" = not paused. Database v5. */
    val pausedUntil: String = "",
    /** Order on the Rules screen (smallest first). Database v6. */
    val position: Int = 0,
)
