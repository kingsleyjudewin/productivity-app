package com.dayzero.app.perf

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dayzero.app.domain.TaskStatus
import com.dayzero.app.domain.money.BudgetStatus
import com.dayzero.app.support.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * End-to-end latency of the user-visible local operations against an in-memory Room database, on the JVM host
 * (Robolectric). Not Vivo V30 numbers. Output: build/perf/ops-bench.txt
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class OperationLatencyTest {
    private val out = StringBuilder()

    private fun measure(label: String, runs: Int = 200, warm: Int = 40, op: (Int) -> Unit) {
        for (i in 0 until warm) op(-1 - i)
        val t = LongArray(runs)
        for (i in 0 until runs) { val s = System.nanoTime(); op(i); t[i] = System.nanoTime() - s }
        t.sort()
        fun ms(n: Long) = "%.3f".format(n / 1e6)
        out.append("%-52s median %8s ms   p95 %8s ms   max %8s ms\n".format(label, ms(t[runs / 2]), ms(t[(runs * 0.95).toInt()]), ms(t[runs - 1])))
    }

    @Test fun run() {
        // ---- task status update (repository) and notification action (processor) ----
        TestEnv().also { e ->
            e.clock.t = T0
            val ids = (0 until 60).map { i -> (runBlocking { e.repo.create(draft("Task $i", start = T0 + 10 * MIN, deadline = T0 + 4 * HOUR)) } as com.dayzero.app.data.repo.TaskResult.Ok).id }
            val seq = listOf(TaskStatus.IN_PROGRESS, TaskStatus.DONE, TaskStatus.NOT_STARTED)
            measure("task status update (setStatus, 1 row + history)") { i -> runBlocking { e.repo.setStatus(ids[(i and 0x7fffffff) % ids.size], seq[(i and 0x7fffffff) % 3 + 0]) } }
            e.close()
        }
        // ---- payment: parse + dedupe + insert + budget check ----
        MoneyEnv().also { e ->
            runBlocking { e.apps.select(GPAY, "Google Pay"); e.budgets.setBudget(30000, false) }
            measure("payment ingest (parse+dedupe+insert+budget check)") { i ->
                runBlocking { e.ingest.process(e.note("Paid ₹${100 + (i and 0xfff)}.00 to Shop $i via UPI. UPI Ref No 4${"%011d".format(i and 0x7fffffff)}", key = "k$i", at = e.clock.now() + i)) }
            }
            e.close()
        }
        // ---- budget math ----
        run {
            var sink = 0L
            measure("BudgetStatus.of (pure)", runs = 2000, warm = 5000) { i -> sink += BudgetStatus.of(i.toLong() and 0xffff, 30000).remainingMinor }
            assertTrue(sink >= 0)
        }
        // ---- screen-time engine ----
        ScreenEnv().also { e ->
            e.limit(IG, 600); e.limit(YT, 600)
            var t = 0L
            repeat(720) { m -> e.source.all += resumed(T0 + t * MIN, if (m % 2 == 0) IG else YT); e.source.all += paused(T0 + (t + 1) * MIN, if (m % 2 == 0) IG else YT); t += 2 }
            e.at(1440 - 1)
            val s = System.nanoTime(); e.refresh(); val cold = (System.nanoTime() - s) / 1e6
            out.append("%-52s %8.3f ms   (1440 events, cold aggregator, includes 3 DB rows)\n".format("screen-time refresh: first of the day", cold))
            e.close()
        }
        ScreenEnv().also { e ->
            e.limit(IG, 600)
            e.source.all += resumed(T0, IG); e.at(5); e.refresh()
            var next = 5L
            measure("screen-time refresh: incremental, nothing new", runs = 200) { runBlocking { e.engine.refresh() } }
            measure("screen-time refresh: incremental, +2 events", runs = 100) { i ->
                if (i >= 0) { next += 2; e.source.all += paused(T0 + (next - 1) * MIN, IG); e.source.all += resumed(T0 + (next - 1) * MIN + 1, IG); e.at(next) }
                runBlocking { e.engine.refresh() }
            }
            e.close()
        }
        File("build/perf").mkdirs(); File("build/perf/ops-bench.txt").writeText(out.toString())
    }
}
