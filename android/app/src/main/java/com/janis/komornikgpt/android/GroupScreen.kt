package com.janis.komornikgpt.android

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val polishLocale = Locale.forLanguageTag("pl-PL")
private val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(polishLocale)

@Composable
internal fun GroupScreen(
    group: Group,
    state: ScreenState,
    onReload: () -> Unit,
    onBack: () -> Unit,
    onExpense: (Expense?) -> Unit,
    onSettlement: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
    readOnly: Boolean = false,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val expensesByDate = remember(state.expenses) { state.expenses.orEmpty().groupBy { it.date.toLocalDate() } }
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(
                onClick = onBack,
                enabled = !readOnly || !state.busy
            ) { Text(if (readOnly) "Wróć" else "Wróć do grup") }
            TextButton(onClick = onReload, enabled = !state.busy) { Text("Odśwież") }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            RequestStatus(state)
        }
        LazyColumn(
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(group.name, style = MaterialTheme.typography.headlineMedium)
                    if (group.description.isNotBlank()) Text(group.description)
                    if (group.currency.isNotBlank()) Text("Waluta domyślna: ${group.currency}")
                    if (group.currencies.isNotEmpty()) Text("Dostępne waluty: ${group.currencies.joinToString()}")
                    if (group.members.isNotEmpty()) Text("Członkowie: ${group.members.joinToString { it.name }}")
                    if (!readOnly) {
                        Button(onClick = { onExpense(null) }, enabled = !state.busy && state.expenses != null) {
                            Text("Dodaj wydatek")
                        }
                        TextButton(onClick = onSettlement, enabled = !state.busy && state.expenses != null) {
                            Text("Rozliczenia")
                        }
                    }
                    if (group.public && group.viewToken.isNotBlank()) {
                        TextButton(onClick = {
                            val link = Uri.parse(BuildConfig.BACKEND_URL).buildUpon()
                                .appendPath("groups").appendPath(group.id.toString())
                                .appendQueryParameter("token", group.viewToken).build()
                            val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, link.toString())
                            context.startActivity(Intent.createChooser(intent, null))
                        }) { Text("Udostępnij grupę") }
                    }
                    if (!readOnly && state.userId != null && state.userId == group.ownerId) {
                        TextButton(onClick = onEdit, enabled = !state.busy) { Text("Edytuj grupę") }
                        TextButton(
                            onClick = { confirmDelete = true },
                            enabled = !state.busy && state.expenses != null
                        ) {
                            Text("Usuń grupę")
                        }
                    }
                }
            }
            item { Text("Historia wydatków", style = MaterialTheme.typography.titleLarge) }
            if (!state.expenses.isNullOrEmpty()) {
                item { ExportButton(listOf(GroupExpenses(group.name, state.expenses)), !state.busy) }
            }
            if (state.expenses?.isEmpty() == true) {
                item { Text("Nie dodano jeszcze wydatków.") }
            }
            expensesByDate.forEach { (date, expenses) ->
                item(key = date.toString()) {
                    Text(
                        dateFormat.format(date),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                items(expenses, key = { it.id }) {
                    if (readOnly) ExpenseCard(it) else ExpenseCard(it, !state.busy) { onExpense(it) }
                }
            }
        }
    }
    if (confirmDelete) {
        val unpaid = state.expenses.orEmpty().any { !it.paid }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Usunąć grupę „${group.name}”?") },
            text = {
                Text(
                    if (unpaid) "Grupa zawiera nierozliczone wydatki. Usunięcie grupy jest nieodwracalne."
                    else "Usunięcie grupy jest nieodwracalne."
                )
            },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Usuń grupę") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") } },
        )
    }
}

@Composable
internal fun ExpenseCard(expense: Expense, enabled: Boolean = true, onOpen: (() -> Unit)? = null) {
    val amount = remember(expense.amount) { formatAmount(expense.amount) }
    var showSplits by rememberSaveable { mutableStateOf(false) }
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(expense.description.ifBlank { "Wydatek" }, style = MaterialTheme.typography.titleMedium)
            Text("$amount ${expense.currency}", style = MaterialTheme.typography.titleLarge)
            Text(dateFormat.format(expense.date))
            Text("Zapłacił(a): ${expense.payer}")
            expenseCategories[expense.category]?.let { Text(it) }
            Text(if (expense.paid) "Rozliczony" else "Nierozliczony")
            if (expense.splits.isNotEmpty()) {
                TextButton(onClick = { showSplits = !showSplits }) {
                    Text(if (showSplits) "Ukryj podział" else "Pokaż podział")
                }
                if (showSplits) expense.splits.forEach { split ->
                    Text("${split.name}: ${formatAmount(split.amount)} ${expense.currency}")
                }
            }
        }
    }
    if (onOpen == null) Card(Modifier.fillMaxWidth(), content = { body() })
    else Card(onClick = onOpen, enabled = enabled, modifier = Modifier.fillMaxWidth(), content = { body() })
}

internal fun formatAmount(amount: java.math.BigDecimal): String =
    NumberFormat.getNumberInstance(polishLocale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = amount.scale().coerceAtLeast(2)
    }.format(amount)
