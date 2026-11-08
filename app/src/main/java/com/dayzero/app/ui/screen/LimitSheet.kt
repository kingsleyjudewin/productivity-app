package com.dayzero.app.ui.screen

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzButton
import com.dayzero.app.ui.theme.DzLabel
import com.dayzero.app.ui.theme.DzField
import com.dayzero.app.ui.theme.DzSheet
import com.dayzero.app.ui.theme.DzSpace
import com.dayzero.app.ui.theme.DzPill

/**
 * Pick a limit in minutes: presets or a custom value. [allowOff] adds a "No limit" choice (0),
 * [onRemove] adds a "Stop monitoring" button.
 */
@Composable
fun LimitSheet(
    title: String,
    current: Int,
    presets: List<Int>,
    allowOff: Boolean,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    var minutes by remember { mutableStateOf(current) }
    var custom by remember { mutableStateOf(if (current in presets || current == 0) "" else current.toString()) }
    val customValue = custom.toIntOrNull()
    val chosen = if (custom.isNotBlank()) customValue else minutes
    val valid = chosen != null && (chosen in 1..1440 || (allowOff && chosen == 0))

    DzSheet(onDismiss = onDismiss) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(DzSpace.xl))
        DzLabel("Daily limit")
        Spacer(Modifier.height(DzSpace.s))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DzSpace.s)) {
            if (allowOff) DzPill("Off", custom.isBlank() && minutes == 0, { minutes = 0; custom = "" }, Modifier.weight(1f))
            presets.forEach { p ->
                DzPill(if (p < 60) "$p" else "${p / 60}h", custom.isBlank() && minutes == p, { minutes = p; custom = "" }, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(DzSpace.m))
        DzField(
            value = custom, onValueChange = { custom = it.filter(Char::isDigit).take(4) },
            label = "Custom (minutes)", keyboardType = KeyboardType.Number,
            isError = custom.isNotBlank() && !valid,
        )
        Spacer(Modifier.height(DzSpace.xl))
        DzButton("Save", enabled = valid, onClick = { chosen?.let(onSave); onDismiss() })
        if (onRemove != null) {
            Spacer(Modifier.height(DzSpace.m))
            DzButton("Stop monitoring", secondary = true, onClick = { onRemove(); onDismiss() })
        }
    }
}
