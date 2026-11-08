package com.dayzero.app.ui.home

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzDivider
import com.dayzero.app.ui.theme.DzLabel
import com.dayzero.app.ui.theme.DzMetric
import com.dayzero.app.ui.theme.DzNavClearance
import com.dayzero.app.ui.theme.DzProgressRing
import com.dayzero.app.ui.theme.DzSection
import com.dayzero.app.ui.theme.DzSpace

/** Personal command center: one big number, three supporting numbers, and what to do next. All values are live. */
@Composable
fun HomeScreen(onOpenSettings: () -> Unit, vm: HomeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose { } }
    HomeContent(s, onOpenSettings)
}

/** Stateless layout for the dashboard; fed by [HomeState] so it can be rendered in tests. */
@Composable
fun HomeContent(s: HomeState, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = DzSpace.screen),
    ) {
        Spacer(Modifier.height(DzSpace.l))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("DAYZERO", style = MaterialTheme.typography.headlineLarge)
                Text(s.dateLabel, style = MaterialTheme.typography.bodyMedium, color = Dz.Muted)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = Dz.Black)
            }
        }

        Spacer(Modifier.height(DzSpace.xxl))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            DzLabel("Today's progress")
            Spacer(Modifier.height(DzSpace.l))
            DzProgressRing(s.progressPercent / 100f, 216.dp) {
                Row(verticalAlignment = Alignment.Top) {
                    Text("${s.progressPercent}", style = MaterialTheme.typography.displayLarge.copy(fontSize = 76.sp))
                    Text(
                        "%", style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Normal),
                        color = Dz.Muted, modifier = Modifier.padding(top = 14.dp, start = 2.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(DzSpace.xxl))
        DzDivider()
        Row(Modifier.fillMaxWidth().padding(vertical = DzSpace.xl), horizontalArrangement = Arrangement.spacedBy(DzSpace.l)) {
            DzMetric("Tasks", "${s.tasksDone}/${s.tasksTotal}", Modifier.weight(1f), valueSize = 28, sub = if (s.overdue > 0) "${s.overdue} overdue" else null)
            DzMetric("Screen time", s.screenText, Modifier.weight(1.15f), valueSize = 28, sub = s.screenSub)
            DzMetric("Money", s.spentText.ifBlank { "—" }, Modifier.weight(1f), valueSize = 28, sub = s.budgetSub ?: "spent")
        }
        DzDivider()

        DzSection("Today's priorities")
        if (s.priorities.isEmpty()) {
            Text("Nothing pending.", style = MaterialTheme.typography.bodyLarge, color = Dz.Muted)
        } else {
            s.priorities.forEachIndexed { i, name ->
                if (i > 0) DzDivider()
                Row(Modifier.fillMaxWidth().padding(vertical = DzSpace.m), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = MaterialTheme.typography.titleMedium, color = Dz.Muted, modifier = Modifier.padding(end = DzSpace.l))
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, modifier = Modifier.weight(1f))
                }
            }
        }
        DzNavClearance()
    }
}
