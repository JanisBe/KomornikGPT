package com.janis.komornikgpt.android

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeParseException

internal data class ExpenseDraft(
    val description: String,
    val amount: BigDecimal,
    val currency: String,
    val date: LocalDateTime,
    val payerId: Long,
    val category: String,
    val splits: Map<Long, BigDecimal>,
)

@Composable
internal fun ExpenseForm(
    group: Group,
    expense: Expense?,
    state: ScreenState,
    onBack: () -> Unit,
    onSave: (ExpenseDraft) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
) {
    val previousMembers = expense?.splits.orEmpty().map { Member(it.userId, it.name, "", "") }
    val previousPayer = expense?.let { Member(it.payerId, it.payer, "", "") }
    val members = (group.members + previousMembers + listOfNotNull(previousPayer)).distinctBy { it.id }
    val currencyOptions = (group.currencies + listOfNotNull(group.currency, expense?.currency))
        .filter { it.isNotBlank() }.distinct()
    var description by rememberSaveable { mutableStateOf(expense?.description.orEmpty()) }
    var amountText by rememberSaveable { mutableStateOf(expense?.amount?.toPlainString().orEmpty()) }
    var dateText by rememberSaveable { mutableStateOf((expense?.date?.toLocalDate() ?: LocalDate.now()).toString()) }
    var currency by rememberSaveable {
        mutableStateOf(
            expense?.currency ?: group.currency.ifBlank { currencyOptions.firstOrNull().orEmpty() })
    }
    var payerId by rememberSaveable { mutableStateOf(expense?.payerId ?: members.firstOrNull()?.id) }
    var category by rememberSaveable { mutableStateOf(expense?.category.orEmpty().ifBlank { "NO_CATEGORY_GENERAL" }) }
    var splitAmounts by rememberSaveable {
        val savedAmounts = expense?.splits.orEmpty().associate { it.userId to it.amount }
        mutableStateOf(ArrayList(members.map { savedAmounts[it.id]?.toPlainString() ?: "0" }))
    }
    var splitMember by rememberSaveable { mutableStateOf(members.firstOrNull()?.id) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val amount = amountText.money()
    val shares = splitAmounts.map { if (it.isBlank()) BigDecimal.ZERO else it.money() }
    val sum = shares.filterNotNull().fold(BigDecimal.ZERO, BigDecimal::add)
    val date = try {
        LocalDate.parse(dateText)
    } catch (_: DateTimeParseException) {
        null
    }
    val selectedPayer = members.firstOrNull { it.id == payerId }
    val valid = description.isNotBlank() && currency.isNotBlank() && date != null &&
            selectedPayer != null && amount != null && amount.signum() > 0 &&
            shares.none { it == null } && sum.compareTo(amount) == 0

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack, enabled = !state.busy) { Text("Wróć do grupy") }
        Text(if (expense == null) "Nowy wydatek" else "Edytuj wydatek", style = MaterialTheme.typography.headlineMedium)
        RequestStatus(state)
        OutlinedTextField(
            description,
            { description = it },
            Modifier.fillMaxWidth(),
            label = { Text("Opis") },
            enabled = !state.busy
        )
        OutlinedTextField(
            amountText, { amountText = it }, Modifier.fillMaxWidth(),
            label = { Text("Kwota") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            isError = amountText.isNotBlank() && (amount == null || amount.signum() <= 0), enabled = !state.busy,
        )
        OutlinedTextField(
            dateText, { dateText = it }, Modifier.fillMaxWidth(),
            label = { Text("Data (RRRR-MM-DD)") }, isError = date == null, enabled = !state.busy,
        )
        ChoiceMenu("Waluta", currency, currencyOptions.map { it to it }, !state.busy) { currency = it }
        ChoiceMenu("Płatnik", selectedPayer?.name.orEmpty(), members.map { it.id to it.name }, !state.busy) {
            payerId = it
        }
        ChoiceMenu(
            "Kategoria",
            expenseCategories[category] ?: category,
            expenseCategories.toList(),
            !state.busy
        ) { category = it }
        Text("Podział wydatku", style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = {
            if (amount != null) splitAmounts =
                ArrayList(distribute(amount, members.size).map(BigDecimal::toPlainString))
        }, enabled = !state.busy && members.isNotEmpty() && amount != null) { Text("Podziel po równo") }
        ChoiceMenu(
            "Osoba do podziału", members.firstOrNull { it.id == splitMember }?.name.orEmpty(),
            members.map { it.id to it.name }, !state.busy,
        ) { splitMember = it }
        TextButton(onClick = {
            splitAmounts = ArrayList(members.map { if (it.id == splitMember) amount?.toPlainString() ?: "0" else "0" })
        }, enabled = !state.busy && amount != null && splitMember != null) { Text("Przypisz całość tej osobie") }
        val selectedIndex = members.indexOfFirst { it.id == splitMember }
        val selectedShare = shares.getOrNull(selectedIndex)
        TextButton(
            onClick = {
                if (amount != null && selectedShare != null) {
                    val remaining = distribute(amount.subtract(selectedShare), members.size - 1).iterator()
                    splitAmounts = ArrayList(members.indices.map { index ->
                        if (index == selectedIndex) selectedShare.toPlainString() else remaining.next().toPlainString()
                    })
                }
            }, enabled = !state.busy && members.size > 1 && amount != null &&
                    selectedShare != null && selectedShare <= amount
        ) { Text("Zachowaj jej udział i rozdziel resztę") }
        members.forEachIndexed { index, member ->
            OutlinedTextField(
                splitAmounts[index],
                { value ->
                    splitAmounts = ArrayList(splitAmounts).apply { set(index, value) }
                },
                Modifier.fillMaxWidth(), label = { Text(member.name) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = shares[index] == null, enabled = !state.busy,
            )
        }
        Text("Suma udziałów: ${sum.toPlainString().replace('.', ',')} $currency")
        if (amount != null && sum.compareTo(amount) != 0) Text("Suma udziałów musi odpowiadać kwocie wydatku.")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(enabled = valid && !state.busy, onClick = {
                if (amount != null && date != null && selectedPayer != null) {
                    val time = expense?.date?.toLocalTime() ?: LocalTime.now().withNano(0)
                    onSave(
                        ExpenseDraft(
                            description.trim(), amount, currency, date.atTime(time),
                            selectedPayer.id, category, members.map { it.id }.zip(shares.filterNotNull()).toMap()
                        )
                    )
                }
            }) { Text("Zapisz") }
            if (expense != null) {
                OutlinedButton(onClick = { confirmDelete = true }, enabled = !state.busy) { Text("Usuń") }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Usunąć wydatek?") },
            text = { Text(expense?.description.orEmpty()) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Usuń") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") } },
        )
    }
}

@Composable
internal fun <T> ChoiceMenu(
    label: String,
    selection: String,
    options: List<Pair<T, String>>,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled && options.isNotEmpty()) {
            Text(if (selection.isBlank()) label else "$label: $selection")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { expanded = false; onSelect(value) })
            }
        }
    }
}

private fun String.money(): BigDecimal? =
    trim().replace(',', '.').takeIf { it.matches(Regex("[0-9]{1,17}(\\.[0-9]{0,2})?")) }?.toBigDecimalOrNull()

internal fun distribute(total: BigDecimal, count: Int): List<BigDecimal> {
    val divisor = BigDecimal.valueOf(count.toLong())
    val even = total.divide(divisor, 2, RoundingMode.HALF_UP)
    val first = total.subtract(even.multiply(BigDecimal.valueOf(count - 1L)))
    if (first.signum() >= 0) return List(count) { if (it == 0) first else even }

    val floor = total.divide(divisor, 2, RoundingMode.DOWN)
    val cents = total.subtract(floor.multiply(divisor)).movePointRight(2).intValueExact()
    return List(count) { if (it < cents) floor.add(BigDecimal("0.01")) else floor }
}
