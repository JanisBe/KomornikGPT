package com.janis.komornikgpt.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

import androidx.compose.ui.Alignment

@Composable
internal fun GroupsScreen(
    state: ScreenState,
    listState: LazyListState,
    onOpen: (Group) -> Unit,
    onCreate: () -> Unit,
    onAccountPage: (AccountPage) -> Unit,
    onReload: () -> Unit,
    onAddExpense: (Group) -> Unit,
    onSettlement: (Group) -> Unit,
    onEdit: (Group) -> Unit,
    onDelete: (Group) -> Unit,
    onStyle: (org.json.JSONObject) -> Unit,
    modifier: Modifier,
) {
    Column(modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenToolbar("Moje grupy") {
            ToolbarAction(R.drawable.ic_refresh, "Odśwież", onReload, !state.busy)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCreate, enabled = !state.busy) { Text("Nowa grupa") }
            FilledTonalButton(
                onClick = { onAccountPage(AccountPage.EXPENSES) },
                enabled = !state.busy
            ) { Text("Moje wydatki") }
        }
        RequestStatus(state)

        val styles = state.styles
        var archive by rememberSaveable { mutableStateOf(false) }
        FilterChip(archive, { archive = !archive }, { Text(if (archive) "Wróć do aktywnych" else "Archiwum") })
        val groups = state.groups.orEmpty().filter { (styles[it.id]?.optBoolean("archived") == true) == archive }
            .sortedByDescending { styles[it.id]?.optBoolean("pinned") == true }
        if (archive && groups.isEmpty()) Text("Archiwum jest puste.")
        else if (state.groups?.isEmpty() == true) {
            Text("Utwórz grupę, żeby dodać pierwszy wydatek.")
        }
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(groups, key = { it.id }) { group ->
                var menuOpen by remember { mutableStateOf(false) }
                var confirmDelete by rememberSaveable { mutableStateOf(false) }
                val canManage = state.userId != null && state.userId == group.ownerId
                Card(onClick = { onOpen(group) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    GroupStyle(group, styles[group.id]) { change ->
                        onStyle(change)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            group.name, Modifier.weight(1f).padding(vertical = 10.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        ToolbarAction(R.drawable.ic_add, "Dodaj wydatek", { onAddExpense(group) }, !state.busy)
                        ToolbarAction(R.drawable.ic_settlement, "Rozliczenia", { onSettlement(group) }, !state.busy)
                        Box {
                            ToolbarAction(R.drawable.ic_more_vertical, "Opcje grupy", { menuOpen = true }, !state.busy)
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Edytuj grupę") },
                                    enabled = canManage && !state.busy,
                                    onClick = {
                                        menuOpen = false
                                        onEdit(group)
                                    })
                                DropdownMenuItem(
                                    text = { Text("Usuń grupę") },
                                    enabled = canManage && !state.busy,
                                    colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error),
                                    onClick = {
                                        menuOpen = false
                                        confirmDelete = true
                                    },
                                )
                            }
                        }
                    }
                    Column(
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (group.description.isNotBlank()) Text(group.description)
                        Text(
                            listOf("Liczba członków: ${group.members.size}", group.currency)
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (confirmDelete && canManage) {
                    GroupDeleteDialog(group.name, { confirmDelete = false }, { onDelete(group) })
                }
            }
        }
    }
}
