package com.janis.komornikgpt.android

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.*

internal data class ExpenseDraft(
    val description: String,
    val amount: BigDecimal,
    val currency: String,
    val date: LocalDateTime,
    val payerId: Long,
    val category: String,
    val splits: Map<Long, BigDecimal>,
    val note: NoteInput? = null,
)

@Composable
internal fun ExpenseForm(
    group: Group,
    expense: Expense?,
    state: ScreenState,
    onBack: () -> Unit,
    onSave: (ExpenseDraft, Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
) {
    val previousMembers = expense?.splits.orEmpty().map { Member(it.userId, it.name, "", "") }
    val previousPayer = expense?.let { Member(it.payerId, it.payer, "", "") }
    val members =
        (group.members + previousMembers + listOfNotNull(previousPayer)).distinctBy { it.id }
    val currencyOptions =
        (group.currencies + listOfNotNull(group.currency, expense?.currency))
            .filter { it.isNotBlank() }
            .distinct()
    var description by rememberSaveable { mutableStateOf(expense?.description.orEmpty()) }
    var amountText by rememberSaveable {
        mutableStateOf(expense?.amount?.toPlainString().orEmpty())
    }
    var dateEpochDay by rememberSaveable {
        mutableStateOf((expense?.date?.toLocalDate() ?: LocalDate.now()).toEpochDay())
    }
    var currency by rememberSaveable {
        mutableStateOf(
            expense?.currency ?: group.currency.ifBlank { currencyOptions.firstOrNull().orEmpty() }
        )
    }
    var payerId by rememberSaveable {
        mutableStateOf(expense?.payerId ?: members.firstOrNull()?.id)
    }
    var category by rememberSaveable {
        mutableStateOf(expense?.category.orEmpty().ifBlank { "NO_CATEGORY_GENERAL" })
    }
    var splitAmounts by rememberSaveable {
        val savedAmounts = expense?.splits.orEmpty().associate { it.userId to it.amount }
        mutableStateOf<List<String>>(
            ArrayList(members.map { savedAmounts[it.id]?.toPlainString() ?: "0" })
        )
    }
    var splitMember by rememberSaveable { mutableStateOf(members.firstOrNull()?.id) }
    var showSplitOptions by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val repo = LocalWorkspace.current
    val prefs = context.getSharedPreferences("komornik_preferences", 0)
    var copy by rememberSaveable { mutableStateOf(false) }
    val editing = expense != null && !copy
    val draftKey = "draft-${state.userId}-${group.id}-${if (editing) expense.id else null}"
    var draft by rememberSaveable(draftKey) { mutableStateOf(prefs.getString(draftKey, null)) }
    var quick by rememberSaveable { mutableStateOf(state.quickEntry) }
    var manual by rememberSaveable { mutableStateOf(expense != null) }
    var note by remember(editing) { mutableStateOf(NoteInput("")) }
    var pending by remember { mutableStateOf<ExpenseDraft?>(null) }
    val amount = amountText.expenseAmount()?.takeIf { it.signum() > 0 }
    val shares = splitAmounts.map { if (it.isBlank()) BigDecimal.ZERO else it.money() }
    val sum = shares.filterNotNull().fold(BigDecimal.ZERO, BigDecimal::add)
    val date = LocalDate.ofEpochDay(dateEpochDay)
    val selectedPayer = members.firstOrNull { it.id == payerId }
    val valid =
        description.isNotBlank() &&
                currency.isNotBlank() &&
                selectedPayer != null &&
                amount != null &&
                shares.none { it == null } &&
                sum.compareTo(amount) == 0
    val run = rememberOperation()
    val canSave =
        valid &&
                !state.busy &&
                quick.isBlank() &&
                (!editing || (note.body.isBlank() && note.attachment == null))
    pending?.let { candidate ->
        AlertDialog(
            { pending = null },
            title = { Text("Podobny wydatek już istnieje") },
            confirmButton = {
                TextButton({
                    pending = null
                    onSave(candidate, copy)
                }) {
                    Text("Zapisz mimo to")
                }
            },
            dismissButton = { TextButton({ pending = null }) { Text("Anuluj") } },
        )
    }
    val save = {
        if (canSave) {
            val time = expense?.date?.toLocalTime() ?: LocalTime.now().withNano(0)
            val candidate =
                ExpenseDraft(
                    description.trim(),
                    amount,
                    currency,
                    date.atTime(time),
                    selectedPayer.id,
                    category,
                    members.map { it.id }.zip(shares.filterNotNull()).toMap(),
                    note.takeIf { !editing && (it.body.isNotBlank() || it.attachment != null) },
                )
            if (editing) onSave(candidate, false)
            else
                run {
                    if (repo.similar(group.id, candidate)) pending = candidate
                    else onSave(candidate, copy)
                }
        }
    }

    val flat =
        OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = Color.Transparent,
        )
    val amountFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(group.id) {
        prefs.edit { putLong("recentGroup-${state.userId}", group.id) }
    }
    var tools by rememberSaveable { mutableStateOf(quick.isNotBlank()) }
    var split by rememberSaveable { mutableStateOf(false) }
    var notes by rememberSaveable { mutableStateOf(false) }
    Column(modifier.padding(horizontal = 18.dp)) {
        ScreenToolbar(
            if (!editing) "Nowy wydatek" else "Edytuj wydatek",
            onBack = onBack,
            backEnabled = !state.busy,
        ) {
            ToolbarAction(
                R.drawable.ic_more_vertical,
                "Szybki wpis, szkice i opcje",
                { tools = !tools },
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RequestStatus(state)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(group.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton({ tools = !tools }) {
                    Text(if (tools) "Zwiń" else if (draft != null) "Szkic" else "Szybki wpis")
                }
            }
            if (tools || quick.isNotBlank()) {
                if (editing)
                    TextButton(
                        {
                            copy = true
                            dateEpochDay = LocalDate.now().toEpochDay()
                        },
                        enabled = note.body.isBlank() && note.attachment == null,
                    ) {
                        Text("Duplikuj wydatek")
                    }
                if (copy) Text("Nowy wydatek · kopia")
                if (!editing) {
                    OutlinedTextField(
                        quick,
                        { quick = it },
                        label = { Text("Szybki wpis · Pizza 45 zł wczoraj") },
                        supportingText = { Text("Wydatek trafi do grupy „${group.name}”.") },
                    )
                    if (quick.isNotBlank()) {
                        val parsed =
                            parseGroupEntry(quick, group, state.userId ?: -1, LocalDate.now())
                        TextButton(
                            {
                                parsed?.let { split ->
                                    val it = split.entry
                                    payerId = split.payer
                                    description = it.name
                                    amountText = it.amount.toPlainString()
                                    currency = it.currency
                                    dateEpochDay =
                                        LocalDate.now().minusDays(it.daysAgo).toEpochDay()
                                    val parts = distribute(it.amount, split.people.size).iterator()
                                    splitAmounts =
                                        ArrayList(
                                            members.map { person ->
                                                if (person.id in split.people)
                                                    parts.next().toPlainString()
                                                else "0"
                                            }
                                        )
                                    quick = ""
                                    tools = false
                                    manual = false
                                }
                            },
                            enabled = parsed != null,
                        ) {
                            Text(
                                if (parsed == null) "Sprawdź nazwę, kwotę i walutę"
                                else "Uzupełnij formularz"
                            )
                        }
                    }
                }
                Row {
                    TextButton({
                        val saved =
                            org.json
                                .JSONObject()
                                .put("name", description)
                                .put("amount", amountText)
                                .put("currency", currency)
                                .put("date", dateEpochDay)
                                .put("category", category)
                                .put("payer", payerId)
                                .put("body", note.body)
                                .put("quick", quick)
                        members.forEachIndexed { index, member ->
                            saved.put("user-" + member.id, splitAmounts[index])
                        }
                        draft = saved.toString()
                        prefs.edit { putString(draftKey, draft) }
                    }) {
                        Text("Szkic bez pliku")
                    }
                    draft?.let { raw ->
                        TextButton({
                            val saved = org.json.JSONObject(raw)
                            description = saved.str("name")
                            amountText = saved.str("amount")
                            currency =
                                saved.str("currency").takeIf { it in currencyOptions }
                                    ?: group.currency
                            dateEpochDay = saved.getLong("date")
                            category = saved.str("category")
                            manual = true
                            payerId = saved.optLong("payer")
                            splitAmounts = ArrayList(members.map { saved.str("user-" + it.id) })
                            quick = saved.str("quick")
                            note = NoteInput(saved.str("body"))
                        }) {
                            Text("Wznów")
                        }
                        TextButton({
                            draft = null
                            prefs.edit { remove(draftKey) }
                        }) {
                            Text("Odrzuć")
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            if (!editing && quick.isBlank() && amountText.isBlank() && draft == null)
                                amountFocus.requestFocus()
                        }
                        OutlinedTextField(
                            amountText,
                            { value ->
                                val filtered = value.filter { it in '0'..'9' || it in ".,+-" }
                                if (filtered == amountText) return@OutlinedTextField
                                amountText = filtered
                                val enteredAmount = filtered.expenseAmount()
                                if (filtered.isEmpty()) {
                                    splitAmounts = ArrayList(List(members.size) { "0" })
                                } else if (
                                    enteredAmount != null &&
                                    enteredAmount.signum() >= 0 &&
                                    members.isNotEmpty()
                                ) {
                                    splitAmounts =
                                        ArrayList(
                                            distribute(enteredAmount, members.size)
                                                .map(BigDecimal::toPlainString)
                                        )
                                }
                            },
                            Modifier.weight(2.2f).focusRequester(amountFocus),
                            colors = flat,
                            textStyle =
                                MaterialTheme.typography.headlineLarge.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            label = if (amountText.isEmpty()) null else ({ Text("Kwota") }),
                            placeholder = {
                                Text(
                                    "0,00",
                                    Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.headlineLarge,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                )
                            },
                            isError = amountText.isNotEmpty() && amount == null,
                            enabled = !state.busy,
                            singleLine = true,
                        )
                        ExpenseSelector(
                            "Waluta",
                            currency,
                            currencyOptions.map { it to it },
                            !state.busy,
                            Modifier.weight(1f),
                        ) {
                            currency = it
                        }
                    }

                    androidx.compose.material3.HorizontalDivider()
                    OutlinedTextField(
                        description,
                        { description = it },
                        Modifier.fillMaxWidth(),
                        colors = flat,
                        textStyle = MaterialTheme.typography.titleLarge,
                        placeholder = { Text("Nazwa wydatku") },
                        leadingIcon = { ExpenseSymbol(description, category) },
                        enabled = !state.busy,
                        singleLine = true,
                    )
                    Suggestions(
                        description,
                        !manual,
                        {
                            category = it
                            manual = true
                        },
                    ) {
                        category = it ?: "NO_CATEGORY_GENERAL"
                    }
                    if (tools)
                        prefs
                            .getString("recent-${state.userId}", "")
                            .orEmpty()
                            .split(",")
                            .filter { it in expenseCategories }
                            .forEach { recent ->
                                TextButton({
                                    category = recent
                                    manual = true
                                }) {
                                    CategoryIcon(recent, Modifier.padding(end = 8.dp))
                                    Text("Ostatnio · " + expenseCategories[recent])
                                }
                            }
                    androidx.compose.material3.HorizontalDivider()
                    ExpenseSelector(
                        "Kategoria",
                        if (category == "NO_CATEGORY_GENERAL") "Ogólne" else expenseCategories[category] ?: category,
                        expenseCategories.toList(),
                        !state.busy,
                        categoryCode = category,
                    ) {
                        category = it
                        manual = true
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExpenseSelector(
                            "Płatnik",
                            if (selectedPayer?.id == state.userId) "Ty"
                            else selectedPayer?.name.orEmpty(),
                            members.map { it.id to it.name },
                            !state.busy,
                            Modifier.weight(1.4f),
                        ) {
                            payerId = it
                        }
                        OutlinedButton(
                            onClick = {
                                DatePickerDialog(
                                    context,
                                    { _, year, month, day ->
                                        dateEpochDay =
                                            LocalDate.of(year, month + 1, day).toEpochDay()
                                    },
                                    date.year,
                                    date.monthValue - 1,
                                    date.dayOfMonth,
                                )
                                    .show()
                            },
                            enabled = !state.busy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_calendar),
                                "Data wydatku",
                                Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (date == LocalDate.now()) "Dzisiaj"
                                else expenseDateFormat.format(date),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                People(members)
                Spacer(Modifier.weight(1f))
                TextButton({ split = !split }) {
                    val even =
                        amount != null &&
                                members.isNotEmpty() &&
                                distribute(amount, members.size).zip(shares).all { (a, b) ->
                                    b != null && a.compareTo(b) == 0
                                }
                    Text(
                        when {
                            split -> "Zwiń podział"
                            even && shares.distinct().size == 1 ->
                                "Po " + cash(shares.first() ?: BigDecimal.ZERO, currency) + "  ›"

                            even -> "Od " + cash(
                                shares.filterNotNull().minOrNull() ?: BigDecimal.ZERO,
                                currency
                            ) + " / os."
                            else -> "Podział wydatku  ›"
                        }
                    )
                }
            }
            if (split || amount != null && sum.compareTo(amount) != 0) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (amount != null)
                                    splitAmounts =
                                        ArrayList(
                                            distribute(amount, members.size)
                                                .map(BigDecimal::toPlainString)
                                        )
                            },
                            enabled = !state.busy && members.isNotEmpty() && amount != null,
                        ) {
                            Text("Podziel po równo")
                        }
                        TextButton(
                            onClick = { showSplitOptions = !showSplitOptions },
                            enabled = members.isNotEmpty(),
                        ) {
                            Text(if (showSplitOptions) "Ukryj opcje" else "Opcje podziału")
                        }
                    }
                    if (showSplitOptions) {
                        ExpenseSelector(
                            "Osoba do podziału",
                            members.firstOrNull { it.id == splitMember }?.name.orEmpty(),
                            members.map { it.id to it.name },
                            !state.busy,
                        ) {
                            splitMember = it
                        }
                        TextButton(
                            onClick = {
                                splitAmounts =
                                    ArrayList(
                                        members.map {
                                            if (it.id == splitMember) amount?.toPlainString() ?: "0"
                                            else "0"
                                        }
                                    )
                            },
                            enabled = !state.busy && amount != null && splitMember != null,
                        ) {
                            Text("Przypisz całość tej osobie")
                        }
                        val selectedIndex = members.indexOfFirst { it.id == splitMember }
                        val selectedShare = shares.getOrNull(selectedIndex)
                        TextButton(
                            onClick = {
                                if (amount != null && selectedShare != null) {
                                    val remaining =
                                        distribute(amount.subtract(selectedShare), members.size - 1)
                                            .iterator()
                                    splitAmounts =
                                        ArrayList(
                                            members.indices.map { index ->
                                                if (index == selectedIndex)
                                                    selectedShare.toPlainString()
                                                else remaining.next().toPlainString()
                                            }
                                        )
                                }
                            },
                            enabled =
                                !state.busy &&
                                        members.size > 1 &&
                                        amount != null &&
                                        selectedShare != null &&
                                        selectedShare <= amount,
                        ) {
                            Text("Zachowaj jej udział i rozdziel resztę")
                        }
                    }
                    members.forEachIndexed { index, member ->
                        OutlinedTextField(
                            splitAmounts[index],
                            { value ->
                                val filtered = value.filter { it in '0'..'9' || it in ".," }
                                splitAmounts =
                                    ArrayList(splitAmounts).apply { set(index, filtered) }
                            },
                            Modifier.fillMaxWidth(),
                            label = { Text(member.name) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            isError = shares[index] == null,
                            enabled = !state.busy,
                            singleLine = true,
                        )
                    }
                    Text(
                        "Suma udziałów: ${formatAmount(sum)} $currency",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (amount != null && sum.compareTo(amount) != 0) {
                        Text(
                            "Suma udziałów musi odpowiadać kwocie wydatku.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider()
            TextButton({ notes = !notes }) {
                Text(if (notes) "Zwiń komentarze" else "Paragon i komentarz")
            }
            if (notes || note.attachment != null || note.body.isNotEmpty())
                Notes(if (editing) expense.id else null, note) { note = it }
            if (editing) {
                TextButton(
                    onClick = { confirmDelete = true },
                    enabled = !state.busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text("Usuń wydatek", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Button(
            save,
            Modifier.padding(vertical = 10.dp).fillMaxWidth().heightIn(min = 56.dp),
            enabled = canSave,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        ) {
            Text("Zapisz wydatek")
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Usunąć wydatek?") },
            text = { Text(expense?.description.orEmpty()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    }
                ) {
                    Text("Usuń")
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") } },
        )
    }
}

private val expenseDateFormat =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(Locale.forLanguageTag("pl-PL"))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ExpenseSelector(
    label: String,
    selection: String,
    options: List<Pair<T, String>>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    categoryCode: String? = null,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val grouped = categoryCode != null
    var activeGroup by remember { mutableStateOf<String?>(null) }
    val groups =
        remember(options, grouped) {
            if (grouped) options.groupBy { (_, name) -> name.substringBefore(" · ") }
            else emptyMap()
        }
    val canOpen = enabled && options.isNotEmpty()
    ExposedDropdownMenuBox(
        expanded = expanded && canOpen,
        onExpandedChange = {
            expanded = it && canOpen
            activeGroup = null
        },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = selection,
            leadingIcon = categoryCode?.let { { CategoryIcon(it) } },
            colors =
                OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                ),
            textStyle = MaterialTheme.typography.titleMedium,
            onValueChange = {},
            modifier =
                Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, canOpen)
                    .fillMaxWidth(),
            readOnly = true,
            singleLine = true,
            enabled = canOpen,
            label = { Text(label) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && canOpen)
            },
        )
        ExposedDropdownMenu(
            expanded = expanded && canOpen,
            onDismissRequest = { expanded = false },
        ) {
            if (grouped && activeGroup == null) {
                groups.forEach { (group, entries) ->
                    DropdownMenuItem(
                        text = { Text(group) },
                        leadingIcon = { CategoryIcon(entries.first().first.toString().substringBefore('_')) },
                        onClick = {
                            if (entries.size == 1) {
                                onSelect(entries.single().first)
                                expanded = false
                            } else {
                                activeGroup = group
                            }
                        },
                    )
                }
            } else {
                if (grouped) {
                    DropdownMenuItem(
                        text = { Text("Wróć do kategorii") },
                        onClick = { activeGroup = null },
                    )
                }
                val entries = if (grouped) groups[activeGroup].orEmpty() else options
                entries.forEach { (value, name) ->
                    DropdownMenuItem(
                        leadingIcon = if (grouped) {
                            { CategoryIcon(value.toString()) }
                        } else null,
                        text = { Text(if (grouped) name.substringAfter(" · ") else name) },
                        onClick = {
                            onSelect(value)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun <T> ChoiceMenu(
    label: String,
    selection: String,
    options: List<Pair<T, String>>,
    enabled: Boolean,
    optionIcon: (@Composable (T) -> Unit)? = null,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled && options.isNotEmpty()) {
            Text(if (selection.isBlank()) label else "$label: $selection")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    leadingIcon = optionIcon?.let { icon -> { icon(value) } },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

private const val MONEY_TERM = "(?:[0-9]{1,17}(?:[.,][0-9]{0,2})?|[.,][0-9]{1,2})"
private val moneyPattern = Regex(MONEY_TERM)
private val expenseAmountPattern = Regex("[+-]?$MONEY_TERM(?:[+-]$MONEY_TERM)*")
private val signedMoneyTerm = Regex("[+-]?$MONEY_TERM")

private fun String.money(): BigDecimal? =
    takeIf { moneyPattern.matches(it) }?.replace(',', '.')?.toBigDecimalOrNull()

internal fun String.expenseAmount(): BigDecimal? {
    if (!expenseAmountPattern.matches(this)) return null
    val total =
        signedMoneyTerm.findAll(this).fold(BigDecimal.ZERO) { sum, term ->
            sum + term.value.replace(',', '.').toBigDecimal()
        }
    return total.takeIf { it.precision() - it.scale() <= 17 }
}

internal fun distribute(total: BigDecimal, count: Int): List<BigDecimal> {
    val divisor = BigDecimal.valueOf(count.toLong())
    val even = total.divide(divisor, 2, RoundingMode.HALF_UP)
    val first = total.subtract(even.multiply(BigDecimal.valueOf(count - 1L)))
    if (first.signum() >= 0) return List(count) { if (it == 0) first else even }

    val floor = total.divide(divisor, 2, RoundingMode.DOWN)
    val cents = total.subtract(floor.multiply(divisor)).movePointRight(2).intValueExact()
    return List(count) { if (it < cents) floor.add(BigDecimal("0.01")) else floor }
}
