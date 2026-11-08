package com.dayzero.app.ui.settings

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayzero.app.domain.MoneyFormat
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzButton
import com.dayzero.app.ui.theme.DzLabel
import com.dayzero.app.ui.theme.DzPill

private val currencies = listOf("INR", "USD", "EUR", "GBP")

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel(), system: SystemViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val settings = s ?: return

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = DzSpace.screen)) {
        DzBackHeader("Settings", onBack)

        DzSection("Money")
        DzGroup {
            DzListRow("Daily spending limit", sub = "Set it on the MONEY tab. Changes there never rewrite past days.")
            DzDivider()
            Column(Modifier.padding(DzSpace.l)) {
                Text("Currency", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(DzSpace.s))
                DzSegmented(currencies, currencies.indexOf(settings.currency).coerceAtLeast(0), { i -> vm.update { it.copy(currency = currencies[i]) } })
            }
        }

        DzSection("Day")
        DzGroup {
            Row(Modifier.fillMaxWidth().padding(DzSpace.l), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Day starts at", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "%02d:%02d".format(settings.resetMinuteOfDay / 60, settings.resetMinuteOfDay % 60),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 28.sp),
                    )
                }
                DzRoundButton("−", "Start the day one hour earlier", { vm.update { it.copy(resetMinuteOfDay = (it.resetMinuteOfDay - 60 + 1440) % 1440) } })
                Spacer(Modifier.width(DzSpace.s))
                DzRoundButton("+", "Start the day one hour later", { vm.update { it.copy(resetMinuteOfDay = (it.resetMinuteOfDay + 60) % 1440) } })
            }
        }

        DzSection("Task reminders")
        DzGroup {
            DzListRow(
                "Notifications",
                trailing = {
                    Switch(
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { on -> vm.update { it.copy(notificationsEnabled = on) } },
                        colors = dzSwitchColors(),
                    )
                },
            )
            DzDivider()
            OptionRow("First reminder after", listOf(15, 30, 45, 60), settings.firstReminderMin) { m ->
                vm.update { it.copy(firstReminderMin = m) }
            }
            DzDivider()
            OptionRow("Then every", listOf(10, 15, 30, 60), settings.taskReminderIntervalMin) { m ->
                vm.update { it.copy(taskReminderIntervalMin = m) }
            }
        }

        DzSection("Screen-time interventions")
        DzGroup {
            OptionRow("Wait at least this long between alerts for the same app", listOf(5, 10, 15, 30), settings.interventionCooldownMin) { m ->
                vm.update { it.copy(interventionCooldownMin = m) }
            }
        }

        DeviceHealthSection(system)
        BackupSection(system)
        DzNavClearance()
    }
}

@Composable
private fun OptionRow(label: String, options: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(DzSpace.l)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Dz.Muted)
        Spacer(Modifier.height(DzSpace.s))
        DzSegmented(options.map { "$it min" }, options.indexOf(selected).coerceAtLeast(0), { onSelect(options[it]) })
    }
}
