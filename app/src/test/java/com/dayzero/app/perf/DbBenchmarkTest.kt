package com.dayzero.app.perf

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dayzero.app.data.local.*
import com.dayzero.app.domain.Priority
import com.dayzero.app.domain.TaskStatus
import com.dayzero.app.domain.TransactionSource
import com.dayzero.app.domain.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * JVM-host benchmark of the real Room queries on a large file-backed database. Numbers are from the development
 * machine's SQLite through Robolectric, NOT from a Vivo V30: use them for relative before/after comparison and for
 * query plans, never as device latency. Output: build/perf/db-bench.txt
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class DbBenchmarkTest {
    private lateinit var db: DayZeroDatabase
    private val out = StringBuilder()

    private val days = 400
    private val start = LocalDate.of(2025, 1, 1)
    private fun key(i: Int) = start.plusDays(i.toLong()).toString()
    private val today = key(days - 1)
    private val dayMs = 86_400_000L
    private val t0 = 1_735_689_600_000L // 2025-01-01 UTC

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.deleteDatabase("bench.db")
        db = Room.databaseBuilder(ctx, DayZeroDatabase::class.java, "bench.db").allowMainThreadQueries().build()
        seed()
    }

    @After fun tearDown() {
        File("build/perf").mkdirs()
        File("build/perf/db-bench.txt").writeText(out.toString())
        db.close()
    }

    private fun seed() = runBlocking {
        db.runInTransaction {
            val r = java.util.Random(7)
            val tx = ArrayList<TransactionEntity>(60_000)
            for (d in 0 until days) for (n in 0 until 150) {
                val type = when (r.nextInt(100)) { in 0..79 -> TransactionType.EXPENSE; in 80..87 -> TransactionType.INCOME; in 88..91 -> TransactionType.REFUND; in 92..96 -> TransactionType.FAILED; 97 -> TransactionType.PENDING; else -> TransactionType.UNKNOWN }
                tx += TransactionEntity(
                    amountMinor = 1000L + r.nextInt(50) * 100L, type = type, merchant = "Merchant ${r.nextInt(300)}",
                    timestamp = t0 + d * dayMs + n * 500_000L, dayKey = key(d), source = TransactionSource.AUTO,
                    dedupeKey = "ref:$d:$n", category = "FOOD",
                )
            }
            kotlinx.coroutines.runBlocking { db.transactionDao().insertAll(tx) }
            val tasks = ArrayList<TaskEntity>(20_000)
            for (i in 0 until 20_000) {
                val d = i % days
                val deadline = t0 + d * dayMs + (i % 24) * 3_600_000L
                val active = d >= days - 2 && i % 3 == 0
                tasks += TaskEntity(
                    name = "Task $i", priority = Priority.NORMAL, startTime = deadline - 3_600_000, deadline = deadline,
                    originalDeadline = deadline, status = if (active) TaskStatus.NOT_STARTED else TaskStatus.DONE,
                )
            }
            kotlinx.coroutines.runBlocking { db.taskDao().insertAll(tasks) }
            val hist = ArrayList<TaskHistoryEntity>(100_000)
            for (i in 0 until 100_000) {
                val d = i % days
                hist += TaskHistoryEntity(taskId = (i % 20_000).toLong(), taskName = "Task ${i % 20_000}", event = "STATUS", oldValue = "A", newValue = "B", timestamp = t0 + d * dayMs + (i / days) * 1000L, dayKey = key(d))
            }
            kotlinx.coroutines.runBlocking { db.taskHistoryDao().insertAll(hist) }
            val usage = ArrayList<AppUsageEntity>()
            for (d in 0 until days) {
                for (p in 0 until 15) usage += AppUsageEntity(packageName = "pkg.$p", dayKey = key(d), usageMs = 600_000L * p)
                usage += AppUsageEntity(packageName = AppUsageEntity.TOTAL, dayKey = key(d), usageMs = 9_000_000L)
            }
            kotlinx.coroutines.runBlocking { db.appUsageDao().insertAll(usage) }
            for (d in 0 until days step 30) kotlinx.coroutines.runBlocking { db.budgetDao().upsert(BudgetEntity(key(d), 30000, "INR")) }
        }
    }

    private fun plan(label: String, sql: String, vararg args: Any) {
        val c = db.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN $sql", args)
        out.append("PLAN $label\n")
        while (c.moveToNext()) out.append("    ").append(c.getString(c.columnCount - 1)).append('\n')
        c.close()
    }

    private fun bench(label: String, runs: Int = 150, block: suspend () -> Unit) {
        runBlocking { repeat(30) { block() } }
        val t = LongArray(runs)
        runBlocking { for (i in 0 until runs) { val s = System.nanoTime(); block(); t[i] = System.nanoTime() - s } }
        t.sort()
        fun ms(n: Long) = "%.3f".format(n / 1e6)
        out.append("BENCH %-46s median %8s ms   p95 %8s ms   max %8s ms\n".format(label, ms(t[runs / 2]), ms(t[(runs * 0.95).toInt()]), ms(t[runs - 1])))
    }

    @Test fun run() {
        val tx = db.transactionDao(); val tasks = db.taskDao(); val hist = db.taskHistoryDao(); val usage = db.appUsageDao(); val bud = db.budgetDao()
        val dayStart = t0 + (days - 1) * dayMs
        out.append("rows: transactions=60000 tasks=20000 task_history=100000 app_usage=${days * 16} budgets=${days / 30 + 1}\n\n")

        plan("tx spentFor", "SELECT COALESCE(SUM(amountMinor),0) FROM transactions WHERE dayKey = ? AND type = 'EXPENSE'", today)
        plan("tx observeUnknownCount", "SELECT COUNT(*) FROM transactions WHERE type = 'UNKNOWN'")
        plan("tx findByAmountBetween", "SELECT * FROM transactions WHERE amountMinor = ? AND timestamp BETWEEN ? AND ? ORDER BY timestamp DESC", 2000, dayStart, dayStart + dayMs)
        plan("tx observeBetween(30d)", "SELECT * FROM transactions WHERE dayKey BETWEEN ? AND ? ORDER BY timestamp DESC, id DESC LIMIT 1000", key(days - 30), today)
        plan("tasks observeForDay (current query)", "SELECT * FROM tasks WHERE deadline >= ? AND deadline < ? UNION ALL SELECT * FROM tasks WHERE status IN ('NOT_STARTED','IN_PROGRESS') AND deadline < ? ORDER BY deadline ASC, id ASC", dayStart, dayStart + dayMs, dayStart)
        plan("tasks observeBoard (new)", "SELECT * FROM tasks WHERE status IN ('NOT_STARTED','IN_PROGRESS') OR (status = 'DONE' AND COALESCE(completedAt, deadline) >= ? AND COALESCE(completedAt, deadline) < ?) ORDER BY deadline ASC, id ASC", dayStart, dayStart + dayMs)
        plan("tasks observeAll", "SELECT * FROM tasks ORDER BY deadline ASC")
        plan("history observeAll", "SELECT * FROM task_history ORDER BY timestamp DESC, id DESC LIMIT 1000")
        plan("history observeBetween(30d)", "SELECT * FROM task_history WHERE dayKey BETWEEN ? AND ? ORDER BY timestamp DESC, id DESC LIMIT 1000", key(days - 30), today)
        plan("usage observeForDay", "SELECT * FROM app_usage WHERE dayKey = ? ORDER BY usageMs DESC", today)
        plan("usage totalScreen", "SELECT COALESCE(SUM(usageMs),0) FROM app_usage WHERE dayKey = ? AND packageName = '*total*'", today)
        plan("budget limitFor", "SELECT limitMinor FROM budgets WHERE dayKey <= ? ORDER BY dayKey DESC LIMIT 1", today)
        out.append('\n')

        bench("tx spentFor(today)") { tx.spentFor(today) }
        bench("tx observeSpent(today).first") { tx.observeSpent(today).first() }
        bench("tx observeCount(today).first") { tx.observeCount(today).first() }
        bench("tx observeUnknownCount.first") { tx.observeUnknownCount().first() }
        bench("tx observeForDay(today).first") { tx.observeForDay(today).first() }
        bench("tx observeBetween(30d).first (limit 1000)") { tx.observeBetween(key(days - 30), today).first() }
        bench("tx findByAmountBetween(1 day window)") { tx.findByAmountBetween(2000, dayStart, dayStart + dayMs) }
        bench("tasks observeForDay(today).first") { tasks.observeForDay(dayStart, dayStart + dayMs).first() }
        bench("tasks observeBoard(today).first (board query)") { tasks.observeBoard(dayStart, dayStart + dayMs).first() }
        bench("tasks observeAll.first (20k rows; old board load)", runs = 20) { tasks.observeAll().first() }
        bench("tx observePage(30d, 100).first") { tx.observePage(key(days - 30), today, 100).first() }
        bench("history observeAllPage(100).first (All filter)", runs = 40) { hist.observeAllPage(100).first() }
        bench("history observePage(7d, 100).first", runs = 40) { hist.observePage(key(days - 7), today, 100).first() }
        bench("tx observeAllPage(100).first (All filter)", runs = 20) { tx.observeAllPage(100).first() }
        bench("tx observePage(all range, 100) [index range]", runs = 20) { tx.observePage("0000-01-01", "9999-12-31", 100).first() }
        bench("tx observeBetween(all range) OLD All filter", runs = 20) { tx.observeBetween("0000-01-01", "9999-12-31").first() }
        bench("history observeBetween(all range) OLD All filter", runs = 20) { hist.observeBetween("0000-01-01", "9999-12-31").first() }
        bench("tasks getActive") { tasks.getActive() }
        bench("history observeAll.first (limit 1000)", runs = 40) { hist.observeAll().first() }
        bench("history observeBetween(30d).first") { hist.observeBetween(key(days - 30), today).first() }
        bench("usage observeForDay(today).first") { usage.observeForDay(today).first() }
        bench("usage observeTotalScreenMs.first") { usage.observeTotalScreenMs(today).first() }
        bench("budget limitFor(today)") { bud.limitFor(today) }
        // Rough retained-heap comparison of what the Tasks screen holds after one load.
        fun heap(): Long { repeat(3) { System.gc() }; return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } }
        val h0 = heap()
        val oldList = runBlocking { tasks.observeAll().first() }
        val h1 = heap()
        val oldSize = oldList.size; val oldBytes = h1 - h0
        val h2 = heap()
        val newList = runBlocking { tasks.observeBoard(dayStart, dayStart + dayMs).first() }
        val h3 = heap()
        out.append("MEM  Tasks load: observeAll rows=$oldSize ~%.1f MB   observeBoard rows=${newList.size} ~%.3f MB (rough JVM heap delta, indicative only)\n".format(oldBytes / 1e6, (h3 - h2) / 1e6))
        check(oldList.isNotEmpty() && newList.isNotEmpty())
        // Cold open: build the Room database fresh and run the first query.
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val opens = DoubleArray(10) {
            val name = "cold$it.db"; ctx.deleteDatabase(name)
            val s0 = System.nanoTime()
            val d = Room.databaseBuilder(ctx, DayZeroDatabase::class.java, name).allowMainThreadQueries().build()
            runBlocking { d.transactionDao().spentFor(today) }
            val e = (System.nanoTime() - s0) / 1e6
            d.close(); ctx.deleteDatabase(name); e
        }.sortedArray()
        out.append("BENCH %-46s median %8.3f ms   max %8.3f ms (empty file; host SQLite)\n".format("Room cold open + first query", opens[5], opens[9]))
        var n = 0
        bench("tx insert (single, autocommit)") { tx.insert(TransactionEntity(amountMinor = 100, type = TransactionType.EXPENSE, timestamp = dayStart + n, dayKey = today, dedupeKey = "bench:${n++}")) }
        val one = runBlocking { tasks.getActive().first() }
        bench("task update (single)") { tasks.update(one.copy(status = if (n++ % 2 == 0) TaskStatus.IN_PROGRESS else TaskStatus.NOT_STARTED)) }
    }
}
