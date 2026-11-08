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
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayzero.app.data.local.TransactionEntity
import com.dayzero.app.data.repo.TransactionDraft
import com.dayzero.app.domain.MoneyFormat
import com.dayzero.app.domain.TransactionSource
import com.dayzero.app.domain.TransactionType
import com.dayzero.app.domain.money.TxCategory
import com.dayzero.app.domain.money.TxFilter
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzBackHeader
import com.dayzero.app.ui.theme.DzDialog
import com.dayzero.app.ui.theme.DzDivider
import com.dayzero.app.ui.theme.DzField
import com.dayzero.app.ui.theme.DzLabel
import com.dayzero.app.ui.theme.DzNavClearance
import com.dayzero.app.ui.theme.DzSpace
import com.dayzero.app.ui.theme.DzTextAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dayzero.app.ui.theme.DzPill
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val fmt = DateTimeFormatter.ofPattern("d MMM, h:mm a")

@Composable
fun MoneyHistoryScreen(onBack: () -> Unit, vm: MoneyViewModel = hiltViewModel()) {
    val list by vm.history.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val currency by vm.currency.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<TransactionEntity?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = DzSpace.screen)) {
        DzBackHeader("History", onBack)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = DzSpace.m), horizontalArrangement = Arrangement.spacedBy(DzSpace.s)) {
            TxFilter.entries.forEach { f -> DzPill(f.label, f == filter, { vm.select(f) }) }
        }
        if (list.isEmpty()) Text("No transactions here.", color = Dz.Muted, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = DzSpace.l))
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        com.dayzero.app.ui.util.LoadMoreEffect(listState, onLoadMore = vm::loadMore)
        LazyColumn(state = listState) {
            items(list, key = { it.id }) { t -> TransactionRow(t, currency, Modifier.animateItem()) { editing = t } }
            item { DzNavClearance() }
        }
    }
    editing?.let { t ->
        TransactionDialog(t, currency, onDismiss = { editing = null },
            onSave = { d, done -> vm.save(t.id, d) { err -> done(err); if (err == null) editing = null } },
            onDelete = { vm.delete(t.id); editing = null })
    }
}

/** Merchant + description on the left; amount + date on the right. Shared by the Money tab and full history. */
@Composable
internal fun TransactionRow(t: TransactionEntity, currency: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val sign = when (t.type) { TransactionType.EXPENSE -> "−"; TransactionType.INCOME, TransactionType.REFUND -> "+"; else -> "" }
    val amount = if (t.amountMinor > 0) sign + MoneyFormat.format(t.amountMinor, currency) else "?"
    val src = if (t.source == TransactionSource.AUTO) "auto" else "manual"
    val cat = TxCategory.fromName(t.category)?.label ?: "Uncategorised"
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = DzSpace.m)
                .semantics(mergeDescendants = true) { contentDescription = "${t.merchant ?: "Unknown"}, ${typeWord(t.type)} $amount, $cat" },
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(t.merchant ?: "Unknown", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text("${typeWord(t.type)} · $src · $cat", style = MaterialTheme.typography.bodyMedium, color = Dz.Muted)
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = DzSpace.m)) {
                Text(amount, style = MaterialTheme.typography.titleMedium)
                Text(
                    fmt.format(Instant.ofEpochMilli(t.timestamp).atZone(ZoneId.systemDefault())),
                    style = MaterialTheme.typography.bodySmall, color = Dz.Muted,
                )
            }
        }
        DzDivider()
    }
}

/** Add (t == null) or edit. Auto-detected transactions can be corrected and categorised here too. */
@Composable
fun TransactionDialog(
    t: TransactionEntity?, currency: String, onDismiss: () -> Unit,
    onSave: (TransactionDraft, (String?) -> Unit) -> Unit, onDelete: (() -> Unit)? = null,
) {
    var amount by remember { mutableStateOf(t?.amountMinor?.takeIf { it > 0 }?.let { MoneyFormat.format(it, currency).filter { c -> c.isDigit() || c == '.' } } ?: "") }
    var merchant by remember { mutableStateOf(t?.merchant ?: "") }
    var cat by remember { mutableStateOf(TxCategory.fromName(t?.category)) }
    var type by remember { mutableStateOf(t?.type ?: TransactionType.EXPENSE) }
    var error by remember { mutableStateOf<String?>(null) }
    val ts = t?.timestamp ?: System.currentTimeMillis()
    val minor = MoneyFormat.parseMinor(amount.ifBlank { "0" })
    val types = listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.REFUND, TransactionType.FAILED, TransactionType.UNKNOWN)

    DzDialog(
        title = if (t == null) "Add transaction" else "Edit transaction",
        onDismiss = onDismiss,
        confirmLabel = "Save",
        confirmEnabled = minor != null && minor > 0,
        onConfirm = { onSave(TransactionDraft(minor!!, merchant, cat, ts, type)) { error = it } },
    ) {
        DzField(
            amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, "Amount",
            prefix = MoneyFormat.symbol(currency), isError = minor == null, keyboardType = KeyboardType.Decimal,
        )
        Spacer(Modifier.height(DzSpace.m))
        DzField(merchant, { merchant = it.take(60) }, "Merchant / description")
        Spacer(Modifier.height(DzSpace.l))
        DzLabel("Type")
        Spacer(Modifier.height(DzSpace.s))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            types.filter { t != null || it == TransactionType.EXPENSE || it == TransactionType.INCOME }
                .forEach { DzPill(typeWord(it), type == it, { type = it }) }
        }
        Spacer(Modifier.height(DzSpace.l))
        DzLabel("Category")
        Spacer(Modifier.height(DzSpace.s))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TxCategory.entries.forEach { DzPill(it.label, cat == it, { cat = if (cat == it) null else it }) }
        }
        if (t?.originalAmountMinor != null) {
            Spacer(Modifier.height(DzSpace.m))
            Text("Detected: ${MoneyFormat.format(t.originalAmountMinor, currency)}", color = Dz.Muted, style = MaterialTheme.typography.bodyMedium)
        }
        error?.let { Spacer(Modifier.height(DzSpace.m)); Text(it, color = Dz.Black, style = MaterialTheme.typography.bodyMedium) }
        if (onDelete != null) {
            Spacer(Modifier.height(DzSpace.m))
            DzTextAction("Delete transaction", onDelete)
        }
    }
}
