package com.janis.komornikgpt.android

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.collections.isNotEmpty
import kotlin.text.isNotEmpty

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
        items(events, key = { it.getLong("id") }) { event ->
            HistoryEvent(event, groups[event.getLong("groupId")]?.name.orEmpty()) {
                undo = event.getLong("id")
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
internal fun HistoryEvent(event: JSONObject, groupName: String, onUndo: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val before = event.optJSONObject("before")
    val after = event.optJSONObject("after")
    val title = after?.str("title").orEmpty().ifBlank { before?.str("title").orEmpty() }
    val action = actions[event.str("kind")].orEmpty()
    val hasDetails = before != null || after != null
    var expanded by rememberSaveable(event.optLong("id")) { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f)
                    .clickable(
                        enabled = hasDetails,
                        role = Role.Button,
                        onClickLabel = if (expanded) "Zwiń szczegóły" else "Rozwiń szczegóły",
                    ) { expanded = !expanded }
                    .semantics { stateDescription = if (expanded) "Rozwinięte" else "Zwinięte" }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (hasDetails) {
                    Icon(
                        painterResource(R.drawable.tabler_chevron_down), null,
                        Modifier.size(20.dp).rotate(if (expanded) 180f else 0f), tint = colors.primary
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        listOf(groupName, event.str("actor")).filter { it.isNotBlank() }.joinToString(" · "),
                        style = type.bodySmall, color = colors.onSurfaceVariant
                    )
                    Text(
                        if (title.isBlank() || title == groupName) action else "$action — $title",
                        style = type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        event.str("time").take(16).replace('T', ' ') + " UTC",
                        style = type.bodySmall, color = colors.onSurfaceVariant
                    )
                }
            }
            if (event.optBoolean("undoable")) TextButton(onClick = onUndo) { Text("Cofnij") }
        }
        AnimatedVisibility(visible = expanded && hasDetails) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                if (before != null && after != null && maxWidth >= 640.dp * LocalDensity.current.fontScale) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HistorySnapshot("Przed zmianą", before, Modifier.weight(1f))
                        HistorySnapshot("Po zmianie", after, Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        before?.let { HistorySnapshot("Przed zmianą", it) }
                        after?.let { HistorySnapshot("Po zmianie", it) }
                    }
                }
            }
        }
    }
}

private val historyDate = DateTimeFormatter.ofPattern("dd.MM.yyyy")

@Composable
private fun HistorySnapshot(label: String, row: JSONObject, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val currency = row.str("currency")
    val expense = !row.isNull("amount")
    val people = row.list("people")
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = colors.surface) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = type.labelMedium, color = colors.primary)
                val status = when {
                    !expense -> if (row.optBoolean("visible")) "Grupa publiczna" else "Grupa prywatna"
                    row.optBoolean("paid") -> "Rozliczono"
                    else -> "Nierozliczone"
                }
                Text(status, style = type.bodySmall, color = colors.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(row.str("title"), Modifier.weight(1f), style = type.titleMedium)
                if (expense) Text(
                    cash(row.money("amount"), currency), Modifier.weight(1f),
                    style = type.titleMedium, textAlign = TextAlign.End
                )
            }
            if (expense) {
                val category = row.str("category")
                val date = row.str("date").take(10)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HistoryDetail(R.drawable.tabler_users, "Płatnik: " + row.str("payer"))
                    if (date.isNotEmpty()) HistoryDetail(
                        R.drawable.tabler_calendar,
                        runCatching { LocalDate.parse(date).format(historyDate) }.getOrDefault(date)
                    )
                    HistoryDetail(
                        categoryIcons[category] ?: R.drawable.tabler_category,
                        expenseCategories[category]?.substringAfter(" · ") ?: "Ogólne"
                    )
                }
            } else {
                row.str("description").takeIf { it.isNotBlank() }?.let { Text(it, style = type.bodyMedium) }
                val currencies = row.optJSONArray("currencies")
                Text("Waluta domyślna: $currency", style = type.bodySmall)
                if (currencies != null) Text(
                    "Dostępne waluty: " +
                            List(currencies.length()) { currencies.getString(it) }.joinToString(),
                    style = type.bodySmall
                )
            }
            if (people.isNotEmpty()) {
                HorizontalDivider(color = colors.outlineVariant)
                Text(if (expense) "Podział wydatku" else "Członkowie", style = type.labelMedium, color = colors.primary)
                if (expense) {
                    people.forEach { person ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(person.str("name"), Modifier.weight(1f), style = type.bodyMedium)
                            if (!person.isNull("share")) Text(
                                cash(person.money("share"), currency),
                                Modifier.weight(1f), style = type.titleSmall, textAlign = TextAlign.End
                            )
                        }
                    }
                } else {
                    Text(people.joinToString { it.str("name") }, style = type.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun HistoryDetail(icon: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(painterResource(icon), null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceMenu("Waluta", currency, currencies.map { it to it }, true) {
                        selected = it
                    }

                val options = all.map { it.str("date").take(7) }.distinct().sortedDescending()
                ChoiceMenu(
                    "Okres",
                    monthLabel(period).ifEmpty { "Całość" },
                    listOf("" to "Całość") + options.map { it to monthLabel(it) },
                    true,
                ) {
                    period = it
                }
                    ToolbarAction(R.drawable.ic_refresh, "Odśwież", refresh, true)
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
                    val difference = paid - personal
                    Text(
                        when (difference.signum()) {
                            1 -> "Zapłacono o ${cash(difference, currency)} więcej niż Twój udział."
                            -1 -> "Zapłacono o ${cash(difference.abs(), currency)} mniej niż Twój udział."
                            else -> "Zapłacono dokładnie tyle, ile wynosi Twój udział."
                        }, style = MaterialTheme.typography.bodyMedium
                    )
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
