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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayzero.app.domain.HistoryFilter
import com.dayzero.app.domain.HistoryFormatter
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzBackHeader
import com.dayzero.app.ui.theme.DzDivider
import com.dayzero.app.ui.theme.DzNavClearance
import com.dayzero.app.ui.theme.DzSection
import com.dayzero.app.ui.theme.DzSpace
import com.dayzero.app.ui.theme.DzPill
import com.dayzero.app.ui.util.fmtDateTime
import com.dayzero.app.ui.util.fmtTime

@Composable
fun HistoryScreen(onBack: () -> Unit, vm: HistoryViewModel = hiltViewModel()) {
    val filter by vm.filter.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val grouped = androidx.compose.runtime.remember(entries) { entries.groupBy { it.dayKey } }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    com.dayzero.app.ui.util.LoadMoreEffect(listState, onLoadMore = vm::loadMore)

    Column(Modifier.fillMaxSize().padding(horizontal = DzSpace.screen)) {
        DzBackHeader("History", onBack)
        Spacer(Modifier.height(DzSpace.m))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DzSpace.s)) {
            HistoryFilter.entries.forEach { f ->
                DzPill(f.label, filter == f, { vm.select(f) }, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(DzSpace.l))
        if (entries.isEmpty()) {
            Text("Nothing recorded.", style = MaterialTheme.typography.bodyLarge, color = Dz.Muted)
        }
        LazyColumn(state = listState) {
            grouped.forEach { (day, list) ->
                item(key = "d-$day") { DzSection(day) }
                items(list, key = { it.id }) { e ->
                    Column(Modifier.fillMaxWidth().animateItem()) {
                        Column(Modifier.fillMaxWidth().padding(vertical = DzSpace.m)) {
                            Row {
                                Text(e.taskName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Text(fmtTime(e.timestamp), style = MaterialTheme.typography.bodyMedium, color = Dz.Muted)
                            }
                            Text(HistoryFormatter.describe(e, ::fmtDateTime), style = MaterialTheme.typography.bodyMedium, color = Dz.Muted)
                        }
                        DzDivider()
                    }
                }
            }
            item { DzNavClearance() }
        }
    }
}
