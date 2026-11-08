package com.dayzero.app.ui.tasks

import com.dayzero.app.ui.theme.*
import com.dayzero.app.domain.TaskStatus
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayzero.app.data.local.TaskEntity
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzButton
import com.dayzero.app.ui.theme.DzMetric
import com.dayzero.app.ui.theme.DzMotion
import com.dayzero.app.ui.theme.DzNavClearance
import com.dayzero.app.ui.theme.DzNotice
import com.dayzero.app.ui.theme.DzProgressBar
import com.dayzero.app.ui.theme.DzScreenTitle
import com.dayzero.app.ui.theme.DzSection
import com.dayzero.app.ui.theme.DzSpace
import com.dayzero.app.ui.theme.DzTextAction

@Composable
fun TasksScreen(
    rescheduleTaskId: Long,
    onRescheduleHandled: () -> Unit,
    onOpenHistory: () -> Unit,
    vm: TasksViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    var adding by remember { mutableStateOf(false) }

    // A tap on the overdue notification's RESCHEDULE opens the editor for that task.
    LaunchedEffect(rescheduleTaskId, s.loaded) {
        if (rescheduleTaskId > 0 && s.loaded) {
            val all = s.board.now + s.board.upcoming + s.board.completed
            all.firstOrNull { it.id == rescheduleTaskId }?.let { editing = it }
            onRescheduleHandled()
        }
    }

    TasksContent(
        s, onAdd = { adding = true }, onOpenHistory = onOpenHistory,
        onStatus = vm::setStatus, onEdit = { editing = it },
    )

    if (adding) {
        TaskFormSheet(
            task = null, nowMs = s.nowMs, onDismiss = { adding = false },
            onSave = { draft, cb -> vm.save(null, draft, cb) }, onDelete = null,
        )
    }
    editing?.let { t ->
        TaskFormSheet(
            task = t, nowMs = s.nowMs, onDismiss = { editing = null },
            onSave = { draft, cb -> vm.save(t.id, draft, cb) }, onDelete = { vm.delete(t.id) },
        )
    }
}

/** Stateless layout for the TASKS tab. */
@Composable
fun TasksContent(
    s: TasksState, onAdd: () -> Unit, onOpenHistory: () -> Unit,
    onStatus: (TaskEntity, TaskStatus) -> Unit, onEdit: (TaskEntity) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = DzSpace.screen),
        verticalArrangement = Arrangement.spacedBy(DzSpace.m),
    ) {
        item(key = "header") {
            DzScreenTitle("TASKS", subtitle = s.dateLabel) {
                DzTextAction("History", onOpenHistory)
            }
            Spacer(Modifier.height(DzSpace.l))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DzSpace.l)) {
                DzMetric("Done", "${s.progress.done}", Modifier.weight(1f))
                DzMetric("Left", "${s.progress.pending}", Modifier.weight(1f))
                DzMetric("Complete", "${s.progress.percent}%", Modifier.weight(1f))
            }
            Spacer(Modifier.height(DzSpace.l))
            DzProgressBar(s.progress.percent / 100f, description = "Tasks complete")
            Spacer(Modifier.height(DzSpace.xl))
            DzButton("Add task", onClick = { onAdd() })
            PermissionBanner()
        }
        if (s.loaded && s.board.isEmpty) {
            item(key = "empty") { Text("No tasks yet.", style = MaterialTheme.typography.bodyLarge, color = Dz.Muted, modifier = Modifier.padding(top = DzSpace.s)) }
        }
        section("Now", s.board.now, s.nowMs, onStatus, onEdit)
        section("Upcoming", s.board.upcoming, s.nowMs, onStatus, onEdit)
        section("Completed", s.board.completed, s.nowMs, onStatus, onEdit)
        item(key = "clearance") { DzNavClearance() }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    title: String, tasks: List<TaskEntity>, now: Long, onStatus: (TaskEntity, TaskStatus) -> Unit, onClick: (TaskEntity) -> Unit,
) {
    if (tasks.isEmpty()) return
    item(key = "h-$title") {
        DzSection("$title · ${tasks.size}", Modifier.animateItem())
    }
    // Rows slide to their new place (spring, no bounce) when a task changes status and moves sections.
    items(tasks, key = { it.id }) { t ->
        TaskItem(
            t, now, onStatus = { onStatus(t, it) }, onClick = { onClick(t) },
            modifier = Modifier.animateItem(fadeInSpec = DzMotion.fade(), placementSpec = DzMotion.move(), fadeOutSpec = DzMotion.fade()),
        )
    }
}

/** One compact line, shown only while something prevents on-time reminders. */
@Composable
private fun PermissionBanner() {
    val ctx = LocalContext.current
    var notificationsOn by remember { mutableStateOf(true) }
    var exactOk by remember { mutableStateOf(true) }

    LifecycleResumeEffect(Unit) {
        notificationsOn = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        exactOk = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        onPauseOrDispose { }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsOn = granted
        if (!granted) openNotificationSettings(ctx)
    }

    when {
        !notificationsOn -> Banner("Notifications are off. Reminders can't reach you.", "Enable") {
            if (Build.VERSION.SDK_INT >= 33) request.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings(ctx)
        }
        !exactOk -> Banner("Allow exact alarms for on-time reminders.", "Allow") {
            ctx.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

@Composable
private fun Banner(text: String, action: String, onClick: () -> Unit) {
    DzNotice(text, action, onClick, Modifier.padding(top = DzSpace.m))
}

private fun openNotificationSettings(ctx: Context) {
    ctx.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
