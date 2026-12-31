package com.janis.komornikgpt.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import kotlinx.coroutines.*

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
    fun apply(rows: List<Expense>): List<Expense> {
        val result =
            rows.filter { row ->
                val day = row.date.toLocalDate().toString()
                normalized(row.description).contains(normalized(query)) &&
                        (person.isBlank() ||
                                person == row.payer ||
                                row.splits.any { it.name == person && it.amount.signum() > 0 }) &&
                        (category.isBlank() || row.category == category) &&
                        (currency.isBlank() || row.currency == currency) &&
                        day >= from &&
                        (until.isBlank() || day <= until)
            }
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

@Composable
internal fun ExpenseFilters(
    rows: List<Expense>,
    value: Filters,
    change: (Filters) -> Unit,
    mine: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    fun date(current: String, select: (String) -> Unit) {
        val day = if (current.isEmpty()) LocalDate.now() else LocalDate.parse(current)
        android.app
            .DatePickerDialog(
                context,
                { _, y, m, d -> select(LocalDate.of(y, m + 1, d).toString()) },
                day.year,
                day.monthValue - 1,
                day.dayOfMonth,
            )
            .show()
    }
    Column {
        OutlinedTextField(
            value.query,
            { change(value.copy(query = it)) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Szukaj wydatku") },
            singleLine = true,
        )
        Row {
            TextButton({ open = !open }) { Text(if (open) "Zwiń" else "Filtry i sortowanie") }
            TextButton({ change(Filters(by = if (mine) "Grupa" else MIESIAC)) }) {
                Text("Wyczyść")
            }
        }
        if (open) {
            val people =
                rows.flatMap { listOf(it.payer) + it.splits.map { split -> split.name } }.distinct()
            ChoiceMenu(
                "Osoba",
                value.person,
                listOf("" to "Wszyscy") + people.map { it to it },
                true,
            ) {
                change(value.copy(person = it))
            }
            ChoiceMenu(
                "Kategoria",
                expenseCategories[value.category].orEmpty(),
                listOf("" to "Wszystkie") +
                        rows.map { it.category }.distinct().map { it to (expenseCategories[it] ?: it) },
                true,
                optionIcon = { CategoryIcon(it) },
            ) {
                change(value.copy(category = it))
            }
            ChoiceMenu(
                "Waluta",
                value.currency,
                listOf("" to "Wszystkie") + rows.map { it.currency }.distinct().map { it to it },
                true,
            ) {
                change(value.copy(currency = it))
            }
            Row {
                TextButton({ date(value.from) { change(value.copy(from = it)) } }) {
                    Text("Od " + value.from)
                }
                TextButton({ date(value.until) { change(value.copy(until = it)) } }) {
                    Text("Do " + value.until)
                }
            }
            ChoiceMenu(
                "Sortowanie",
                value.order,
                listOf("Najnowsze", "Najstarsze", "Kwota ↑", "Kwota ↓").map { it to it },
                true,
            ) {
                change(value.copy(order = it))
            }
            val modes =
                listOf(MIESIAC, "Dzień", "Kategoria", "Bez grupowania") +
                        if (mine) listOf("Grupa") else emptyList()
            ChoiceMenu("Grupowanie", value.by, modes.map { it to it }, true) {
                change(value.copy(by = it))
            }
        }
    }
}
