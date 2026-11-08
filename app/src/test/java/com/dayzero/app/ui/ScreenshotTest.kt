package com.dayzero.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.dayzero.app.data.local.TaskEntity
import com.dayzero.app.data.local.TransactionEntity
import com.dayzero.app.domain.DailyProgress
import com.dayzero.app.domain.Priority
import com.dayzero.app.domain.TaskBoard
import com.dayzero.app.domain.TaskStatus
import com.dayzero.app.domain.TransactionSource
import com.dayzero.app.domain.TransactionType
import com.dayzero.app.domain.health.HealthLevel
import com.dayzero.app.domain.health.HealthRow
import com.dayzero.app.ui.home.HomeContent
import com.dayzero.app.ui.home.HomeState
import com.dayzero.app.ui.money.BudgetDialog
import com.dayzero.app.ui.money.MoneyContent
import com.dayzero.app.ui.money.MoneyState
import com.dayzero.app.ui.money.TransactionDialog
import com.dayzero.app.ui.nav.BottomBar
import com.dayzero.app.ui.screen.AppRow
import com.dayzero.app.ui.screen.PermissionStatus
import com.dayzero.app.ui.screen.ScreenState
import com.dayzero.app.ui.screen.ScreenTimeContent
import com.dayzero.app.ui.settings.StatusRow
import com.dayzero.app.ui.tasks.TaskFormSheet
import com.dayzero.app.ui.tasks.TasksContent
import com.dayzero.app.ui.tasks.TasksState
import com.dayzero.app.ui.theme.DayZeroTheme
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzButton
import com.dayzero.app.ui.theme.DzGroup
import com.dayzero.app.ui.theme.DzDivider
import com.dayzero.app.ui.theme.DzSpace
import com.dayzero.app.domain.money.BudgetStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the real screen composables with fixed sample data in Robolectric's native graphics mode and writes PNGs to
 * build/ui-screenshots. This is a JVM simulation, NOT a device or emulator capture: system blur, real font metrics,
 * OEM skins and window insets are not reproduced. The fixture data lives only in this test source set.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val out = File("build/ui-screenshots").also { it.mkdirs() }
    private val now = 1_731_142_800_000L // Sat 9 Nov 2024 09:00 UTC; only used for relative labels
    private val min = 60_000L

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { DayZeroTheme { Box(Modifier.fillMaxSize().background(Dz.White)) { content() } } }
        rule.waitForIdle()
        save(name)
    }

    private fun save(name: String) {
        val decor = rule.activity.window.decorView
        val w = decor.width.coerceAtLeast(1); val h = decor.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun task(id: Long, name: String, p: Priority, s: TaskStatus, start: Long, due: Long, cat: String? = null) =
        TaskEntity(id = id, name = name, priority = p, category = cat, startTime = start, deadline = due, originalDeadline = due, estimatedMinutes = 45, status = s)

    private val bar: @Composable () -> Unit = {}

    @Composable private fun WithBar(route: String, body: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(top = 32.dp)) { body() }
            Box(Modifier.align(Alignment.BottomCenter)) { BottomBar(current = route) {} }
        }
    }

    @Test fun home() = shot("01_home") {
        WithBar("home") {
            HomeContent(
                HomeState(
                    dateLabel = "Monday, November 9", progressPercent = 75, tasksDone = 3, tasksTotal = 4, pending = 1,
                    screenText = "42 min", screenSub = "78 min left", spentText = "₹180", budgetText = "₹300", budgetSub = "₹120 left",
                    priorities = listOf("Submit lab report", "Review pull request", "Plan tomorrow"),
                ),
                onOpenSettings = {},
            )
        }
    }

    @Test fun tasks() = shot("02_tasks") {
        val board = TaskBoard(
            now = listOf(
                task(1, "Submit lab report", Priority.CRITICAL, TaskStatus.IN_PROGRESS, now - 90 * min, now - 10 * min, "College"),
                task(2, "Review pull request", Priority.HIGH, TaskStatus.NOT_STARTED, now - 10 * min, now + 50 * min),
            ),
            upcoming = listOf(task(3, "Plan tomorrow", Priority.NORMAL, TaskStatus.NOT_STARTED, now + 5 * 60 * min, now + 6 * 60 * min)),
            completed = listOf(task(4, "Morning workout", Priority.LOW, TaskStatus.DONE, now - 180 * min, now - 120 * min)),
        )
        WithBar("tasks") {
            TasksContent(
                TasksState(dateLabel = "Monday, November 9", nowMs = now, progress = DailyProgress(4, 1, 3, 1, 25), board = board, loaded = true),
                onAdd = {}, onOpenHistory = {}, onStatus = { _, _ -> }, onEdit = {},
            )
        }
    }

    @Test fun screenTime() = shot("03_screen") {
        WithBar("screen") {
            ScreenTimeContent(
                ScreenState(
                    loaded = true, totalMs = 84 * min, monitoredMs = 70 * min, limitMin = 120, interventions = 2, monitoringEnabled = true,
                    rows = listOf(
                        AppRow("com.instagram.android", "Instagram", 38 * min, 45, 1),
                        AppRow("com.google.android.youtube", "YouTube", 32 * min, 30, 1),
                    ),
                ),
                PermissionStatus(usageAccess = true, notifications = true, batteryUnrestricted = true),
                {}, {}, {}, {}, {},
            )
        }
    }

    @Test fun money() = shot("04_money") {
        val tx = listOf(
            TransactionEntity(1, 12000, TransactionType.EXPENSE, "Campus Canteen", now, "2024-11-09", source = TransactionSource.AUTO, category = "FOOD"),
            TransactionEntity(2, 6000, TransactionType.EXPENSE, "Metro", now - 120 * min, "2024-11-09", category = "TRANSPORT"),
        )
        WithBar("money") {
            MoneyContent(MoneyState("INR", BudgetStatus.of(18000, 30000), 2, 0, "2024-11-09"), tx, "INR", {}, {}, {}, {}, {})
        }
    }

    @Test fun settingsAndDeviceHealth() = shot("05_device_health") {
        Column(Modifier.padding(horizontal = DzSpace.screen).padding(top = 48.dp)) {
            DzGroup {
                val rows = listOf(
                    HealthRow("Usage access", "On", HealthLevel.OK),
                    HealthRow("Notifications", "On", HealthLevel.OK),
                    HealthRow("Exact alarms", "Allowed", HealthLevel.OK),
                    HealthRow("Battery", "Restricted", HealthLevel.ATTENTION, "Set DAYZERO to No restrictions"),
                    HealthRow("Notification listener", "Off", HealthLevel.OFF),
                    HealthRow("Last screen-time sample", "not verified", HealthLevel.UNVERIFIED),
                )
                rows.forEachIndexed { i, r -> if (i > 0) DzDivider(); StatusRow(r) }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))
            DzButton("Refresh diagnostics", {})
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))
            DzButton("Battery settings", {}, secondary = true)
        }
    }

    @Test fun buttons() = shot("06_buttons") {
        Column(Modifier.padding(32.dp)) {
            DzButton("Add task", {})
            androidx.compose.foundation.layout.Spacer(Modifier.padding(10.dp))
            DzButton("Save", {}, enabled = false)
            androidx.compose.foundation.layout.Spacer(Modifier.padding(10.dp))
            DzButton("Cancel", {}, secondary = true)
        }
    }

    @Test fun navBar() = shot("07_bottom_nav") {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(current = "screen") {} }
    }

    @Test fun addExpenseDialog() {
        rule.setContent { DayZeroTheme { TransactionDialog(null, "INR", {}, { _, _ -> }) } }
        rule.waitForIdle()
        saveDialog("08_add_expense_dialog")
    }

    @Test fun budgetDialog() {
        rule.setContent { DayZeroTheme { BudgetDialog("INR", 30000, {}, { _, _ -> }) } }
        rule.waitForIdle()
        saveDialog("09_budget_dialog")
    }

    @Test fun addTaskSheet() {
        rule.setContent { DayZeroTheme { TaskFormSheet(null, now, {}, { _, _ -> }, null) } }
        rule.waitForIdle()
        saveDialog("10_add_task_sheet")
    }

    private fun saveDialog(name: String) {
        runCatching {
            val bmp = rule.onNode(androidx.compose.ui.test.isDialog()).captureToImage().asAndroidBitmap()
            File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { File(out, "$name.FAILED.txt").writeText(it.toString()) }
    }
}
