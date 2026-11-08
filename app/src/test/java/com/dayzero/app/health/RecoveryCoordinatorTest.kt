package com.dayzero.app.health

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dayzero.app.data.local.AppUsageEntity
import com.dayzero.app.data.local.NotificationSeenEntity
import com.dayzero.app.data.repo.TaskResult
import com.dayzero.app.domain.DayKeys
import com.dayzero.app.domain.TransactionType
import com.dayzero.app.domain.health.HealthKind
import com.dayzero.app.domain.money.TxCategory
import com.dayzero.app.data.repo.TransactionDraft
import com.dayzero.app.support.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class RecoveryCoordinatorTest {
    private lateinit var e: RecoveryEnv
    @Before fun setUp() { e = RecoveryEnv() }
    @After fun tearDown() { e.close() }

    private fun newTask() = runBlocking { (e.base.repo.create(draft()) as TaskResult.Ok).id }
    private val today get() = DayKeys.keyFor(e.clock.now(), 0)

    // ---- device restart: alarms are lost, the database is not
    @Test fun afterRestart_pendingRemindersAreRearmedFromTheDatabase() {
        val id = newTask()
        e.base.scheduler.scheduled.clear()                       // a reboot wipes every OS alarm
        assertTrue(runBlocking { e.coordinator().recover() }.ok)
        assertEquals(listOf(id), e.base.scheduler.scheduled.map { it.id }.distinct())
    }
    @Test fun afterRestart_reminderThatCameDueWhilePoweredOff_firesOnceOnly() {
        val id = newTask()
        e.clock.advance(35 * MIN)                                // phone was off past the first alert
        val c = e.coordinator()
        runBlocking { c.recover(); c.recover(); c.recover() }
        assertEquals(1, e.base.notifier.checkIns.count { it.id == id })
    }
    @Test fun afterRestart_overdueNoticeFiresOnce() {
        val id = newTask()
        e.clock.advance(5 * HOUR)
        val c = e.coordinator()
        runBlocking { c.recover(); c.recover() }
        assertEquals(1, e.base.notifier.overdues.count { it.id == id })
    }
    @Test fun afterRestart_transactionHistoryIsPreserved_andBudgetRecalculated() {
        runBlocking {
            e.budgets.setBudget(10000)
            e.tx.addManual(TransactionDraft(4000, "A", TxCategory.FOOD, e.clock.now(), TransactionType.EXPENSE))
            e.tx.addManual(TransactionDraft(7000, "B", null, e.clock.now(), TransactionType.EXPENSE))
        }
        assertEquals(1, e.alerts.shown.size)
        runBlocking { e.coordinator().recover() }
        assertEquals(2, runBlocking { e.db.transactionDao().getAll() }.size)
        assertEquals(11000L, runBlocking { e.db.transactionDao().spentFor(today) })
        assertEquals("a restart must not announce the same crossing again", 1, e.alerts.shown.size)
    }
    @Test fun recoveryRecalculatesBudgetThatChangedBehindItsBack() {
        runBlocking { e.budgets.setBudget(10000) }
        runBlocking { e.db.transactionDao().insert(com.dayzero.app.data.local.TransactionEntity(amountMinor = 15000, type = TransactionType.EXPENSE, timestamp = e.clock.now(), dayKey = today)) }
        runBlocking { e.coordinator().recover() }
        assertEquals(listOf(5000L to "INR"), e.alerts.shown)
        runBlocking { e.db.transactionDao().clear() }
        runBlocking { e.coordinator().recover() }
        assertEquals(1, e.alerts.dismissed)
    }

    // ---- service / monitoring recovery
    @Test fun recovery_syncsServiceAndReconcilesScreenTime() {
        runBlocking { e.coordinator().recover() }
        assertEquals(1, e.monitor.syncs); assertTrue(e.screen.source.calls > 0)
        assertNotNull(e.health.get(HealthKind.MONITOR_OK)); assertNotNull(e.health.get(HealthKind.REMINDER_SYNC)); assertNotNull(e.health.get(HealthKind.RECOVERY))
    }
    @Test fun recovery_asksForListenerRebind() { runBlocking { e.coordinator().recover() }; assertEquals(1, e.rebinder.calls) }
    @Test fun oneFailingStepDoesNotStopTheOthers() {
        val id = newTask(); e.base.scheduler.scheduled.clear()
        e.monitor.fail = true
        val r = runBlocking { e.coordinator().recover() }
        assertEquals(listOf("monitor-service"), r.failed)
        assertEquals(listOf(id), e.base.scheduler.scheduled.map { it.id }.distinct())     // reminders still restored
        assertEquals(1, e.rebinder.calls)                                                 // later steps still ran
        assertNull("not marked healthy when a step failed", e.health.get(HealthKind.RECOVERY))
    }

    // ---- permission revocation and restoration
    @Test fun usageAccessRevoked_thenRestored() {
        e.screen.access.granted = false
        runBlocking { e.coordinator().recover() }
        assertEquals(1, e.screen.notifier.revokedShown); assertNull(e.health.get(HealthKind.MONITOR_OK))
        assertEquals("service control is still consulted so it can stop itself", 1, e.monitor.syncs)
        e.screen.access.granted = true
        runBlocking { e.coordinator().recover() }
        assertTrue(e.screen.notifier.revokedCleared > 0); assertNotNull(e.health.get(HealthKind.MONITOR_OK))
    }

    // ---- housekeeping
    @Test fun maintenance_prunesOldFingerprintsAndOldUsage_keepsRecent() {
        runBlocking {
            e.db.notificationSeenDao().insert(NotificationSeenEntity("old", e.clock.now() - 20L * 24 * 3600_000))
            e.db.notificationSeenDao().insert(NotificationSeenEntity("new", e.clock.now() - 1L * 24 * 3600_000))
            e.db.appUsageDao().upsert(AppUsageEntity(packageName = IG, dayKey = DayKeys.shift(today, -200), usageMs = 1))
            e.db.appUsageDao().upsert(AppUsageEntity(packageName = IG, dayKey = DayKeys.shift(today, -10), usageMs = 1))
            e.coordinator().recover()
            assertEquals(-1L, e.db.notificationSeenDao().insert(NotificationSeenEntity("new", 0)))     // still there
            assertNotEquals(-1L, e.db.notificationSeenDao().insert(NotificationSeenEntity("old", 0)))   // was pruned
            assertNull(e.db.appUsageDao().get(IG, DayKeys.shift(today, -200)))
            assertNotNull(e.db.appUsageDao().get(IG, DayKeys.shift(today, -10)))
        }
    }

    @Test fun concurrentRecoveries_areSerialisedAndDoNotDuplicateAlerts() {
        val id = newTask(); e.clock.advance(35 * MIN)
        val c = e.coordinator()
        runBlocking { (1..8).map { async(Dispatchers.Default) { c.recover() } }.awaitAll() }
        assertEquals(1, e.base.notifier.checkIns.count { it.id == id })
    }
}
