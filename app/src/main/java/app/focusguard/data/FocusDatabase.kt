package app.focusguard.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        RuleEntity::class, UsageSlotEntity::class, BlockedDomain::class, CategoryEntity::class,
        TargetEntity::class, ActivityEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class FocusDatabase : RoomDatabase() {
    abstract fun ruleDao(): RuleDao
    abstract fun usageDao(): UsageDao
    abstract fun blocklistDao(): BlocklistDao
    abstract fun categoryDao(): CategoryDao
    abstract fun targetDao(): TargetDao
    abstract fun activityDao(): ActivityDao
}

/** v4 (M5): the user's categories (distracting / neutral / productive). */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS categories (item TEXT NOT NULL, category TEXT NOT NULL, PRIMARY KEY(item))")
    }
}

/** v2 (M3): websites in rules. Keeps the rules already on the phone. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE rules ADD COLUMN domains TEXT NOT NULL DEFAULT ''")
    }
}

/** v3 (M4): time limits, adult list, usage history, blocklist. Existing schedules stay on. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        listOf("adultList", "scheduleOn", "budgetMinutes", "openLimit", "sessionMinutes", "cooldownMinutes")
            .forEach { db.execSQL("ALTER TABLE rules ADD COLUMN $it INTEGER NOT NULL DEFAULT 0") }
        db.execSQL("UPDATE rules SET scheduleOn = 1 WHERE kind = 'SCHEDULE'")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS usage_slots (kind TEXT NOT NULL, item TEXT NOT NULL, day TEXT NOT NULL, " +
                "hour INTEGER NOT NULL, seconds INTEGER NOT NULL, opens INTEGER NOT NULL, " +
                "PRIMARY KEY(kind, item, day, hour))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS blocklist (domain TEXT NOT NULL, PRIMARY KEY(domain))")
    }
}

/** v5: keywords in rules, and pausing a rule. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE rules ADD COLUMN keywords TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE rules ADD COLUMN pausedUntil TEXT NOT NULL DEFAULT ''")
    }
}

/** v6: order of the rules on the Rules screen (existing rules keep their creation order). */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE rules ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE rules SET position = id")
    }
}

/** v7: screen-time targets, and the log of blocked / hidden / blurred apps. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS targets (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "period TEXT NOT NULL, scope TEXT NOT NULL, packageName TEXT NOT NULL, minutes INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS activity_log (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "item TEXT NOT NULL, action TEXT NOT NULL, detail TEXT NOT NULL, at INTEGER NOT NULL)",
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): FocusDatabase =
        Room.databaseBuilder(context, FocusDatabase::class.java, "focusguard.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
            .build()

    @Provides
    fun ruleDao(db: FocusDatabase): RuleDao = db.ruleDao()

    @Provides
    fun usageDao(db: FocusDatabase): UsageDao = db.usageDao()

    @Provides
    fun categoryDao(db: FocusDatabase): CategoryDao = db.categoryDao()

    @Provides
    fun targetDao(db: FocusDatabase): TargetDao = db.targetDao()

    @Provides
    fun activityDao(db: FocusDatabase): ActivityDao = db.activityDao()
}
