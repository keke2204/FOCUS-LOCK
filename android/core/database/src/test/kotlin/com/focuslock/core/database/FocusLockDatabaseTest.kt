package com.focuslock.core.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.focuslock.core.common.model.FocusSessionStatus
import com.focuslock.core.common.validation.ValidationResult
import com.focuslock.core.database.entity.UsageIntervalEntity
import com.focuslock.core.database.repository.FocusLockDataRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class FocusLockDatabaseTest {

    private lateinit var db: FocusLockDatabase
    private lateinit var repository: FocusLockDataRepository
    private var fakeNowMs = 1_765_100_000_000L

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FocusLockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FocusLockDataRepository(
            database = db,
            clockMs = { fakeNowMs },
            zoneProvider = { ZoneId.of("UTC") }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `instagram 10m allowance persists and deduplicates usage intervals`() = runTest {
        repository.ensureDefaultsInitialized()
        val res = repository.saveAllowance(
            packageName = "com.instagram.android",
            appName = "Instagram",
            dailyLimitMinutes = 10,
            activeDaysMask = 127,
            isPaused = false,
            autoRestrict = true,
            recoveryCooldownMinutes = 5
        )
        assertTrue(res is ValidationResult.Valid)

        val allowance = repository.getAllowancesOnce().first { it.packageName == "com.instagram.android" }
        assertEquals(10, allowance.dailyLimitMinutes)

        // Insert interval twice -> duplicate ignored
        val interval = UsageIntervalEntity(
            packageName = "com.instagram.android",
            dayKey = "2026-12-07",
            intervalStartEpochMs = 100_000L,
            intervalEndEpochMs = 460_000L,
            durationSeconds = 360L,
            recordedAtEpochMs = fakeNowMs
        )
        repository.recordUsageIntervals("2026-12-07", listOf(interval))
        repository.recordUsageIntervals("2026-12-07", listOf(interval))

        val dayUsage = repository.getUsageForDayOnce("2026-12-07")
        assertEquals(1, dayUsage.size)
        assertEquals(360L, dayUsage.first().totalSeconds)
    }

    @Test
    fun `focus session lifecycle does not restore or modify consumed daily allowances`() = runTest {
        repository.ensureDefaultsInitialized()
        repository.saveAllowance("com.instagram.android", "Instagram", 10, 127, false, true, 5)
        repository.upsertDailyUsageRecordsDirect("2026-12-07", mapOf("com.instagram.android" to (600L to fakeNowMs)))

        val started = repository.startFocusSession("25m Focus", 25, listOf("com.instagram.android")).getOrThrow()
        repository.upsertFocusSession(started.copy(status = FocusSessionStatus.COMPLETED.name, endedAtEpochMs = fakeNowMs + 1_500_000L))

        val dayUsage = repository.getUsageForDayOnce("2026-12-07")
        assertEquals(600L, dayUsage.first().totalSeconds)
    }

    @Test
    fun `export and permanent deletion round-trip cleanly`() = runTest {
        repository.ensureDefaultsInitialized()
        repository.saveAllowance("com.instagram.android", "Instagram", 10, 127, false, true, 5)
        val exported = repository.exportAllAsJson()
        assertTrue(exported.contains("com.instagram.android"))

        repository.permanentlyDeleteAllData()
        assertTrue(repository.getAllApplicationsOnce().isEmpty())
        assertTrue(repository.getAllowancesOnce().isEmpty())
        assertFalse(repository.exportAllAsJson().contains("com.instagram.android"))
    }

    @Test
    fun `database migration 1 to 2 adds recoveryCooldownMinutes without data loss`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS daily_allowances (
                                packageName TEXT NOT NULL PRIMARY KEY,
                                dailyLimitMinutes INTEGER NOT NULL,
                                activeDaysMask INTEGER NOT NULL,
                                isPaused INTEGER NOT NULL,
                                autoRestrict INTEGER NOT NULL,
                                updatedAtEpochMs INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO daily_allowances VALUES ('com.instagram.android', 10, 127, 0, 1, 1000)"
                        )
                    }

                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val v1Db = helper.writableDatabase
        FocusLockDatabase.MIGRATION_1_2.migrate(v1Db)
        val cursor = v1Db.query("SELECT dailyLimitMinutes, recoveryCooldownMinutes FROM daily_allowances WHERE packageName = 'com.instagram.android'")
        assertTrue(cursor.moveToFirst())
        assertEquals(10, cursor.getInt(0))
        assertEquals(5, cursor.getInt(1))
        cursor.close()
        helper.close()
        context.deleteDatabase(dbName)
    }
}
