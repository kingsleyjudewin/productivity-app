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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayzero.app.domain.usage.UsageFormat
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzBackHeader
import com.dayzero.app.ui.theme.DzDivider
import com.dayzero.app.ui.theme.DzField
import com.dayzero.app.ui.theme.DzNavClearance
import com.dayzero.app.ui.theme.DzSpace
import com.dayzero.app.ui.theme.DzPill

@Composable
fun AppSelectionScreen(onBack: () -> Unit, vm: AppSelectionViewModel = hiltViewModel()) {
    val list by vm.list.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(horizontal = DzSpace.screen)) {
        DzBackHeader("Choose apps", onBack)
        Spacer(Modifier.height(DzSpace.s))
        DzField(value = query, onValueChange = { vm.query.value = it }, label = "Search")
        Spacer(Modifier.height(DzSpace.m))
        val apps = list
        when {
            apps == null -> Text("Loading…", color = Dz.Muted, style = MaterialTheme.typography.bodyLarge)
            apps.isEmpty() -> Text("No apps found.", color = Dz.Muted, style = MaterialTheme.typography.bodyLarge)
            else -> LazyColumn {
                items(apps, key = { it.app.pkg }) { a ->
                    Column(Modifier.fillMaxWidth().animateItem()) {
                        Row(
                            Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) { vm.toggle(a) }.padding(vertical = DzSpace.s),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(a.app.pkg, 36.dp)
                            Spacer(Modifier.width(DzSpace.m))
                            Column(Modifier.weight(1f)) {
                                Text(a.app.label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                val sub = when {
                                    a.selected -> "Limit ${UsageFormat.minutesOf(a.limitMin)}"
                                    a.app.suggested -> "Suggested"
                                    else -> null
                                }
                                if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = Dz.Muted)
                            }
                            DzPill(if (a.selected) "Added" else "Add", a.selected, { vm.toggle(a) })
                        }
                        DzDivider()
                    }
                }
                item { DzNavClearance() }
            }
        }
    }
}
