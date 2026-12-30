package com.janis.komornikgpt.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.math.BigDecimal
import kotlinx.coroutines.*
import org.json.JSONObject

private val actions =
    mapOf(
        "GROUP_CREATED" to "Utworzono grupę",
        "GROUP_EDITED" to "Zmieniono grupę",
        "CREATED" to "Dodano",
        "EDITED" to "Zmieniono",
        "DELETED" to "Usunięto",
        "SETTLED" to "Rozliczono",
        "UNDONE" to "Cofnięto",
    )

@Composable
internal fun History(
    repo: WorkspaceRepository,
    group: Long,
    groups: Map<Long, Group>,
    model: HistoryViewModel,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val events = state.events
    var undo by remember(group) { mutableStateOf<Long?>(null) }
    DisposableEffect(group, repo) {
        model.load(repo, group)
        onDispose { model.clear() }
    }
    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    undo?.let { id ->
        AlertDialog(
            { undo = null },
            title = { Text("Cofnąć zmianę?") },
            confirmButton = {
                TextButton({
                    undo = null
                    model.load(repo, group, undo = id)
                }) {
                    Text("Cofnij")
                }
            },
            dismissButton = { TextButton({ undo = null }) { Text("Anuluj") } },
        )
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { TextButton({ model.load(repo, group) }) { Text("Odśwież") } }
        items(events) { event ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        groups[event.getLong("groupId")]?.name.orEmpty() +
                                " · " +
                                event.str("actor")
                    )
                    Text(
                        actions[event.str("kind")].orEmpty() +
                                " · " +
                                event.str("time").take(16).replace('T', ' ') +
                                " UTC"
                    )
                    listOf("before", "after").forEach { key ->
                        event.optJSONObject(key)?.let { row ->
                            Text(
                                (if (key == "before") "Przed  " else "Po  ") +
                                        row.str("title") +
                                        " " +
                                        row.str("amount") +
                                        " " +
                                        row.str("currency")
                            )
                            Text(
                                row.list("people").joinToString {
                                    it.str("name") + " " + it.str("share")
                                }
                            )
                        }
                    }
                    if (event.optBoolean("undoable"))
                        TextButton({ undo = event.getLong("id") }) { Text("Cofnij") }
                }
            }
        }
        item {
            if (!state.end && events.isNotEmpty())
                TextButton({ model.load(repo, group, older = true) }) { Text("Starsze zmiany") }
            else if (state.end) Text("Brak dalszych zmian")
        }
    }
}

