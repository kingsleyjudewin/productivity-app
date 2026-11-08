package com.dayzero.app.ui.screen

import com.dayzero.app.ui.theme.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayzero.app.domain.usage.UsageFormat
import com.dayzero.app.monitor.MonitorService
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzButton
import com.dayzero.app.ui.theme.DzDivider
import com.dayzero.app.ui.theme.DzGroup
import com.dayzero.app.ui.theme.DzLabel
import com.dayzero.app.ui.theme.DzListRow
import com.dayzero.app.ui.theme.DzMetric
import com.dayzero.app.ui.theme.DzNavClearance
import com.dayzero.app.ui.theme.DzNotice
import com.dayzero.app.ui.theme.DzProgressBar
import com.dayzero.app.ui.theme.DzRadius
import com.dayzero.app.ui.theme.DzScreenTitle
import com.dayzero.app.ui.theme.DzSection
import com.dayzero.app.ui.theme.DzSpace
import com.dayzero.app.ui.theme.dzSwitchColors
import com.dayzero.app.ui.theme.DzStat

@Composable
fun ScreenTimeScreen(onManageApps: () -> Unit, onOpenPermissions: () -> Unit, vm: ScreenTimeViewModel = hiltViewModel()) {
    val ctx = LocalContext.current
    val s by vm.state.collectAsStateWithLifecycle()
    var perms by remember { mutableStateOf(PermissionStatus.read(ctx)) }
    var editing by remember { mutableStateOf<AppRow?>(null) }
    var editingTotal by remember { mutableStateOf(false) }

    // Permissions are re-read on every resume: the user can revoke them at any time in Settings.
    LifecycleResumeEffect(Unit) {
        perms = PermissionStatus.read(ctx)
        vm.refresh()
        onPauseOrDispose { }
    }

    ScreenTimeContent(
        s, perms, onManageApps, onOpenPermissions,
        onEditTotal = { editingTotal = true }, onEditApp = { editing = it }, onMonitoring = vm::setMonitoring,
    )

    editing?.let { row ->
        LimitSheet(
            title = row.label, current = row.limitMin, presets = listOf(15, 30, 45, 60), allowOff = false,
            onSave = { vm.setAppLimit(row.pkg, row.label, it) }, onDismiss = { editing = null },
            onRemove = { vm.removeApp(row.pkg) },
        )
    }
    if (editingTotal) {
        LimitSheet(
            title = "Daily screen time", current = s.limitMin, presets = listOf(60, 120, 180, 240), allowOff = true,
            onSave = vm::setTotalLimit, onDismiss = { editingTotal = false },
        )
    }
}

/** Stateless layout for the SCREEN tab. */
@Composable
fun ScreenTimeContent(
    s: ScreenState, perms: PermissionStatus, onManageApps: () -> Unit, onOpenPermissions: () -> Unit,
    onEditTotal: () -> Unit, onEditApp: (AppRow) -> Unit, onMonitoring: (Boolean) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = DzSpace.screen)) {
        item(key = "hero") {
            DzScreenTitle("SCREEN")
            Spacer(Modifier.height(DzSpace.l))
            if (!perms.ready) {
                DzNotice(
                    if (!perms.usageAccess) "Usage access is off. Nothing is being measured."
                    else "Notifications are off. Interventions can't reach you.",
                    "Set up", onOpenPermissions,
                )
                Spacer(Modifier.height(DzSpace.l))
            }
            DzLabel("Today's screen time")
            Text(
                UsageFormat.minutes(s.totalMs),
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 64.sp, lineHeight = 68.sp),
                modifier = Modifier.padding(top = DzSpace.xs),
            )
            Spacer(Modifier.height(DzSpace.m))
            if (s.limitMin > 0) {
                DzProgressBar(s.totalMs / (s.limitMin * 60_000f), description = "Screen time against daily limit")
                Spacer(Modifier.height(DzSpace.l))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DzSpace.l)) {
                Box(Modifier.weight(1f).clickable(role = Role.Button, onClick = { onEditTotal() })) {
                    DzMetric(
                        "Daily limit", if (s.limitMin > 0) UsageFormat.minutesOf(s.limitMin) else "None",
                        valueSize = 26, sub = "Tap to edit",
                    )
                }
                val rem = s.remainingMs
                DzMetric(
                    "Time remaining", when { rem == null -> "—"; rem > 0 -> UsageFormat.minutes(rem); else -> "0 min" },
                    Modifier.weight(1f), valueSize = 26,
                    sub = when { rem != null && rem <= 0 -> "Over limit"; s.interventions > 0 -> "${s.interventions} alerts today"; else -> null },
                )
            }
            Spacer(Modifier.height(DzSpace.xl))
            DzGroup { MonitoringRow(s.monitoringEnabled, perms.usageAccess, onMonitoring) }
            DzSection("Monitored applications · ${UsageFormat.minutes(s.monitoredMs)}")
        }
        if (s.loaded && s.rows.isEmpty()) {
            item(key = "none") { Text("No apps selected.", style = MaterialTheme.typography.bodyLarge, color = Dz.Muted) }
        }
        items(s.rows, key = { it.pkg }) { row -> AppUsageRow(row, Modifier.animateItem()) { onEditApp(row) } }
        item(key = "manage") {
            Spacer(Modifier.height(DzSpace.xl))
            DzButton(if (s.rows.isEmpty()) "Choose apps" else "Manage apps", onClick = onManageApps)
            DzNavClearance()
        }
    }
}

@Composable
private fun MonitoringRow(enabled: Boolean, usageAccess: Boolean, onToggle: (Boolean) -> Unit) {
    // Status is only "active" when the service is genuinely running; never claim more than is true.
    val status = when {
        !enabled -> "Off"
        !usageAccess -> "Paused · usage access is off"
        MonitorService.running -> "Active while the screen is on"
        else -> "Starting… open the app again if this stays"
    }
    DzListRow(
        "Real-time monitoring", sub = status,
        trailing = {
            Switch(checked = enabled, onCheckedChange = onToggle, colors = dzSwitchColors())
        },
    )
}

@Composable
private fun AppUsageRow(row: AppRow, modifier: Modifier, onClick: () -> Unit) {
    val over = row.remainingMs <= 0
    val frac = (row.usedMs.toFloat() / row.limitMs).coerceIn(0f, 1f)
    Column(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.padding(vertical = DzSpace.m), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(row.pkg)
            Spacer(Modifier.width(DzSpace.m))
            Column(Modifier.weight(1f)) {
                Text(row.label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    "${UsageFormat.short(row.usedMs)} of ${UsageFormat.minutesOf(row.limitMin)}",
                    style = MaterialTheme.typography.bodyMedium, color = Dz.Muted,
                )
                Spacer(Modifier.height(DzSpace.s))
                DzProgressBar(frac, height = 3.dp, description = "${row.label} usage")
            }
            Text(
                if (over) "Over by ${UsageFormat.short(-row.remainingMs)}" else "${UsageFormat.short(row.remainingMs)} left",
                style = MaterialTheme.typography.labelSmall, color = if (over) Dz.Black else Dz.Muted,
                modifier = Modifier.padding(start = DzSpace.m),
            )
        }
        DzDivider()
    }
}
