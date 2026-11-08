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
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dayzero.app.domain.Priority
import com.dayzero.app.data.local.TaskEntity
import com.dayzero.app.domain.TaskStatus
import com.dayzero.app.domain.TaskLogic
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzMotion
import com.dayzero.app.ui.theme.DzRadius
import com.dayzero.app.ui.theme.DzSegmented
import com.dayzero.app.ui.theme.DzSpace
import com.dayzero.app.ui.theme.dzCard
import com.dayzero.app.ui.util.fmtSmart

private val StatusLabels = listOf("To do", "Doing", "Done")
private val StatusOrder = listOf(TaskStatus.NOT_STARTED, TaskStatus.IN_PROGRESS, TaskStatus.DONE)

/**
 * Lightweight task card. Left: a round completion control (one tap to finish / undo). Right: title, meta, and a
 * priority mark. Overdue tasks get a black outline and an OVERDUE tag; done tasks recede. The three-way
 * status control stays so every state remains one tap away.
 */
@Composable
fun TaskItem(task: TaskEntity, nowMs: Long, onStatus: (TaskStatus) -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val overdue = TaskLogic.isOverdue(task, nowMs)
    val done = task.status == TaskStatus.DONE
    val line by animateColorAsState(if (overdue) Dz.Black else Dz.Hairline, DzMotion.state(), label = "taskLine")
    val titleColor by animateColorAsState(if (done) Dz.Muted else Dz.Black, DzMotion.state(), label = "taskTitle")
    Column(
        modifier.fillMaxWidth().dzCard(DzRadius.card).border(if (overdue) 1.25.dp else 0.dp, line, DzRadius.card)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(DzSpace.l),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            CompleteControl(done, task.name) { onStatus(if (done) TaskStatus.NOT_STARTED else TaskStatus.DONE) }
            Spacer(Modifier.width(0.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    task.name, style = MaterialTheme.typography.titleMedium, color = titleColor,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(meta(task, nowMs), style = MaterialTheme.typography.bodyMedium, color = Dz.Muted)
                if (task.deadline != task.originalDeadline) {
                    Text("Originally due ${fmtSmart(task.originalDeadline, nowMs)}", style = MaterialTheme.typography.bodySmall, color = Dz.Muted)
                }
            }
            Spacer(Modifier.width(DzSpace.s))
            if (overdue) Tag("OVERDUE", filled = true) else if (!done) PriorityMark(task.priority)
        }
        Spacer(Modifier.height(DzSpace.m))
        DzSegmented(
            StatusLabels,
            when (task.status) { TaskStatus.NOT_STARTED -> 0; TaskStatus.IN_PROGRESS -> 1; TaskStatus.DONE -> 2 },
            { onStatus(StatusOrder[it]) },
        )
    }
}

@Composable
private fun CompleteControl(done: Boolean, name: String, onClick: () -> Unit) {
    val fill by animateColorAsState(if (done) Dz.Black else Dz.White, DzMotion.state(), label = "checkFill")
    val ring by animateColorAsState(if (done) Dz.Black else Dz.Outline, DzMotion.state(), label = "checkRing")
    // 48dp touch target around a 26dp visual.
    Box(
        Modifier.size(40.dp).offset((-7).dp, (-7).dp)
            .semantics { contentDescription = if (done) "Mark $name not done" else "Mark $name done"; stateDescription = if (done) "Done" else "Not done" }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(fill).border(1.5.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(26.dp)) {
                if (done) drawPath(
                    Path().apply { moveTo(size.width * .28f, size.height * .52f); lineTo(size.width * .44f, size.height * .67f); lineTo(size.width * .73f, size.height * .35f) },
                    Dz.White, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

private fun meta(t: TaskEntity, now: Long): String = buildList {
    add("${fmtSmart(t.startTime, now)} → ${fmtSmart(t.deadline, now)}")
    add("${t.estimatedMinutes} min")
    t.category?.let { add(it) }
}.joinToString(" · ")

/** Priority as a small filled-bar scale: more bars = more urgent. Words only for the two urgent levels. */
@Composable
private fun PriorityMark(p: Priority) {
    when (p) {
        Priority.CRITICAL -> Tag("CRITICAL", filled = false, strong = true)
        Priority.HIGH -> Tag("HIGH", filled = false)
        Priority.NORMAL -> Text("NORMAL", style = MaterialTheme.typography.labelSmall, color = Dz.Muted)
        Priority.LOW -> Text("LOW", style = MaterialTheme.typography.labelSmall, color = Dz.Faint)
    }
}

@Composable
private fun Tag(text: String, filled: Boolean, strong: Boolean = false) {
    val shape = RoundedCornerShape(8.dp)
    Text(
        text, style = MaterialTheme.typography.labelSmall,
        color = if (filled) Dz.White else Dz.Black,
        modifier = Modifier
            .clip(shape)
            .then(if (filled) Modifier.background(Dz.Black) else Modifier.border(if (strong) 1.5.dp else 1.dp, Dz.Black, shape))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}
