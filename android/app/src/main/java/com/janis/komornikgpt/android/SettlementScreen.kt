package com.janis.komornikgpt.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun SettlementScreen(
    group: Group,
    state: ScreenState,
    onBack: () -> Unit,
    onLoad: (Boolean) -> Unit,
    onSettle: () -> Unit,
    modifier: Modifier,
) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    var requestedConversion by rememberSaveable { mutableStateOf(state.convertedToPln) }
    val load: (Boolean) -> Unit = {
        requestedConversion = it
        onLoad(it)
    }
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenToolbar("Rozliczenia", onBack = onBack, backEnabled = !state.busy) {
                ToolbarAction(
                    R.drawable.ic_refresh,
                    "Odśwież",
                    { load(state.convertedToPln) },
                    !state.busy,
                )
            }
            Text(group.name, style = MaterialTheme.typography.titleMedium)
            RequestStatus(state)
            if (group.currencies.singleOrNull() != "PLN") {
                Spacer(Modifier.height(14.dp))
                SwitchRow(
                    listOf("Oryginalne waluty", "Przelicz na PLN"),
                    if (state.convertedToPln) 1 else 0,
                ) {
                    if (!state.busy && state.convertedToPln != (it == 1)) load(it == 1)
                }
            }
        }
        if (state.error != null && !state.busy) {
            item {
                OutlinedButton(onClick = { load(requestedConversion) }) { Text("Ponów pobieranie") }
            }
        }
        if (state.settlements?.isEmpty() == true) {
            item { Text("Brak przelewów do wykonania.") }
        }
        if (!state.settlements.isNullOrEmpty())
            item {
                Hero {
                    val personal =
                        memberBalances(state.expenses.orEmpty(), state.userId).filterValues {
                            it.signum() != 0
                        }
                    if (!state.convertedToPln && personal.isNotEmpty())
                        personal.forEach { (currency, value) ->
                            Text(
                                if (value.signum() > 0) "Otrzymasz" else "Oddasz",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                cash(value.abs(), currency),
                                style = MaterialTheme.typography.headlineMedium,
                            )
                        }
                    else {
                        Text("Suma przelewów grupy", style = MaterialTheme.typography.titleMedium)
                        state.settlements
                            .groupBy { it.currency }
                            .forEach { (currency, rows) ->
                                Text(
                                    cash(rows.sumOf { it.amount }, currency),
                                    style = MaterialTheme.typography.headlineMedium,
                                )
                            }
                    }
                }
                Text(
                    "Przelewy",
                    Modifier.padding(top = 18.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        items(state.settlements.orEmpty()) { entry ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text(
                    "${entry.from}  →  ${entry.to}",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    cash(entry.amount, entry.currency),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            androidx.compose.material3.HorizontalDivider()
        }
        item {
            Text(
                "Rozliczenie obejmie wszystkie nierozliczone wydatki grupy.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        item {
            Button(
                onClick = { confirm = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                enabled =
                    !state.busy &&
                            state.error == null &&
                            state.settlements != null &&
                        state.expenses.orEmpty().any { !it.paid },
            ) {
                Text("Rozlicz grupę")
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Rozliczyć grupę?") },
            text = {
                Text(
                    "Wszystkie nierozliczone wydatki w tej grupie zostaną oznaczone jako rozliczone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirm = false
                        onSettle()
                    }
                ) {
                    Text("Rozlicz")
                }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Anuluj") } },
        )
    }
}
