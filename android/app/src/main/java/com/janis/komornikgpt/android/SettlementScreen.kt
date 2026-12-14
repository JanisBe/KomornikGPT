package com.janis.komornikgpt.android

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
                ToolbarAction(R.drawable.ic_refresh, "Odśwież", { load(state.convertedToPln) }, !state.busy)
            }
            Text(group.name, style = MaterialTheme.typography.titleMedium)
            RequestStatus(state)
            if (group.currencies.singleOrNull() != "PLN") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !state.convertedToPln,
                        onClick = { if (state.convertedToPln) load(false) },
                        label = { Text("Oryginalne waluty") },
                        enabled = !state.busy,
                    )
                    FilterChip(
                        selected = state.convertedToPln,
                        onClick = { if (!state.convertedToPln) load(true) },
                        label = { Text("Przelicz na PLN") },
                        enabled = !state.busy,
                    )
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
        items(state.settlements.orEmpty()) { entry ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("${entry.from} → ${entry.to}")
                    Text(
                        "${formatAmount(entry.amount)} ${entry.currency}",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
        item {
            Button(
                onClick = { confirm = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.busy && state.error == null && state.settlements != null &&
                        state.expenses.orEmpty().any { !it.paid },
            ) { Text("Rozlicz grupę") }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Rozliczyć grupę?") },
            text = { Text("Wszystkie nierozliczone wydatki w tej grupie zostaną oznaczone jako rozliczone.") },
            confirmButton = {
                TextButton(onClick = { confirm = false; onSettle() }) { Text("Rozlicz") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Anuluj") } },
        )
    }
}
