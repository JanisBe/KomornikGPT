package com.janis.komornikgpt.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject

@Composable
internal fun GroupsScreen(
    state: ScreenState,
    listState: LazyListState,
    onOpen: (Group) -> Unit,
    onCreate: () -> Unit,
    onReload: () -> Unit,
    onAddExpense: (Group) -> Unit,
    onSettlement: (Group) -> Unit,
    onEdit: (Group) -> Unit,
    onDelete: (Group) -> Unit,
    onStyle: (org.json.JSONObject) -> Unit,
    modifier: Modifier,
) {
    val repo = LocalWorkspace.current
    var search by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var revision by remember { mutableIntStateOf(0) }
    var balances by remember { mutableStateOf(emptyMap<Long, List<JSONObject>>()) }
    LaunchedEffect(revision, state.groups) {
        try {
            balances =
                repo.dashboard(false).list("groups").associate {
                    it.getLong("id") to it.list("balances")
                }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            balances = emptyMap()
        }
    }
    Column(
        modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ScreenToolbar("Grupy") {
            ToolbarAction(
                R.drawable.ic_refresh,
                "Odśwież",
                {
                    revision++
                    onReload()
                },
                !state.busy,
            )
            FilledIconButton(onCreate, enabled = !state.busy) {
                Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_add), "Nowa grupa")
            }
        }
        RequestStatus(state)
        OutlinedTextField(
            search,
            { search = it },
            Modifier.fillMaxWidth(),
            placeholder = { Text("Szukaj grupy") },
            singleLine = true,
        )
        SwitchRow(listOf("Aktywne", "Archiwum"), mode) { mode = it }
        val visible =
            state.groups.orEmpty().filter {
                (state.styles[it.id]?.optBoolean("archived") == true) == (mode == 1) &&
                        it.name.contains(search, true)
            }
        LazyColumn(state = listState) {
            if (visible.isEmpty())
                item { Text("Brak grup do wyświetlenia", Modifier.padding(vertical = 20.dp)) }
            val (pinned, others) = visible.partition { state.styles[it.id]?.optBoolean("pinned") == true }
            for ((title, section) in listOf("★  Przypięte" to pinned, "Pozostałe grupy" to others)) {
                if (section.isNotEmpty() && pinned.isNotEmpty())
                    item {
                        Text(
                            title,
                            Modifier.padding(vertical = 10.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                items(section, key = { it.id }) { group ->
                    var menu by remember { mutableStateOf(false) }
                    var delete by remember { mutableStateOf(false) }
                    var style by remember { mutableStateOf(false) }
                    GroupLine(
                        group,
                        state.styles[group.id],
                        balances[group.id],
                        { if (!state.busy) onOpen(group) },
                    ) {
                        Box {
                            ToolbarAction(
                                R.drawable.ic_more_vertical,
                                "Opcje grupy",
                                { menu = true },
                                !state.busy,
                            )
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(
                                    { Text("Dodaj wydatek") },
                                    {
                                        menu = false
                                        onAddExpense(group)
                                    },
                                )
                                DropdownMenuItem(
                                    { Text("Rozliczenia") },
                                    {
                                        menu = false
                                        onSettlement(group)
                                    },
                                )
                                DropdownMenuItem(
                                    { Text("Dostosuj grupę") },
                                    {
                                        menu = false
                                        style = true
                                    },
                                )
                                if (state.userId != null && state.userId == group.ownerId) {
                                    DropdownMenuItem(
                                        { Text("Edytuj grupę") },
                                        {
                                            menu = false
                                            onEdit(group)
                                        },
                                    )
                                    DropdownMenuItem(
                                        {
                                            Text(
                                                "Usuń grupę",
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        {
                                            menu = false
                                            delete = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (style)
                        GroupStyle(group, state.styles[group.id], { style = false }) {
                            style = false
                            onStyle(it)
                        }
                    if (delete)
                        GroupDeleteDialog(
                            group.name,
                            { delete = false },
                            {
                                delete = false
                                onDelete(group)
                            },
                        )
                }
            }
        }
    }
}
