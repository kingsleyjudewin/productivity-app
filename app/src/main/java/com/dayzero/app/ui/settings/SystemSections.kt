package com.dayzero.app.ui.settings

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

    DzLabel("DAYZERO system status")
    Spacer(Modifier.height(8.dp))
    ui.rows.forEach { StatusRow(it) }
    ui.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Dz.Muted, modifier = Modifier.padding(top = 8.dp)) }
    Spacer(Modifier.height(12.dp))
    DzButton(if (ui.refreshing) "Checking…" else "Refresh diagnostics", onClick = { vm.refresh(reconcile = true) }, enabled = !ui.refreshing)
    Spacer(Modifier.height(8.dp))
    DzButton("Battery settings", onClick = {
        ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }, secondary = true)
}

@Composable
private fun StatusRow(r: HealthRow) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(glyph(r.level), color = if (r.level == HealthLevel.OK || r.level == HealthLevel.ATTENTION) Dz.Black else Dz.Muted, modifier = Modifier.width(24.dp))
            Text(r.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(r.value, style = MaterialTheme.typography.titleMedium)
        }
        r.hint?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Dz.Muted, modifier = Modifier.padding(start = 24.dp, top = 2.dp)) }
    }
}

private fun glyph(l: HealthLevel) = when (l) {
    HealthLevel.OK -> "●"          // verified working
    HealthLevel.ATTENTION -> "▲"   // needs the user
    HealthLevel.OFF -> "○"         // off / optional
    HealthLevel.UNVERIFIED -> "◌"  // allowed but not proven
}

@Composable
fun BackupSection(vm: SystemViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(vm::export) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::openForRestore) }

    DzLabel("Backup & restore")
    Spacer(Modifier.height(8.dp))
    Text(
        "Saves your tasks, history, screen-time settings, budgets, transactions and preferences to a file you choose. " +
            "It stays on your phone unless you move it. The file is not encrypted and contains your payment history.",
        style = MaterialTheme.typography.bodyMedium, color = Dz.Muted,
    )
    Spacer(Modifier.height(12.dp))
    DzButton("Export backup", onClick = { save.launch("dayzero-backup-${LocalDate.now()}.json") })
    Spacer(Modifier.height(8.dp))
    DzButton("Restore from backup", onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, secondary = true)

    ui.pendingRestore?.let { d ->
        val c = d.counts()
        AlertDialog(
            onDismissRequest = vm::cancelRestore,
            title = { Text("Replace all current data?") },
            text = {
                Text(
                    "This file holds ${c.tasks} tasks, ${c.history} history entries, ${c.transactions} transactions and ${c.budgets} daily budgets" +
                        (if (d.createdAt > 0) " (saved ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(d.createdAt))})" else "") +
                        ".\n\nEverything currently in DAYZERO will be replaced. This cannot be undone — export a backup first if unsure.",
                )
            },
            confirmButton = { TextButton(onClick = vm::confirmRestore) { Text("Replace") } },
            dismissButton = { TextButton(onClick = vm::cancelRestore) { Text("Cancel") } },
        )
    }
}
