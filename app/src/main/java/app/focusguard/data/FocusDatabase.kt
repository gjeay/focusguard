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

@Database(entities = [RuleEntity::class], version = 2, exportSchema = false)
abstract class FocusDatabase : RoomDatabase() {
    abstract fun ruleDao(): RuleDao
}

/** v2 (M3): websites in rules. Keeps the rules already on the phone. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE rules ADD COLUMN domains TEXT NOT NULL DEFAULT ''")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): FocusDatabase =
        Room.databaseBuilder(context, FocusDatabase::class.java, "focusguard.db")
            .addMigrations(MIGRATION_1_2)
            .build()

    @Provides
    fun ruleDao(db: FocusDatabase): RuleDao = db.ruleDao()
}
