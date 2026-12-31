package com.janis.komornikgpt.android

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val MIESIAC = "Miesiąc"

internal data class Filters(
    val query: String = "",
    val person: String = "",
    val category: String = "",
    val currency: String = "",
    val from: String = "",
    val until: String = "",
    val order: String = "Najnowsze",
    val by: String = MIESIAC,
) : java.io.Serializable {
    val invalidDates get() = until.isNotBlank() && from > until

    fun activeCount(defaults: Filters) =
        listOf(person, category, currency, from, until).count { it.isNotBlank() } +
                (if (order != defaults.order) 1 else 0) + (if (by != defaults.by) 1 else 0)

    fun matching(rows: List<Expense>): List<Expense> {
        val search = normalized(query)
        return rows.filter { row ->
            val day = row.date.toLocalDate().toString()
            normalized(row.description).contains(search) &&
                    (person.isBlank() ||
                            person == row.payer ||
                            row.splits.any { it.name == person && it.amount.signum() > 0 }) &&
                    (category.isBlank() || row.category == category) &&
                    (currency.isBlank() || row.currency == currency) &&
                    day >= from &&
                    (until.isBlank() || day <= until)
        }
    }

    fun apply(rows: List<Expense>): List<Expense> {
        val result = matching(rows)
        return when (order) {
            "Najstarsze" -> result.sortedBy { it.date }
            "Kwota ↑" -> result.sortedBy { it.amount }
            "Kwota ↓" -> result.sortedByDescending { it.amount }
            else -> result.sortedByDescending { it.date }
        }
    }

    fun sections(rows: List<Expense>) =
        apply(rows).groupBy {
            when (by) {
                MIESIAC -> it.date.toString().take(7)
                "Dzień" -> it.date.toString().take(10)
                "Kategoria" -> expenseCategories[it.category] ?: it.category
                else -> ""
            }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpenseFilters(
    rows: List<Expense>,
    value: Filters,
    change: (Filters) -> Unit,
    mine: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val defaults = Filters(by = if (mine) "Grupa" else MIESIAC)
    val active = value.activeCount(defaults)
    val focus = LocalFocusManager.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        OutlinedTextField(
            value.query,
            { change(value.copy(query = it)) },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text("Szukaj wydatku", maxLines = 1) },
            leadingIcon = { Icon(painterResource(R.drawable.tabler_search), null) },
            trailingIcon = if (value.query.isEmpty()) null else {
                {
                    IconButton({ change(value.copy(query = "")) }) {
                        Icon(painterResource(R.drawable.ic_close), "Wyczyść wyszukiwanie")
                    }
                }
            },
            singleLine = true,
        )
        BadgedBox(badge = { if (active > 0) Badge { Text(active.toString()) } }) {
            FilledTonalIconButton(
                onClick = { focus.clearFocus(); open = true },
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(painterResource(R.drawable.tabler_adjustments_horizontal), "Filtry i sortowanie")
            }
        }
    }
    if (!open) return
    var draft by rememberSaveable { mutableStateOf(value) }
    val count = remember(rows, draft) { draft.matching(rows).size }
    ModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filtry i sortowanie", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton({ open = false }) { Icon(painterResource(R.drawable.ic_close), "Zamknij") }
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val people = remember(rows) {
                    rows.flatMap { listOf(it.payer) + it.splits.map { part -> part.name } }.distinct().sorted()
                }
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column {
                        FilterChoice(
                            "Osoba", R.drawable.tabler_users, draft.person,
                            listOf("" to "Wszyscy") + people.map { it to it }) { draft = draft.copy(person = it) }
                        FilterDivider()
                        FilterChoice(
                            "Kategoria", categoryIcons[draft.category] ?: R.drawable.tabler_category,
                            draft.category, listOf("" to "Wszystkie") + rows.map { it.category }.distinct()
                                .map { it to (expenseCategories[it] ?: it) }, categories = true
                        ) {
                            draft = draft.copy(category = it)
                        }
                        FilterDivider()
                        FilterChoice(
                            "Waluta", R.drawable.tabler_coins, draft.currency,
                            listOf("" to "Wszystkie") + rows.map { it.currency }.distinct().map { it to it }) {
                            draft = draft.copy(currency = it)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField("Od", draft.from) { draft = draft.copy(from = it) }
                    DateField("Do", draft.until) { draft = draft.copy(until = it) }
                }
                if (draft.invalidDates) Text(
                    "Data końcowa musi być równa lub późniejsza niż początkowa.",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
                )
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column {
                        FilterChoice(
                            "Sortowanie", R.drawable.tabler_sort_descending, draft.order,
                            listOf("Najnowsze", "Najstarsze", "Kwota ↑", "Kwota ↓").map { it to it }) {
                            draft = draft.copy(order = it)
                        }
                        FilterDivider()
                        val modes = listOf(MIESIAC, "Dzień", "Kategoria", "Bez grupowania") +
                                if (mine) listOf("Grupa") else emptyList()
                        FilterChoice(
                            "Grupowanie", R.drawable.tabler_layout_list, draft.by,
                            modes.map { it to it }) { draft = draft.copy(by = it) }
                    }
                }
            }
            Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                TextButton({ draft = defaults }, enabled = draft != defaults) { Text("Wyczyść") }
                Button(
                    onClick = { change(draft); open = false },
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                    enabled = !draft.invalidDates,
                ) { Text("Pokaż wyniki ($count)") }
            }
        }
    }
}

@Composable
private fun FilterDivider() {
    HorizontalDivider(Modifier.padding(start = 50.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun FilterChoice(
    label: String,
    icon: Int,
    selected: String,
    options: List<Pair<String, String>>,
    categories: Boolean = false,
    select: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(onClick = { expanded = true }, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                Icon(painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(
                    options.find { it.first == selected }?.second ?: selected,
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Icon(painterResource(R.drawable.tabler_chevron_down), null, Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { (key, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    leadingIcon = if (categories) {
                        { CategoryIcon(key) }
                    } else null,
                    trailingIcon = if (selected == key) {
                        { Icon(painterResource(R.drawable.ic_check), "Wybrano") }
                    } else null,
                    onClick = { select(key); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun RowScope.DateField(label: String, date: String, select: (String) -> Unit) {
    val context = LocalContext.current
    val day = date.takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it) }
    Surface(
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = {
            val initial = day ?: LocalDate.now()
            DatePickerDialog(
                context, { _, y, m, d -> select(LocalDate.of(y, m + 1, d).toString()) },
                initial.year, initial.monthValue - 1, initial.dayOfMonth
            ).show()
        },
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    day?.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) ?: "Dowolna data",
                    style = MaterialTheme.typography.titleSmall
                )
            }
            if (day == null)
                Icon(
                    painterResource(R.drawable.tabler_calendar), null, Modifier.padding(end = 10.dp).size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            else IconButton({ select("") }) { Icon(painterResource(R.drawable.ic_close), "Usuń datę: $label") }
        }
    }
}
