package com.focuslock.enforcement.usagemonitor

import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import android.provider.Settings
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.focuslock.core.common.model.PermissionGrantState
import com.focuslock.core.common.model.UsageMonitoringStatus
import com.focuslock.core.database.FocusLockDatabase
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
import org.robolectric.Shadows
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class AndroidUsageMonitorTest {

    private lateinit var context: Context
    private lateinit var db: FocusLockDatabase
    private lateinit var repository: FocusLockDataRepository
    private lateinit var permissionInspector: AndroidPermissionInspector
    private lateinit var usageMonitor: AndroidUsageMonitor

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FocusLockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FocusLockDataRepository(db, clockMs = { 1_765_100_000_000L }, zoneProvider = { ZoneId.of("UTC") })
        permissionInspector = AndroidPermissionInspector(
            context = context,
            accessibilityServiceClassName = "com.focuslock.app.service.FocusLockAccessibilityService"
        )
        usageMonitor = AndroidUsageMonitor(
            context = context,
            repository = repository,
            permissionInspector = permissionInspector,
            clockMs = { 1_765_100_000_000L },
            zoneProvider = { ZoneId.of("UTC") }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `missing usage access emits PERMISSION_MISSING and zero fabricated usage`() = runTest {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        Shadows.shadowOf(appOps).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
            AppOpsManager.MODE_ERRORED
        )

        val res = usageMonitor.collectTodayUsage()
        assertEquals(UsageMonitoringStatus.PERMISSION_MISSING, res.status)
        assertTrue(res.totalsByPackageSeconds.isEmpty())
    }

    @Test
    fun `accessibility inspection reflects secure settings accurately`() {
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
        assertFalse(permissionInspector.isAccessibilityServiceEnabled())

        Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "${context.packageName}/com.focuslock.app.service.FocusLockAccessibilityService"
        )
        assertTrue(permissionInspector.isAccessibilityServiceEnabled())
        assertEquals(PermissionGrantState.GRANTED, permissionInspector.currentOverview().accessibilityService)
    }
}