@Composable
internal fun Analytics(repo: WorkspaceRepository, group: Long, user: Long?) {
    Resource(Unit, { repo.analytics() }) { data, refresh ->
        fun rows(key: String) =
            data.list(key).filter { group == 0L || it.getLong("groupId") == group }
        val entries = rows("entries")
        val movements = rows("movements")
        val currencies = (entries + movements).map { it.str("currency") }.distinct()
        var selected by rememberSaveable(group) { mutableStateOf("") }
        val currency = selected.takeIf { it in currencies } ?: currencies.firstOrNull().orEmpty()
        val all = entries.filter { it.str("currency") == currency }
        var period by rememberSaveable(group, currency) { mutableStateOf("") }
        val expenses = all.filter { it.str("date").startsWith(period) }
        val total = expenses.sumOf { it.money("amount") }
        val personal = expenses.sumOf { it.money("myShare") }
        val paid = expenses.filter { it.optLong("payerId") == user }.sumOf { it.money("amount") }
        val participants =
            expenses
                .flatMap {
                    it.optJSONArray("participants")
                        ?.let { ids -> List(ids.length()) { i -> ids.getLong(i) } }
                        .orEmpty()
                }
                .distinct()
                .size
        val dates =
            expenses.mapNotNull {
                it.str("date").takeIf(String::isNotBlank)?.let(java.time.LocalDate::parse)
            }
        val days =
            if (dates.isEmpty()) 0
            else (dates.max().toEpochDay() - dates.min().toEpochDay() + 1).toInt()
        fun average(n: Int) =
            if (n == 0) BigDecimal.ZERO
            else total.divide(n.toBigDecimal(), 2, java.math.RoundingMode.HALF_UP)

        val months =
            movements
                .filter { it.str("currency") == currency }
                .groupBy { it.str("month") }
                .mapValues { e -> e.value.sumOf { it.money("change") } }
                .toSortedMap(reverseOrder())
        var balance =
            all.filterNot { it.optBoolean("paid") }
                .sumOf {
                    (if (it.optLong("payerId") == user) it.money("amount") else BigDecimal.ZERO) -
                            it.money("myShare")
                }
        val history =
            months.map { (month, change) -> (month to balance).also { balance -= change } }

        fun category(row: JSONObject) =
            expenseCategories[row.str("category")] ?: row.str("category")
        val categories = expenses.groupBy(::category)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row {
                    ChoiceMenu("Waluta", currency, currencies.map { it to it }, true) {
                        selected = it
                    }
                    TextButton(refresh) { Text("Odśwież") }
                }
                val options = all.map { it.str("date").take(7) }.distinct().sortedDescending()
                ChoiceMenu(
                    "Okres",
                    period.ifEmpty { "Całość" },
                    listOf("" to "Całość") + options.map { it to it },
                    true,
                ) {
                    period = it
                }
                if (expenses.isEmpty()) Text("Brak wydatków")
                else {
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Mój udział")
                            Text(
                                cash(personal, currency),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Column {
                            Text("Łącznie")
                            Text(cash(total, currency), style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    Text("Zapłacono przeze mnie  " + cash(paid, currency))
                    Text(
                        "Na osobę  " +
                                cash(average(participants), currency) +
                                " · dziennie  " +
                                cash(average(days), currency),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (personal.signum() > 0)
                item {
                    CategoryRing(
                        categories
                            .map { it.key to it.value.sumOf { row -> row.money("myShare") } }
                            .filter { it.second.signum() > 0 }
                            .sortedByDescending { it.second },
                        currency,
                    )
                }
            if (all.isNotEmpty())
                item {
                    MonthBars(
                        all.groupBy { it.str("date").take(7) }
                            .map { it.key to it.value.sumOf { row -> row.money("myShare") } }
                            .sortedBy { it.first }
                            .takeLast(6),
                        currency,
                    )
                }
            chart(
                "Wszystkie wydatki",
                categories
                    .map { it.key to it.value.sumOf { row -> row.money("amount") } }
                    .sortedByDescending { it.second },
                currency,
                total,
            )
            chart(
                "Udział płatników",
                expenses
                    .groupBy { it.optLong("payerId") }
                    .values
                    .map { rows -> rows.first().str("payer") to rows.sumOf { it.money("amount") } }
                    .sortedByDescending { it.second },
                currency,
                total,
            )
            chart(
                "Największe wydatki",
                expenses
                    .sortedByDescending { it.money("amount") }
                    .take(5)
                    .map { it.str("title") to it.money("amount") },
                currency,
                total,
            )
            chart(
                "Moje najczęstsze kategorie",
                categories
                    .map {
                        it.key to
                                it.value
                                    .count { row -> row.money("myShare").signum() > 0 }
                                    .toBigDecimal()
                    }
                    .filter { it.second.signum() > 0 }
                    .sortedByDescending { it.second },
                "",
            )
            chart(
                "Moje koszty miesięczne",
                all.groupBy { it.str("date").take(7) }
                    .map { it.key to it.value.sumOf { row -> row.money("myShare") } }
                    .sortedByDescending { it.first },
                currency,
            )
            chart("Zmiana salda", months.toList(), currency)
            chart("Saldo na koniec miesiąca", history, currency)
        }
    }
}

private fun LazyListScope.chart(
    title: String,
    rows: List<Pair<String, BigDecimal>>,
    unit: String,
    scale: BigDecimal? = null,
) {
    if (rows.isEmpty()) return
    val max = scale ?: rows.maxOf { it.second.abs() }
    item { Text(title, style = MaterialTheme.typography.titleMedium) }
    items(rows) { (label, value) ->
        Text(label + "    " + if (unit.isBlank()) value.toString() else cash(value, unit))
        LinearProgressIndicator(
            progress = { if (max.signum() == 0) 0f else value.abs().toFloat() / max.toFloat() },
            color =
                if (value.signum() < 0) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
