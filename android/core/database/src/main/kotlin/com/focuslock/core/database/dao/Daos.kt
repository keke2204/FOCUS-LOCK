package com.focuslock.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.focuslock.core.database.entity.DailyAllowanceEntity
import com.focuslock.core.database.entity.FocusSessionEntity
import com.focuslock.core.database.entity.PermissionStatusEntity
import com.focuslock.core.database.entity.ResetConfigurationEntity
import com.focuslock.core.database.entity.RestrictionStateEntity
import com.focuslock.core.database.entity.SelectedApplicationEntity
import com.focuslock.core.database.entity.UsageIntervalEntity
import com.focuslock.core.database.entity.UsageRecordEntity
import com.focuslock.core.database.entity.UserPreferencesEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SelectedApplicationDao {
    @Query("SELECT * FROM selected_applications ORDER BY isSelected DESC, appName ASC")
    fun observeAll(): Flow<List<SelectedApplicationEntity>>

    @Query("SELECT * FROM selected_applications WHERE isSelected = 1 ORDER BY appName ASC")
    fun observeSelected(): Flow<List<SelectedApplicationEntity>>

    @Query("SELECT * FROM selected_applications WHERE isSelected = 1")
    suspend fun getSelectedOnce(): List<SelectedApplicationEntity>

    @Query("SELECT * FROM selected_applications")
    suspend fun getAllOnce(): List<SelectedApplicationEntity>

    @Query("SELECT * FROM selected_applications WHERE packageName = :packageName")
    suspend fun getByPackage(packageName: String): SelectedApplicationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(apps: List<SelectedApplicationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(app: SelectedApplicationEntity)

    @Query("UPDATE selected_applications SET isSelected = :selected, updatedAtEpochMs = :updatedAt WHERE packageName = :packageName")
    suspend fun setSelected(packageName: String, selected: Boolean, updatedAt: Long)

    @Query("DELETE FROM selected_applications")
    suspend fun deleteAll()
}

@Dao
interface DailyAllowanceDao {
    @Query("SELECT * FROM daily_allowances")
    fun observeAll(): Flow<List<DailyAllowanceEntity>>

    @Query("SELECT * FROM daily_allowances")
    suspend fun getAllOnce(): List<DailyAllowanceEntity>

    @Query("SELECT * FROM daily_allowances WHERE packageName = :packageName")
    suspend fun getByPackage(packageName: String): DailyAllowanceEntity?

    @Query("SELECT * FROM daily_allowances WHERE packageName = :packageName")
    fun observeByPackage(packageName: String): Flow<DailyAllowanceEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(allowance: DailyAllowanceEntity)

    @Query("DELETE FROM daily_allowances WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM daily_allowances")
    suspend fun deleteAll()
}

@Dao
interface UsageRecordDao {
    @Query("SELECT * FROM usage_records WHERE dayKey = :dayKey")
    fun observeForDay(dayKey: String): Flow<List<UsageRecordEntity>>

    @Query("SELECT * FROM usage_records WHERE dayKey = :dayKey")
    suspend fun getForDayOnce(dayKey: String): List<UsageRecordEntity>

    @Query("SELECT * FROM usage_records WHERE dayKey IN (:dayKeys) ORDER BY dayKey ASC")
    fun observeForDays(dayKeys: List<String>): Flow<List<UsageRecordEntity>>

    @Query("SELECT * FROM usage_records ORDER BY dayKey DESC, totalSeconds DESC")
    suspend fun getAllOnce(): List<UsageRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecords(records: List<UsageRecordEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIntervalsIgnoreDuplicates(intervals: List<UsageIntervalEntity>): List<Long>

    @Query("SELECT * FROM usage_intervals WHERE dayKey = :dayKey")
    suspend fun getIntervalsForDay(dayKey: String): List<UsageIntervalEntity>

    @Transaction
    suspend fun replaceDayUsageFromIntervals(dayKey: String, records: List<UsageRecordEntity>) {
        deleteRecordsForDay(dayKey)
        if (records.isNotEmpty()) {
            upsertRecords(records)
        }
    }

    @Query("DELETE FROM usage_records WHERE dayKey = :dayKey")
    suspend fun deleteRecordsForDay(dayKey: String)

    @Query("DELETE FROM usage_records")
    suspend fun deleteAllRecords()

    @Query("DELETE FROM usage_intervals")
    suspend fun deleteAllIntervals()
}

@Dao
interface RestrictionStateDao {
    @Query("SELECT * FROM restriction_states")
    fun observeAll(): Flow<List<RestrictionStateEntity>>

    @Query("SELECT * FROM restriction_states")
    suspend fun getAllOnce(): List<RestrictionStateEntity>

    @Query("SELECT * FROM restriction_states WHERE packageName = :packageName")
    suspend fun getByPackage(packageName: String): RestrictionStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: RestrictionStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(states: List<RestrictionStateEntity>)

    @Query("DELETE FROM restriction_states WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM restriction_states")
    suspend fun deleteAll()
}

@Dao
interface FocusSessionDao {
    @Query("SELECT * FROM focus_sessions ORDER BY startedAtEpochMs DESC")
    fun observeAll(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions ORDER BY startedAtEpochMs DESC")
    suspend fun getAllOnce(): List<FocusSessionEntity>

    @Query("SELECT * FROM focus_sessions WHERE status IN ('RUNNING', 'PAUSED', 'INTERRUPTED') ORDER BY startedAtEpochMs DESC LIMIT 1")
    fun observeActiveSession(): Flow<FocusSessionEntity?>

    @Query("SELECT * FROM focus_sessions WHERE status IN ('RUNNING', 'PAUSED', 'INTERRUPTED') ORDER BY startedAtEpochMs DESC LIMIT 1")
    suspend fun getActiveSessionOnce(): FocusSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: FocusSessionEntity)

    @Query("DELETE FROM focus_sessions")
    suspend fun deleteAll()
}

@Dao
interface ResetConfigurationDao {
    @Query("SELECT * FROM reset_configurations WHERE id = 1")
    fun observeConfig(): Flow<ResetConfigurationEntity?>

    @Query("SELECT * FROM reset_configurations WHERE id = 1")
    suspend fun getConfigOnce(): ResetConfigurationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(config: ResetConfigurationEntity)

    @Query("DELETE FROM reset_configurations")
    suspend fun deleteAll()
}

@Dao
interface PermissionStatusDao {
    @Query("SELECT * FROM permission_statuses")
    fun observeAll(): Flow<List<PermissionStatusEntity>>

    @Query("SELECT * FROM permission_statuses")
    suspend fun getAllOnce(): List<PermissionStatusEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PermissionStatusEntity>)

    @Query("DELETE FROM permission_statuses")
    suspend fun deleteAll()
}

@Dao
interface UserPreferencesDao {
    @Query("SELECT * FROM user_preferences WHERE id = 1")
    fun observePreferences(): Flow<UserPreferencesEntity?>

    @Query("SELECT * FROM user_preferences WHERE id = 1")
    suspend fun getPreferencesOnce(): UserPreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(prefs: UserPreferencesEntity)

    @Query("DELETE FROM user_preferences")
    suspend fun deleteAll()
}
