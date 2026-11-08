package com.dayzero.app.ui.tasks

import com.dayzero.app.ui.theme.*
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
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dayzero.app.data.local.TaskEntity
import com.dayzero.app.domain.Priority
import com.dayzero.app.domain.TaskDraft
import com.dayzero.app.domain.TaskError
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzButton
import com.dayzero.app.ui.theme.DzRadius
import com.dayzero.app.ui.theme.DzSpace
import com.dayzero.app.ui.theme.DzSheet
import com.dayzero.app.ui.theme.DzDialog
import com.dayzero.app.ui.theme.DzField
import com.dayzero.app.ui.theme.DzLabel
import com.dayzero.app.ui.theme.DzPill
import com.dayzero.app.ui.util.fmtDateTime
import java.util.Calendar

private val durations = listOf(15, 30, 45, 60, 90, 120)
private const val MIN = 60_000L

/** Add (task == null) or edit/reschedule (task != null). Only the title is required. */
@Composable
fun TaskFormSheet(
    task: TaskEntity?,
    nowMs: Long,
    onDismiss: () -> Unit,
    onSave: (TaskDraft, (List<TaskError>) -> Unit) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val ctx = LocalContext.current
    val roundedNow = nowMs - nowMs % MIN
    var title by remember { mutableStateOf(task?.name ?: "") }
    var priority by remember { mutableStateOf(task?.priority ?: Priority.NORMAL) }
    var duration by remember { mutableIntStateOf(task?.estimatedMinutes ?: 30) }
    var start by remember { mutableLongStateOf(task?.startTime ?: roundedNow) }
    var deadline by remember { mutableLongStateOf(task?.deadline ?: (roundedNow + 30 * MIN)) }
    var deadlineTouched by remember { mutableStateOf(task != null) }
    var category by remember { mutableStateOf(task?.category ?: "") }
    var errors by remember { mutableStateOf<List<TaskError>>(emptyList()) }
    var confirmDelete by remember { mutableStateOf(false) }

    DzSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text(if (task == null) "New task" else "Edit task", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(DzSpace.l))
            DzField(
                value = title, onValueChange = { title = it }, label = "Title",
                isError = errors.any { it == TaskError.TITLE_EMPTY || it == TaskError.TITLE_TOO_LONG },
            )

            Spacer(Modifier.height(DzSpace.l))
            DzLabel("Priority")
            Spacer(Modifier.height(DzSpace.s))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DzSpace.s)) {
                Priority.entries.forEach { p ->
                    DzPill(p.label, priority == p, { priority = p }, Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(DzSpace.l))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DzSpace.m)) {
                Column(Modifier.weight(1f)) {
                    DzLabel("Start")
                    Spacer(Modifier.height(DzSpace.s))
                    TimeField(fmtDateTime(start)) {
                        pickDateTime(ctx, start) {
                            start = it
                            if (!deadlineTouched) deadline = it + duration * MIN
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    DzLabel("Deadline")
                    Spacer(Modifier.height(DzSpace.s))
                    TimeField(fmtDateTime(deadline)) {
                        pickDateTime(ctx, deadline) { deadline = it; deadlineTouched = true }
                    }
                }
            }

            Spacer(Modifier.height(DzSpace.l))
            DzLabel("Estimated duration")
            Spacer(Modifier.height(DzSpace.s))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                durations.forEach { d ->
                    DzPill(if (d < 60) "${d}m" else "${d / 60.0}h".replace(".0h", "h"), duration == d, {
                        duration = d
                        if (!deadlineTouched) deadline = start + d * MIN
                    }, Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(DzSpace.l))
            DzField(value = category, onValueChange = { category = it.take(30) }, label = "Category (optional)")

            errors.firstOrNull()?.let {
                Spacer(Modifier.height(DzSpace.m))
                Text(it.message, style = MaterialTheme.typography.bodyMedium, color = Dz.Black)
            }

            Spacer(Modifier.height(DzSpace.xl))
            DzButton("Save", onClick = {
                onSave(
                    TaskDraft(title, priority, start, deadline, duration, category.ifBlank { null }),
                ) { errs -> if (errs.isEmpty()) onDismiss() else errors = errs }
            })
            if (onDelete != null) {
                Spacer(Modifier.height(DzSpace.m))
                DzButton("Delete task", onClick = { confirmDelete = true }, secondary = true)
            }
        }
    }

    if (confirmDelete) {
        DzDialog(
            title = "Delete this task?",
            onDismiss = { confirmDelete = false },
            confirmLabel = "Delete",
            onConfirm = { confirmDelete = false; onDelete?.invoke(); onDismiss() },
        ) {
            Text("Its reminders are cancelled. History keeps a record that it existed.", style = MaterialTheme.typography.bodyLarge, color = Dz.Muted)
        }
    }
}

@Composable
private fun TimeField(text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(DzRadius.row).background(Dz.Fill)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(horizontal = DzSpace.m, vertical = DzSpace.m),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 2) }
}

private fun pickDateTime(ctx: Context, initial: Long, onPicked: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = initial }
    DatePickerDialog(ctx, { _, y, m, d ->
        TimePickerDialog(ctx, { _, h, min ->
            val r = Calendar.getInstance().apply { set(y, m, d, h, min, 0); set(Calendar.MILLISECOND, 0) }
            onPicked(r.timeInMillis)
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), DateFormat.is24HourFormat(ctx)).show()
    }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
}
