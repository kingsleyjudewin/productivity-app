package com.dayzero.app.ui.money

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
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayzero.app.domain.money.KnownPaymentApps
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzBackHeader
import com.dayzero.app.ui.theme.DzDivider
import com.dayzero.app.ui.theme.DzGroup
import com.dayzero.app.ui.theme.DzListRow
import com.dayzero.app.ui.theme.DzNavClearance
import com.dayzero.app.ui.theme.DzSection
import com.dayzero.app.ui.theme.DzSpace
import com.dayzero.app.ui.theme.dzSwitchColors
import androidx.compose.material3.Switch
import com.dayzero.app.ui.theme.DzButton
import com.dayzero.app.ui.theme.DzLabel

@Composable
fun PaymentSetupScreen(onBack: () -> Unit, vm: MoneyViewModel = hiltViewModel()) {
    val ctx = LocalContext.current
    val selected by vm.selectedApps.collectAsStateWithLifecycle()
    var access by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) access = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val pm = ctx.packageManager
    val installed = KnownPaymentApps.apps.filter { runCatching { pm.getPackageInfo(it.first, 0) }.isSuccess }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = DzSpace.screen)) {
        DzBackHeader("Payment apps", onBack)
        Spacer(Modifier.height(DzSpace.l))
        Text(
            "DAYZERO can log your UPI payments automatically by reading the payment notifications those apps show. " +
                "Android groups this under \"Notification access\", which technically covers every app, so DAYZERO " +
                "discards everything except the apps you tick below, without reading it. " +
                "It never reads SMS or OTPs, never stores notification text (only amount, merchant and time), " +
                "and nothing ever leaves your phone.",
            style = MaterialTheme.typography.bodyLarge,
        )
        DzSection("Notification access")
        DzGroup {
            DzListRow("Status", value = if (access) "On" else "Off")
        }
        if (!access) Text("Automatic tracking is not running.", style = MaterialTheme.typography.bodyMedium, color = Dz.Muted, modifier = Modifier.padding(top = DzSpace.s))
        Spacer(Modifier.height(DzSpace.m))
        DzButton(if (access) "Manage notification access" else "Turn on notification access", onClick = {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        DzSection("Track these apps")
        if (installed.isEmpty()) Text("None of the supported payment apps were found on this phone. You can still add expenses by hand.", color = Dz.Muted, style = MaterialTheme.typography.bodyMedium)
        else DzGroup {
            installed.forEachIndexed { i, (pkg, label) ->
                if (i > 0) DzDivider()
                val on = selected.any { it.packageName == pkg }
                DzListRow(
                    label, sub = if (on) "Tracking" else null,
                    onClick = { vm.toggleApp(pkg, label, !on) },
                    trailing = { Switch(checked = on, onCheckedChange = { vm.toggleApp(pkg, label, it) }, colors = dzSwitchColors()) },
                )
            }
        }
        Spacer(Modifier.height(DzSpace.l))
        Text(
            "Notification wording differs between apps and versions. Anything DAYZERO is not sure about is saved as " +
                "\"Unverified\" and never counted until you confirm it.",
            style = MaterialTheme.typography.bodyMedium, color = Dz.Muted,
        )
        DzNavClearance()
    }
}
