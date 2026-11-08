package com.dayzero.app.perf

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.dayzero.app.data.local.TaskEntity
import com.dayzero.app.domain.DailyProgress
import com.dayzero.app.domain.Priority
import com.dayzero.app.domain.TaskBoard
import com.dayzero.app.domain.TaskStatus
import com.dayzero.app.ui.tasks.TasksContent
import com.dayzero.app.ui.tasks.TasksState
import com.dayzero.app.ui.theme.DayZeroTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * JVM (Robolectric) cost of composing and laying out the Tasks list, and of re-composing it on the 30 s clock tick.
 * Relative numbers for before/after comparison only; no GPU work, not device frame times. Output: build/perf/compose-bench.txt
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ComposeBenchmarkTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun task(i: Int, now: Long) = TaskEntity(
        id = i.toLong() + 1, name = "Task number $i", priority = Priority.entries[i % 4], category = if (i % 3 == 0) "Work" else null,
        startTime = now - 60_000L * (i % 40), deadline = now + 60_000L * (i % 90 - 20), originalDeadline = now + 60_000L * (i % 90 - 20),
        status = if (i % 5 == 0) TaskStatus.DONE else TaskStatus.NOT_STARTED, completedAt = if (i % 5 == 0) now - 1000 else null,
    )

    @Test fun tasksList() {
        val now0 = 1_731_142_800_000L
        val all = (0 until 100).map { task(it, now0) }
        var now by mutableLongStateOf(now0)
        fun state(n: Long): TasksState {
            val board = TaskBoard.build(all, n, n - 3_600_000, n + 3_600_000)
            return TasksState("Monday, November 9", n, DailyProgress.of(all, n), board, true)
        }
        val s0 = System.nanoTime()
        rule.setContent { DayZeroTheme { TasksContent(state(now), {}, {}, { _, _ -> }, {}) } }
        rule.waitForIdle()
        val first = (System.nanoTime() - s0) / 1e6
        repeat(15) { now += 30_000; rule.waitForIdle() } // warm-up
        val runs = 60
        val t = DoubleArray(runs)
        for (i in 0 until runs) { val s = System.nanoTime(); now += 30_000; rule.waitForIdle(); t[i] = (System.nanoTime() - s) / 1e6 }
        t.sort()
        File("build/perf").mkdirs()
        File("build/perf/compose-bench.txt").writeText(
            "TasksContent, 100 tasks (visible subset composed by LazyColumn)\n" +
                "first composition + layout        %8.1f ms\n".format(first) +
                "recompose on tick   median %8.2f ms   p95 %8.2f ms   max %8.2f ms\n".format(t[runs / 2], t[(runs * 0.95).toInt()], t[runs - 1]),
        )
    }
}
