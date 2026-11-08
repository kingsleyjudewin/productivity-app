package com.dayzero.app.data

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dayzero.app.data.repo.IngestResult
import com.dayzero.app.data.repo.TransactionDraft
import com.dayzero.app.domain.DayKeys
import com.dayzero.app.domain.TransactionType
import com.dayzero.app.domain.money.TxCategory
import com.dayzero.app.health.DatabaseIntegrity
import com.dayzero.app.support.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class ConcurrencyAndConsistencyTest {
    private lateinit var m: MoneyEnv
    @Before fun setUp() { m = MoneyEnv(); runBlocking { m.apps.select(GPAY, "Google Pay") } }
    @After fun tearDown() { m.close() }
    private val today get() = DayKeys.keyFor(m.clock.now(), 0)

    @Test fun manyConcurrentManualWrites_noneLost() {
        runBlocking {
            (1..120).map { i -> async(Dispatchers.Default) { m.tx.addManual(TransactionDraft(100L * i, "m$i", TxCategory.OTHER, m.clock.now(), TransactionType.EXPENSE)) } }.awaitAll()
        }
        assertEquals(120, runBlocking { m.db.transactionDao().getAll() }.size)
        assertEquals(100L * (120 * 121 / 2), runBlocking { m.db.transactionDao().spentFor(today) })
        assertTrue(DatabaseIntegrity.isHealthy(m.db))
    }

    @Test fun concurrentNotificationsMixedWithManualEntries_countExactlyOnce() {
        val results = runBlocking {
            val auto = (1..40).map { i ->
                async(Dispatchers.Default) { m.ingest.process(m.note("Paid ₹${i + 1} to Shop$i. UPI Ref 9000000${1000 + i}", key = "k$i")) }
            }
            val manual = (1..40).map { i -> async(Dispatchers.Default) { m.tx.addManual(TransactionDraft(5L, "man$i", null, m.clock.now(), TransactionType.INCOME)) } }
            val dup = (1..10).map { async(Dispatchers.Default) { m.ingest.process(m.note("Paid ₹2 to Shop1. UPI Ref 90000001001", key = "k1")) } }
            auto.awaitAll() + dup.awaitAll() to manual.awaitAll()
        }.first
        assertEquals("every distinct payment recorded once", 40, results.count { it is IngestResult.Inserted })
        val all = runBlocking { m.db.transactionDao().getAll() }
        assertEquals(80, all.size)
        assertEquals((1..40).sumOf { (it + 1) * 100L }, runBlocking { m.db.transactionDao().spentFor(today) })
        assertEquals(all.size, all.map { it.id }.toSet().size)
    }

    @Test fun concurrentBudgetChangesAndSpending_endConsistent_andAlertAtMostOncePerCrossing() {
        runBlocking { m.budgets.setBudget(10_000) }
        runBlocking {
            (1..30).map { i ->
                async(Dispatchers.Default) {
                    if (i % 5 == 0) m.budgets.setBudget(10_000L + i)
                    else m.tx.addManual(TransactionDraft(1_000, "x$i", null, m.clock.now(), TransactionType.EXPENSE))
                }
            }.awaitAll()
        }
        val spent = runBlocking { m.db.transactionDao().spentFor(today) }
        val limit = runBlocking { m.budgets.limitFor(today) }
        assertEquals(24_000L, spent); assertTrue(spent > limit)
        assertEquals("one continuous crossing, one alert", 1, m.alerts.shown.size)
        assertNotNull(runBlocking { m.db.budgetDao().get(today) }!!.exceededNotifiedAt)
    }

    // ---- consistency
    @Test fun integrityChecksPassAfterHeavyUse() {
        runBlocking { repeat(50) { i -> m.tx.addManual(TransactionDraft(10L + i, "n", null, m.clock.now(), TransactionType.EXPENSE)) } }
        val h = m.db.openHelper.readableDatabase
        h.query("PRAGMA integrity_check").use { c -> assertTrue(c.moveToFirst()); assertEquals("ok", c.getString(0)) }
        h.query("PRAGMA foreign_key_check").use { assertFalse("no foreign keys exist by design, so no violations", it.moveToFirst()) }
        assertTrue(DatabaseIntegrity.isHealthy(m.db))
    }
    @Test fun uniqueConstraintsHold() {
        val dao = m.db.transactionDao()
        val t = com.dayzero.app.data.local.TransactionEntity(amountMinor = 1, type = TransactionType.EXPENSE, timestamp = 1, dayKey = "2026-11-08", dedupeKey = "ref:x:1")
        assertTrue(runBlocking { dao.insert(t) } > 0); assertEquals(-1L, runBlocking { dao.insert(t) })
        val u = com.dayzero.app.data.local.AppUsageEntity(packageName = IG, dayKey = "2026-11-08")
        runBlocking { m.db.appUsageDao().upsert(u); m.db.appUsageDao().upsert(u.copy(id = 0, usageMs = 9)) }
        assertEquals("upsert replaces; still one row per app per day", 1, runBlocking { m.db.appUsageDao().getAll() }.size)
    }
    @Test fun historyOutlivesDeletedTask_byDesign() {
        val id = runBlocking { m.base.repo.create(draft()) }.let { (it as com.dayzero.app.data.repo.TaskResult.Ok).id }
        runBlocking { m.base.repo.delete(id) }
        assertTrue(runBlocking { m.db.taskHistoryDao().getAll() }.any { it.taskId == id })
    }
    @Test fun corruptDatabaseFile_isSetAsideNotDeleted_andFlagged() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.deleteDatabase("corrupt.db")
        val store = com.dayzero.app.domain.health.InMemoryHealthStore()
        fun open() = androidx.room.Room.databaseBuilder(ctx, com.dayzero.app.data.local.DayZeroDatabase::class.java, "corrupt.db")
            .openHelperFactory(com.dayzero.app.data.local.QuarantineOpenHelperFactory(store, { 12345L }))
            .allowMainThreadQueries().build()
        val good = open()
        runBlocking { good.budgetDao().upsert(com.dayzero.app.data.local.BudgetEntity("2026-11-08", 1, "INR")) }
        assertTrue(DatabaseIntegrity.isHealthy(good)); good.close()
        val f = ctx.getDatabasePath("corrupt.db")
        val garbage = ByteArray(8192) { (it * 31).toByte() }
        f.writeBytes(garbage)
        java.io.File(f.path + "-wal").delete(); java.io.File(f.path + "-shm").delete()

        val reopened = open()
        assertTrue("the app still works on a fresh database", DatabaseIntegrity.isHealthy(reopened))
        assertEquals(0, runBlocking { reopened.budgetDao().getAll() }.size)
        assertEquals("the event is recorded for Device Health", 12345L, store.get(com.dayzero.app.domain.health.HealthKind.DB_QUARANTINED))
        val kept = java.io.File(f.path + ".corrupt-12345")
        assertTrue("damaged bytes are preserved, not deleted", kept.exists() && kept.readBytes().contentEquals(garbage))
        runCatching { reopened.close() }; ctx.deleteDatabase("corrupt.db"); kept.delete()
    }
    @Test fun uiListQueriesAreBounded() {
        val dao = m.db.transactionDao()
        runBlocking { dao.insertAll((1..1100).map { com.dayzero.app.data.local.TransactionEntity(amountMinor = 1, type = TransactionType.EXPENSE, timestamp = it.toLong(), dayKey = "2026-11-08") }) }
        val shown = runBlocking { dao.observeBetween("0000-01-01", "9999-12-31").first() }
        assertEquals(1000, shown.size)
        assertEquals("the export path still sees all of it", 1100, runBlocking { dao.getAll() }.size)
    }
}
