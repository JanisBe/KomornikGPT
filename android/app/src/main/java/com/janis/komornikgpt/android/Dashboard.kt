package com.janis.komornikgpt.android

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import java.math.BigDecimal

@Composable
internal fun Dashboard(state: ScreenState, model: MainViewModel, navigate: (Page) -> Unit) {
    var pln by rememberSaveable { mutableStateOf(false) }
    var transfers by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf("PLN") }
    val groups = state.groups.orEmpty().associateBy { it.id }
    Resource(pln, { model.workspace.dashboard(pln) }) { data, refresh ->
        val totals = data.list("totals").sortedBy { it.str("currency") != "PLN" }
        val total = totals.find { it.str("currency") == selected } ?: totals.firstOrNull()
        val currency = total?.str("currency") ?: "PLN"
        val name = data.str("name").substringBefore(" ")
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = state.busy,
            onRefresh = {
                if (!state.busy) {
                    model.reload(); refresh()
                }
            },
        ) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = { navigate(Page.PROFILE) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            Text(
                                name.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                    Text(
                        "Cześć" + if (name.isBlank()) "!" else ", $name",
                        Modifier.weight(1f).padding(start = 12.dp),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    ToolbarAction(
                        R.drawable.ic_refresh,
                        "Odśwież",
                        {
                            model.reload()
                            refresh()
                        },
                        !state.busy,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Hero {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Twoje saldo",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Row(
                            Modifier.weight(1.3f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            totals
                                .sortedByDescending { it.str("currency") == "PLN" }
                                .forEach { row ->
                                    val code = row.str("currency")
                                    val active = currency == code
                                    Text(
                                        code,
                                        Modifier.clip(RoundedCornerShape(9.dp))
                                            .background(
                                                if (active) Color.White else Color.Transparent
                                            )
                                            .clickable { selected = code }
                                            .padding(horizontal = 11.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (active) Color(0xff003d32) else Color.White,
                                    )
                                }
                        }
                    }
                    Text(
                        cash(total?.money("net") ?: BigDecimal.ZERO, currency, true),
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = .28f))
                    Row {
                        listOf("incoming" to "↓  Otrzymasz", "outgoing" to "↑  Oddasz").forEach { (key, title) ->
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    cash(total?.money(key) ?: BigDecimal.ZERO, currency),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            }
                        }
                    }
                }
                Row(
                    Modifier.padding(top = 10.dp).height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DashboardAction(if (transfers) "Ukryj" else "Rozlicz", R.drawable.ic_settlement) {
                        transfers = !transfers
                    }
                    DashboardAction("Moje wydatki", R.drawable.ic_receipt_monochrome) {
                        model.account.openAccountPage(AccountPage.EXPENSES)
                    }
                    DashboardAction("Historia", R.drawable.ic_pending) { navigate(Page.HISTORY) }
                }
            }
            if (transfers) {
                item {
                    FilterChip(pln, { pln = !pln }, { Text("Przelicz saldo na PLN") })
                    if (pln)
                        Text(
                            "Szacunkowo  " +
                                    data.str("estimatedPln").ifBlank { "brak kursu" } +
                                    " PLN"
                        )
                    if (data.list("transfers").isEmpty()) Text("Brak przelewów")
                }
                items(data.list("transfers")) { row ->
                    groups[row.getLong("groupId")]?.let { group ->
                        val amount = row.money("amount")
                        TextButton({ model.settlement.openSettlementFromList(group) }) {
                            Text(
                                group.name +
                                        " · " +
                                        (if (amount.signum() < 0) "Oddasz " else "Otrzymasz od ") +
                                        row.str("name") +
                                        "  " +
                                        cash(amount.abs(), row.str("currency"))
                            )
                        }
                    }
                }
            }
                if (data.list("activity").isEmpty()) item {
                    Text(
                        if (groups.isEmpty()) "Utwórz pierwszą grupę i zaproś znajomych."
                        else "Zaproś znajomych do grupy, dodaj wydatek i sprawdź rozliczenia.",
                        Modifier.padding(vertical = 12.dp)
                    )
                }
            item { Section("Twoje grupy") { navigate(Page.GROUPS) } }
            val visible =
                data
                    .list("groups")
                    .filter { state.styles[it.getLong("id")]?.optBoolean("archived") != true }
                    .sortedByDescending {
                        state.styles[it.getLong("id")]?.optBoolean("pinned") == true
                    }
                    .take(2)
            if (visible.isEmpty())
                item { TextButton({ navigate(Page.GROUPS) }) { Text("Przejdź do grup") } }
            items(visible) { row ->
                groups[row.getLong("id")]?.let { group ->
                    GroupLine(
                        group,
                        state.styles[group.id],
                        row.list("balances"),
                        { model.group.openGroup(group) },
                    )
                }
            }
            item { Section("Ostatnie wydatki") { navigate(Page.HISTORY) } }
            items(data.list("activity")) { row ->
                groups[row.getLong("groupId")]?.let { group ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { model.expense.openRecent(group, row.getLong("id")) }
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExpenseSymbol(row.str("description"))
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(
                                row.str("description"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                group.name +
                                        " · " +
                                        row.str("time")
                                            .take(10)
                                            .split("-")
                                            .reversed()
                                            .joinToString("."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            cash(row.money("amount"), row.str("currency")),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    HorizontalDivider()
                }
            }
        }
    }
    }
}

@Composable
private fun Section(title: String, open: () -> Unit) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        TextButton(open) { Text("Wszystkie  ›", style = MaterialTheme.typography.titleSmall) }
    }
}

@Composable
private fun RowScope.DashboardAction(label: String, icon: Int, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.weight(1f).fillMaxHeight(),
        shape = RoundedCornerShape(13.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(22.dp).graphicsLayer {
                    if (icon == R.drawable.ic_receipt_monochrome) {
                        scaleX = 2f
                        scaleY = 2f
                    }
                },
            )
            Spacer(Modifier.height(5.dp))
            Text(
                label, style = MaterialTheme.typography.labelLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}
