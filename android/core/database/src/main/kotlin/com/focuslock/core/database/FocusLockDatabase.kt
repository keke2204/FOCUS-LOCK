package com.focuslock.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.focuslock.core.database.dao.DailyAllowanceDao
import com.focuslock.core.database.dao.FocusSessionDao
import com.focuslock.core.database.dao.PermissionStatusDao
import com.focuslock.core.database.dao.ResetConfigurationDao
import com.focuslock.core.database.dao.RestrictionStateDao
import com.focuslock.core.database.dao.SelectedApplicationDao
import com.focuslock.core.database.dao.UsageRecordDao
import com.focuslock.core.database.dao.UserPreferencesDao
import com.focuslock.core.database.entity.DailyAllowanceEntity
import com.focuslock.core.database.entity.FocusSessionEntity
import com.focuslock.core.database.entity.PermissionStatusEntity
import com.focuslock.core.database.entity.ResetConfigurationEntity
import com.focuslock.core.database.entity.RestrictionStateEntity
import com.focuslock.core.database.entity.SelectedApplicationEntity
import com.focuslock.core.database.entity.UsageIntervalEntity
import com.focuslock.core.database.entity.UsageRecordEntity
import com.focuslock.core.database.entity.UserPreferencesEntity

@Database(
    entities = [
        SelectedApplicationEntity::class,
        DailyAllowanceEntity::class,
        UsageRecordEntity::class,
        UsageIntervalEntity::class,
        RestrictionStateEntity::class,
        FocusSessionEntity::class,
        ResetConfigurationEntity::class,
        PermissionStatusEntity::class,
        UserPreferencesEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class FocusLockDatabase : RoomDatabase() {
    abstract fun selectedApplicationDao(): SelectedApplicationDao
    abstract fun dailyAllowanceDao(): DailyAllowanceDao
    abstract fun usageRecordDao(): UsageRecordDao
    abstract fun restrictionStateDao(): RestrictionStateDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun resetConfigurationDao(): ResetConfigurationDao
    abstract fun permissionStatusDao(): PermissionStatusDao
    abstract fun userPreferencesDao(): UserPreferencesDao

    companion object {
        const val DATABASE_NAME = "focus_lock.db"

        /**
         * Explicit migration from schema v1 to v2 adding recoveryCooldownMinutes
         * to daily_allowances without discarding existing user configurations.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE daily_allowances ADD COLUMN recoveryCooldownMinutes INTEGER NOT NULL DEFAULT 5"
                )
            }
        }

        fun create(context: Context): FocusLockDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                FocusLockDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}
