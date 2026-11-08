package com.dayzero.app.ui.money

import com.dayzero.app.ui.theme.*
import com.dayzero.app.data.local.TransactionEntity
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayzero.app.domain.MoneyFormat
import com.dayzero.app.domain.TransactionType
import com.dayzero.app.domain.money.BudgetState
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzButton
import com.dayzero.app.ui.theme.DzLabel
import com.dayzero.app.ui.theme.DzPill
import com.dayzero.app.ui.theme.DzStat

@Composable
fun MoneyScreen(onHistory: () -> Unit, onSetup: () -> Unit, vm: MoneyViewModel = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val today by vm.history.collectAsStateWithLifecycle()
    val currency by vm.currency.collectAsStateWithLifecycle()
    var budgetDialog by remember { mutableStateOf(false) }
    var addDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TransactionEntity?>(null) }
    val c = st.currency

    MoneyContent(
        st, today, currency,
        onAdd = { addDialog = true }, onBudget = { budgetDialog = true }, onHistory = onHistory, onSetup = onSetup,
        onEdit = { editing = it }, onLoadMore = vm::loadMore,
    )

    if (budgetDialog) BudgetDialog(c, st.status.limitMinor, onDismiss = { budgetDialog = false }) { minor, tomorrow ->
        vm.setBudget(minor, tomorrow); budgetDialog = false
    }
    if (addDialog) TransactionDialog(null, c, onDismiss = { addDialog = false }, onSave = { d, done -> vm.save(null, d) { err -> done(err); if (err == null) addDialog = false } })
    editing?.let { t ->
        TransactionDialog(t, currency, onDismiss = { editing = null },
            onSave = { d, done -> vm.save(t.id, d) { err -> done(err); if (err == null) editing = null } },
            onDelete = { vm.delete(t.id); editing = null })
    }
}

/** Stateless layout for the MONEY tab. */
@Composable
fun MoneyContent(
    st: MoneyState, today: List<TransactionEntity>, currency: String,
    onAdd: () -> Unit, onBudget: () -> Unit, onHistory: () -> Unit, onSetup: () -> Unit, onEdit: (TransactionEntity) -> Unit,
    onLoadMore: () -> Unit = {},
) {
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    com.dayzero.app.ui.util.LoadMoreEffect(listState, onLoadMore = onLoadMore)
    val b = st.status
    val c = st.currency
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = DzSpace.screen), state = listState) {
        item(key = "hero") {
            DzScreenTitle("MONEY")
            Spacer(Modifier.height(DzSpace.l))
            DzLabel("Spent today")
            Text(
                MoneyFormat.format(b.spentMinor, c),
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 64.sp, lineHeight = 68.sp),
                modifier = Modifier.padding(top = DzSpace.xs),
            )
            Text(
                b.label(c), style = MaterialTheme.typography.titleMedium,
                color = if (b.state == BudgetState.OVER) Dz.Black else Dz.Muted,
            )
            if (b.limitMinor > 0) {
                Spacer(Modifier.height(DzSpace.m))
                DzProgressBar(b.spentMinor.toFloat() / b.limitMinor, description = "Spent against today's budget")
            }
            Spacer(Modifier.height(DzSpace.l))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DzSpace.l)) {
                DzMetric("Today's budget", if (b.limitMinor > 0) MoneyFormat.format(b.limitMinor, c) else "—", Modifier.weight(1f), valueSize = 26)
                DzMetric("Remaining", if (b.state == BudgetState.NO_BUDGET) "—" else MoneyFormat.format(b.remainingMinor, c), Modifier.weight(1f), valueSize = 26)
            }
            if (st.unknown > 0) {
                Spacer(Modifier.height(DzSpace.l))
                DzNotice("${st.unknown} payment(s) need your check.", "Review", onHistory)
            }
            Spacer(Modifier.height(DzSpace.xl))
            DzButton("Add expense", onClick = { onAdd() })
            Spacer(Modifier.height(DzSpace.m))
            DzButton("Set daily budget", onClick = { onBudget() }, secondary = true)
            DzSection("Transaction history")
        }
        if (today.isEmpty()) {
            item(key = "none") { Text("No transactions today.", style = MaterialTheme.typography.bodyLarge, color = Dz.Muted) }
        }
        items(today, key = { it.id }) { t ->
            TransactionRow(t, currency, Modifier.animateItem()) { onEdit(t) }
        }
        item(key = "links") {
            Spacer(Modifier.height(DzSpace.xl))
            DzGroup {
                DzListRow("All history", chevron = true, onClick = onHistory)
                DzDivider()
                DzListRow("Payment apps", sub = "Automatic tracking from UPI notifications", chevron = true, onClick = onSetup)
            }
            DzNavClearance()
        }
    }
}

@Composable
fun BudgetDialog(currency: String, current: Long, onDismiss: () -> Unit, onSave: (Long, Boolean) -> Unit) {
    var text by remember { mutableStateOf(if (current > 0) MoneyFormat.format(current, currency).filter { it.isDigit() || it == '.' } else "") }
    var tomorrow by remember { mutableStateOf(false) }
    val parsed = MoneyFormat.parseMinor(text.ifBlank { "0" })
    DzDialog(
        title = "Daily budget",
        onDismiss = onDismiss,
        confirmLabel = "Save",
        confirmEnabled = parsed != null,
        onConfirm = { parsed?.let { onSave(it, tomorrow) } },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DzSpace.s)) {
            listOf(100, 200, 300, 500).forEach { v -> DzPill("${MoneyFormat.symbol(currency)}$v", text == "$v", { text = "$v" }, Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(DzSpace.m))
        DzField(
            value = text, onValueChange = { text = it.filter { ch -> ch.isDigit() || ch == '.' } },
            label = "Custom amount", isError = parsed == null, keyboardType = KeyboardType.Decimal,
            prefix = MoneyFormat.symbol(currency),
        )
        Spacer(Modifier.height(DzSpace.l))
        DzSegmented(listOf("From today", "From tomorrow"), if (tomorrow) 1 else 0, { tomorrow = it == 1 })
        Spacer(Modifier.height(DzSpace.m))
        Text("Past days keep the budget they had. Empty = no budget.", style = MaterialTheme.typography.bodyMedium, color = Dz.Muted)
    }
}

internal fun typeWord(t: TransactionType) = when (t) {
    TransactionType.EXPENSE -> "Spent"
    TransactionType.INCOME -> "Received"
    TransactionType.REFUND -> "Refund"
    TransactionType.FAILED -> "Failed"
    TransactionType.PENDING -> "Pending"
    TransactionType.UNKNOWN -> "Unverified"
}
