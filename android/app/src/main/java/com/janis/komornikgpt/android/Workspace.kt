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

internal enum class Page(val label: String, val icon: Int) {
    HOME("Pulpit", R.drawable.ic_home),
    GROUPS("Grupy", R.drawable.ic_groups),
    ADD("Dodaj", R.drawable.ic_add),
    ANALYSIS("Analizy", R.drawable.ic_analytics),
    PROFILE("Profil", R.drawable.ic_profile),
    HISTORY("Historia", R.drawable.ic_calendar),
    RULES("Kategorie", R.drawable.ic_star)
}

internal val LocalWorkspace = staticCompositionLocalOf<WorkspaceRepository> { error("Brak sesji") }

@Composable
internal fun Navigation(page: Page, enabled: Boolean, select: (Page) -> Unit) {
    NavigationBar {
        listOf(Page.HOME, Page.GROUPS, Page.ADD, Page.ANALYSIS, Page.PROFILE).forEach {
            NavigationBarItem(
                page == it, { select(it) }, enabled = enabled,
                icon = { Icon(androidx.compose.ui.res.painterResource(it.icon), null) },
                label = { Text(it.label, maxLines = 1) })
        }
    }
}

@Composable
internal fun <T> Resource(key: Any?, load: suspend () -> T, content: @Composable (T, () -> Unit) -> Unit) {
    var revision by remember { mutableIntStateOf(0) }
    var data by remember(key) { mutableStateOf<T?>(null) }
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key, revision) {
        failed = false
        try {
            data = load()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    if (failed) TextButton({ revision++ }) { Text("Błąd pobierania · Ponów") }
    else if (data == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    data?.let { content(it) { revision++ } }
}

@Composable
internal fun rememberOperation(): (suspend () -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (failed) Text(
        "Operacja nie powiodła się. Sprawdź połączenie i spróbuj ponownie.",
        color = MaterialTheme.colorScheme.error
    )
    return { action ->
        if (!running) {
            running = true
            failed = false
            scope.launch {
                try {
                    action()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed = true
                } finally {
                    running = false
                }
            }
        }
    }
}

@Composable
internal fun WorkspaceScreen(
    page: Page,
    state: ScreenState,
    modifier: Modifier,
    model: MainViewModel,
    history: HistoryViewModel,
    navigate: (Page) -> Unit
) {
    val repo = LocalWorkspace.current
    val groups = state.groups.orEmpty().associateBy { it.id }
    Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenToolbar(page.label, onBack = if (page == Page.HOME) null else ({ navigate(Page.HOME) }))
        RequestStatus(state)
        when (page) {
            Page.HOME -> {
                var pln by rememberSaveable { mutableStateOf(false) }
                Row {
                    TextButton({ navigate(Page.HISTORY) }) { Text("Historia zmian") }
                    FilterChip(pln, { pln = !pln }, { Text("Przelicz na PLN") })
                }
                Resource(pln, { repo.dashboard(pln) }) { data, refresh ->
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { TextButton({ model.reload(); refresh() }) { Text("Odśwież saldo") } }
                        if (data.list("totals").isEmpty()) item { Text("Brak otwartych sald") }
                        items(data.list("totals")) { total ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(
                                        "Saldo " + total.str("net") + " " + total.str("currency"),
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    Text("Otrzymasz " + total.str("incoming") + "   ·   Oddasz " + total.str("outgoing"))
                                }
                            }
                        }
                        if (pln) item { Text("Szacunkowo w PLN  " + data.str("estimatedPln").ifBlank { "brak kursu" }) }
                        item { Text("Przelewy", style = MaterialTheme.typography.titleLarge) }
                        items(data.list("transfers")) { row ->
                            val amount = row.money("amount")
                            groups[row.getLong("groupId")]?.let { group ->
                                TextButton({ model.settlement.openSettlementFromList(group) }) {
                                    Text(
                                        group.name + " · " + (if (amount.signum() < 0) "Oddasz " else "Otrzymasz od ") +
                                                row.str("name") + "  " + amount.abs() + " " + row.str("currency")
                                    )
                                }
                            }
                        }
                        item { Text("Grupy", style = MaterialTheme.typography.titleLarge) }
                        items(
                            data.list("groups")
                                .sortedByDescending { state.styles[it.getLong("id")]?.optBoolean("pinned") == true }) { row ->
                            groups[row.getLong("id")]?.let { group ->
                                TextButton({ model.group.openGroup(group) }) {
                                    Text(
                                        (if (state.styles[group.id]?.optBoolean("pinned") == true) "★ " else "") + group.name + "  " + row.list(
                                            "balances"
                                        ).joinToString { it.str("amount") + " " + it.str("currency") })
                                }
                            }
                        }
                        item { Text("Ostatnie wydatki", style = MaterialTheme.typography.titleLarge) }
                        items(data.list("activity")) { row ->
                            groups[row.getLong("groupId")]?.let { group ->
                                TextButton({ model.expense.openRecent(group, row.getLong("id")) }) {
                                    Text(
                                        group.name + " · " + row.str("description") + "  " + row.str("amount") + " " + row.str(
                                            "currency"
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Page.RULES -> CategoryRules(repo)
            else -> {
                var group by rememberSaveable(page) { mutableStateOf(0L) }
                ChoiceMenu(
                    "Grupa", groups[group]?.name ?: "Wszystkie", listOf(0L to "Wszystkie") +
                            groups.values.map { it.id to it.name }, true
                ) { group = it }
                if (page == Page.HISTORY) History(repo, group, groups, history)
                else Analytics(repo, group, state.userId)
            }
        }
    }
}
