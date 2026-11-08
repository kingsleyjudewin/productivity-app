package com.dayzero.app.ui.settings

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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayzero.app.domain.health.HealthLevel
import com.dayzero.app.domain.health.HealthRow
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzButton
import com.dayzero.app.ui.theme.DzLabel
import java.time.LocalDate

@Composable
fun DeviceHealthSection(vm: SystemViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    // Re-read real permission state whenever the user returns from a system settings page.
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.refresh(reconcile = false) }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }

    DzSection("DAYZERO system status")
    DzGroup {
        ui.rows.forEachIndexed { i, r -> if (i > 0) DzDivider(); StatusRow(r) }
    }
    ui.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Dz.Muted, modifier = Modifier.padding(top = DzSpace.s)) }
    Spacer(Modifier.height(DzSpace.l))
    DzButton(if (ui.refreshing) "Checking…" else "Refresh diagnostics", onClick = { vm.refresh(reconcile = true) }, enabled = !ui.refreshing)
    Spacer(Modifier.height(DzSpace.m))
    DzButton("Battery settings", onClick = {
        ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }, secondary = true)
}

@Composable
internal fun StatusRow(r: HealthRow) {
    val levelWord = when (r.level) {
        HealthLevel.OK -> "working"
        HealthLevel.ATTENTION -> "needs attention"
        HealthLevel.OFF -> "off"
        HealthLevel.UNVERIFIED -> "not verified"
    }
    Row(
        Modifier.fillMaxWidth().padding(DzSpace.l)
            .semantics(mergeDescendants = true) { contentDescription = "${r.label}, ${r.value}, $levelWord" },
        verticalAlignment = Alignment.Top,
    ) {
        StatusMark(r.level, Modifier.padding(top = 6.dp))
        Spacer(Modifier.width(DzSpace.m))
        Column(Modifier.weight(1f)) {
            Text(r.label, style = MaterialTheme.typography.bodyLarge)
            r.hint?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Dz.Muted) }
        }
        Text(r.value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = DzSpace.m))
    }
}

/** Monochrome status mark: solid = verified, thick ring = needs you, thin ring = off, dashed-feel dot = unverified. */
@Composable
private fun StatusMark(l: HealthLevel, modifier: Modifier = Modifier) {
    Canvas(modifier.size(12.dp)) {
        val w = 1.5.dp.toPx()
        when (l) {
            HealthLevel.OK -> drawCircle(Dz.Black)
            HealthLevel.ATTENTION -> { drawCircle(Dz.Black, style = Stroke(2.5.dp.toPx())); drawCircle(Dz.Black, radius = size.minDimension / 6) }
            HealthLevel.OFF -> drawCircle(Dz.Faint, style = Stroke(w))
            HealthLevel.UNVERIFIED -> drawCircle(Dz.Muted, style = Stroke(w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f, 4f))))
        }
    }
}

@Composable
fun BackupSection(vm: SystemViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(vm::export) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::openForRestore) }

    DzSection("Backup & restore")
    Text(
        "Saves your tasks, history, screen-time settings, budgets, transactions and preferences to a file you choose. " +
            "It stays on your phone unless you move it. The file is not encrypted and contains your payment history.",
        style = MaterialTheme.typography.bodyMedium, color = Dz.Muted,
    )
    Spacer(Modifier.height(DzSpace.l))
    DzButton("Export backup", onClick = { save.launch("dayzero-backup-${LocalDate.now()}.json") })
    Spacer(Modifier.height(DzSpace.m))
    DzButton("Restore from backup", onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, secondary = true)

    ui.pendingRestore?.let { d ->
        val c = d.counts()
        DzDialog(
            title = "Replace all current data?",
            onDismiss = vm::cancelRestore,
            confirmLabel = "Replace",
            onConfirm = vm::confirmRestore,
        ) {
            Text(
                "This file holds ${c.tasks} tasks, ${c.history} history entries, ${c.transactions} transactions and ${c.budgets} daily budgets" +
                    (if (d.createdAt > 0) " (saved ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(d.createdAt))})" else "") +
                    ".\n\nEverything currently in DAYZERO will be replaced. This cannot be undone — export a backup first if unsure.",
                style = MaterialTheme.typography.bodyLarge, color = Dz.Muted,
            )
        }
    }
}
