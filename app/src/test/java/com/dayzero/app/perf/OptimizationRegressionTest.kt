package com.dayzero.app.perf

import android.app.Application
import android.content.Context
import androidx.room.InvalidationTracker
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dayzero.app.data.local.*
import com.dayzero.app.data.repo.PaymentIngestor
import com.dayzero.app.domain.*
import com.dayzero.app.domain.money.PaymentNotification
import com.dayzero.app.support.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.security.MessageDigest
import java.util.Random
import java.util.concurrent.atomic.AtomicInteger

/** Proves the Phase 7 query rewrites return exactly what the old queries / in-memory logic did. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class OptimizationRegressionTest {
    private lateinit var db: DayZeroDatabase
    private val day = 86_400_000L

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), DayZeroDatabase::class.java).allowMainThreadQueries().build()
    }
    @After fun tearDown() = db.close()

    private fun seedTasks(n: Int): List<TaskEntity> {
        val r = Random(42)
        val list = (0 until n).map { i ->
            val deadline = r.nextInt(10) * day + r.nextInt(24) * 3_600_000L
            val status = TaskStatus.entries[r.nextInt(3)]
            TaskEntity(
                name = "t${r.nextInt(30)}", priority = Priority.entries[r.nextInt(4)], startTime = deadline - 1_800_000, deadline = deadline,
                originalDeadline = deadline, status = status,
                // DONE tasks: sometimes no completedAt (falls back to deadline), sometimes completed far from the deadline.
                completedAt = if (status == TaskStatus.DONE && r.nextInt(4) != 0) deadline + (r.nextInt(5) - 2) * day else null,
            )
        }
        runBlocking { db.taskDao().insertAll(list) }
        return list
    }

    @Test fun observeForDay_returnsTheSameRowsInTheSameOrderAsTheOriginalPredicate() = runBlocking {
        seedTasks(600)
        val all = db.taskDao().observeAll().first()
        for (d in 0..11) {
            val start = d * day; val end = start + day
            val expected = all.filter { (it.deadline >= start && it.deadline < end) || (it.status != TaskStatus.DONE && it.deadline < start) }
                .sortedWith(compareBy<TaskEntity> { it.deadline }.thenBy { it.id }).map { it.id }
            assertEquals("window day $d", expected, db.taskDao().observeForDay(start, end).first().map { it.id })
        }
    }

    @Test fun observeBoard_buildsTheIdenticalBoardToLoadingEveryTask() = runBlocking {
        seedTasks(600)
        val all = db.taskDao().observeAll().first()
        for (d in 0..11) for (hour in listOf(0, 7, 19)) {
            val from = d * day; val to = from + day; val now = from + hour * 3_600_000L
            val full = TaskBoard.build(all, now, from, to)
            val sliced = TaskBoard.build(db.taskDao().observeBoard(from, to).first(), now, from, to)
            assertEquals("day $d hour $hour", full, sliced)
        }
        // And it really loads fewer rows than the whole table.
        assertTrue(db.taskDao().observeBoard(0, day).first().size < all.size)
    }

    @Test fun transactionPages_areThePrefixOfTheFullList() = runBlocking {
        val r = Random(5)
        val tx = (0 until 300).map { i ->
            TransactionEntity(amountMinor = 100L + i, type = TransactionType.EXPENSE, timestamp = r.nextInt(5) * day + r.nextInt(1000), dayKey = "2025-01-0${1 + r.nextInt(5)}", dedupeKey = "k$i")
        }
        db.transactionDao().insertAll(tx)
        val full = db.transactionDao().observeBetween("2025-01-01", "2025-01-05").first().map { it.id }
        assertEquals(full.take(50), db.transactionDao().observeAllPage(50).first().map { it.id })
        for (limit in listOf(1, 10, 100, 299, 300, 1000)) {
            assertEquals("limit $limit", full.take(limit), db.transactionDao().observePage("2025-01-01", "2025-01-05", limit).first().map { it.id })
        }
    }

    @Test fun historyPages_areThePrefixOfTheFullList() = runBlocking {
        val r = Random(9)
        db.taskHistoryDao().insertAll((0 until 250).map { TaskHistoryEntity(taskId = it.toLong(), taskName = "n$it", event = "E", timestamp = r.nextInt(100_000).toLong(), dayKey = "2025-01-0${1 + r.nextInt(5)}") })
        val full = db.taskHistoryDao().observeBetween("2025-01-01", "2025-01-05").first().map { it.id }
        assertEquals(full.take(60), db.taskHistoryDao().observeAllPage(60).first().map { it.id })
        for (limit in listOf(1, 50, 100, 250)) {
            assertEquals(full.take(limit), db.taskHistoryDao().observePage("2025-01-01", "2025-01-05", limit).first().map { it.id })
        }
    }

    @Test fun fingerprint_isByteForByteTheOldHexEncoding() {
        val n = PaymentNotification("com.pay", "0|com.pay|7", 1_700_000_000_123, "Title", "Paid ₹10 to X", "big", null, listOf("a", "b"))
        val d = MessageDigest.getInstance("SHA-256")
        d.update("${n.pkg}|${n.sbnKey}|${n.postTime}|".toByteArray()); d.update(n.combined().toByteArray())
        val old = d.digest().joinToString("") { "%02x".format(it) }
        assertEquals(old, PaymentIngestor.fingerprint(n))
        assertEquals(64, old.length)
    }

    @Test fun refreshWithNothingNew_doesNotRewriteUsageRows() {
        val e = ScreenEnv()
        try {
            e.limit(IG, 30)
            e.source.all += resumed(T0, IG)
            e.at(10); e.refresh()
            // Count real row writes with SQL triggers (REPLACE fires the INSERT trigger), independent of Room's async invalidation.
            val sql = e.db.openHelper.writableDatabase
            sql.execSQL("CREATE TABLE IF NOT EXISTS write_log (n INTEGER)")
            sql.execSQL("CREATE TRIGGER IF NOT EXISTS log_usage AFTER INSERT ON app_usage BEGIN INSERT INTO write_log VALUES (1); END")
            fun writes(): Long = sql.query("SELECT COUNT(*) FROM write_log").use { it.moveToFirst(); it.getLong(0) }
            val before = writes()
            e.refresh(); e.refresh()
            assertEquals("identical refreshes must not rewrite app_usage", before, writes())
            e.at(11); e.refresh()
            assertTrue("a real change still writes", writes() > before)
            assertEquals(11 * MIN, e.row(IG)!!.usageMs)
        } finally { e.close() }
    }
}
