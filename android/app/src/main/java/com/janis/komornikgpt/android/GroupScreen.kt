package com.janis.komornikgpt.android

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.*

private val polishLocale = Locale.forLanguageTag("pl-PL")
private val fullExpenseDateFormat =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(polishLocale)
private val expenseDayFormat = DateTimeFormatter.ofPattern("d MMM", polishLocale)

@Composable
internal fun GroupScreen(
    group: Group,
    state: ScreenState,
    onReload: () -> Unit,
    onBack: () -> Unit,
    onExpense: (Expense?) -> Unit,
    onSettlement: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
    readOnly: Boolean = false,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val canShare = group.public && group.viewToken.isNotBlank()
    val canManage = !readOnly && state.userId != null && state.userId == group.ownerId
    val actionsEnabled = !state.busy && state.expenses != null
    val currencies =
        (listOf(group.currency) + group.currencies).filter { it.isNotBlank() }.distinct()
    var qr by remember { mutableStateOf(false) }
    if (qr) ShareCode(group) { qr = false }
    var filters by rememberSaveable(group.id) { mutableStateOf(Filters()) }
    var tab by rememberSaveable(group.id) { mutableStateOf(0) }
    val sections = remember(state.expenses, filters) { filters.sections(state.expenses.orEmpty()) }
    Column(modifier) {
        ScreenToolbar(group.name, Modifier.padding(end = 8.dp), onBack, !readOnly || !state.busy) {
            ToolbarAction(R.drawable.ic_refresh, "Odśwież", onReload, !state.busy)
            if (canShare || canManage || !state.expenses.isNullOrEmpty()) {
                Box {
                    ToolbarAction(R.drawable.ic_more, "Opcje grupy", { menuOpen = true })
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (!state.expenses.isNullOrEmpty()) {
                            ExportButton(
                                listOf(GroupExpenses(group.name, state.expenses)),
                                !state.busy,
                            )
                        }
                        if (canShare) {
                            DropdownMenuItem(
                                text = { Text("Kod QR") },
                                onClick = {
                                    menuOpen = false
                                    qr = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Udostępnij grupę") },
                                onClick = {
                                    menuOpen = false
                                    val link =
                                        BuildConfig.BACKEND_URL.toUri()
                                            .buildUpon()
                                            .appendPath("groups")
                                            .appendPath(group.id.toString())
                                            .appendQueryParameter("token", group.viewToken)
                                            .build()
                                    val intent =
                                        Intent(Intent.ACTION_SEND)
                                            .setType("text/plain")
                                            .putExtra(Intent.EXTRA_TEXT, link.toString())
                                    context.startActivity(Intent.createChooser(intent, null))
                                },
                            )
                        }
                        if (canManage) {
                            DropdownMenuItem(
                                text = { Text("Edytuj grupę") },
                                enabled = !state.busy,
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Usuń grupę") },
                                enabled = actionsEnabled,
                                colors =
                                    MenuDefaults.itemColors(
                                        textColor = MaterialTheme.colorScheme.error
                                    ),
                                onClick = {
                                    menuOpen = false
                                    confirmDelete = true
                                },
                            )
                        }
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            if (!readOnly) {
                SwitchRow(listOf("Wydatki", "Salda", "Analizy"), tab) { tab = it }
            }
            RequestStatus(state)
        }
        if (tab == 2 && !readOnly) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Analytics(LocalWorkspace.current, group.id, state.userId)
            }
        } else
            LazyColumn(contentPadding = PaddingValues(20.dp)) {
                item {
                    Column(
                        Modifier.padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        var expandedMembers by rememberSaveable(group.id) { mutableStateOf(false) }
                        FlowRow {
                            group.members.take(if (expandedMembers) group.members.size else 4).forEach { member ->
                                androidx.compose.runtime.key(member.id) { MemberTooltip(member) }
                            }
                            androidx.compose.material3.TextButton({ expandedMembers = !expandedMembers }) {
                                Text(if (expandedMembers) "Zwiń" else "Osoby: ${group.members.size}")
                            }
                        }
                        if (expandedMembers) Text(group.members.joinToString { it.name })
                        if (group.description.isNotBlank())
                            Text(group.description, style = MaterialTheme.typography.bodyMedium)
                        if (!readOnly) {
                            Row(
                                Modifier.fillMaxWidth().background(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(16.dp)
                                ).padding(12.dp), verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Twoje saldo", style = MaterialTheme.typography.bodyMedium)
                                    if (state.expenses != null)
                                        BalanceLines(state.expenses, state.userId)
                                }
                                Button(onSettlement, enabled = actionsEnabled) {
                                    Text("Rozliczenia")
                                }
                            }
                        } else GroupCurrencyChips(currencies, group.currency)
                    }
                }
                if (tab == 1) {
                    items(group.members) { member ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(member.name, Modifier.weight(1f))
                            BalanceLines(state.expenses.orEmpty(), member.id)
                        }
                    }
                } else {
                    item {
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Historia wydatków", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    if (state.expenses?.isEmpty() == true) {
                        item {
                            if (readOnly) Text("Nie dodano jeszcze wydatków.")
                            else Button({ onExpense(null) }, Modifier.fillMaxWidth(), enabled = actionsEnabled) {
                                Text("Dodaj pierwszy wydatek")
                            }
                        }
                    } else if (state.expenses != null) {
                        item { ExpenseFilters(state.expenses, filters, { filters = it }) }
                    }
                    sections.forEach { (month, expenses) ->
                        if (month.isNotEmpty())
                            item(key = month) {
                                Text(
                                    monthLabel(month),
                                    Modifier.padding(top = 12.dp, bottom = 4.dp).semantics {
                                        heading()
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        items(expenses, key = { it.id }) { expense ->
                            ExpenseRow(
                                expense,
                                enabled = !state.busy,
                                onEdit =
                                    if (readOnly) null
                                    else {
                                        { onExpense(expense) }
                                    },
                            )
                        }
                    }
                }
            }
    }
    if (confirmDelete) {
        GroupDeleteDialog(
            group.name,
            { confirmDelete = false },
            onDelete,
            state.expenses.orEmpty().any { !it.paid },
        )
    }
}

@Composable
internal fun GroupDeleteDialog(
    groupName: String,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    unpaid: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Usunąć grupę „$groupName”?") },
        text = {
            Text(
                if (unpaid)
                    "Grupa zawiera nierozliczone wydatki. Usunięcie grupy jest nieodwracalne."
                else "Usunięcie grupy i jej wydatków jest nieodwracalne."
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onDelete()
                },
                colors =
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text("Usuń grupę")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

@Composable
private fun GroupCurrencyChips(currencies: List<String>, defaultCurrency: String) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        currencies.forEach { currency ->
            val isDefault = currency == defaultCurrency
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isDefault) colors.primaryContainer else colors.surfaceContainerHigh,
                contentColor = if (isDefault) colors.onPrimaryContainer else colors.onSurfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isDefault && currencies.size > 1) {
                        Icon(
                            painterResource(R.drawable.ic_star),
                            "Waluta domyślna",
                            Modifier.size(14.dp),
                        )
                    }
                    Text(currency, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun ExpenseRow(
    expense: Expense,
    enabled: Boolean = true,
    showYear: Boolean = false,
    onEdit: (() -> Unit)? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val amount = cash(expense.amount, expense.currency)
    val title = expense.description.ifBlank { "Wydatek" }
    val colors = MaterialTheme.colorScheme
    val date = (if (showYear) fullExpenseDateFormat else expenseDayFormat).format(expense.date)
    Column {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .clickable(
                        onClickLabel = if (expanded) "Zwiń szczegóły" else "Rozwiń szczegóły",
                        onClick = { expanded = !expanded },
                    )
                    .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpenseSymbol(title, expense.category)
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "$date · ${expense.payer}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(amount, style = MaterialTheme.typography.titleSmall, color = colors.primary)
            Icon(
                painterResource(R.drawable.ic_back),
                contentDescription = null,
                modifier = Modifier.size(16.dp).rotate(if (expanded) 90f else -90f),
                tint = colors.onSurfaceVariant,
            )
        }
        if (expanded) {
            Column(Modifier.padding(bottom = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ExpenseStatusIcon(expense.paid)
                    Text(
                        expenseCategories[expense.category].orEmpty(),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    if (onEdit != null) {
                        TextButton(onClick = onEdit, enabled = enabled) { Text("Edytuj wydatek") }
                    }
                }
                if (expense.splits.isNotEmpty()) {
                    FlowRow(
                        modifier =
                            Modifier.padding(top = 4.dp).semantics {
                                stateDescription = "Podział wydatku"
                            },
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        expense.splits.forEach { split ->
                            val isPayer = split.userId == expense.payerId
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color =
                                    if (isPayer) colors.primaryContainer
                                    else colors.surfaceContainerHigh,
                                contentColor =
                                    if (isPayer) colors.onPrimaryContainer
                                    else colors.onSurfaceVariant,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (isPayer) {
                                        Icon(
                                            painterResource(R.drawable.ic_profile),
                                            "Płacący",
                                            Modifier.size(14.dp),
                                        )
                                    }
                                    Text(
                                        "${split.name} · ${formatAmount(split.amount)} ${expense.currency}",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseStatusIcon(paid: Boolean) {
    val label = if (paid) "Rozliczone" else "Nierozliczone"
    val tooltipState = rememberTooltipState()
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    TooltipBox(
        positionProvider =
            TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = tooltipState,
    ) {
        IconButton(onClick = { scope.launch { tooltipState.show() } }) {
            Icon(
                painterResource(if (paid) R.drawable.ic_check else R.drawable.ic_pending),
                contentDescription = label,
                modifier = Modifier.size(18.dp),
                tint = if (paid) colors.primary else colors.tertiary,
            )
        }
    }
}

internal fun formatAmount(amount: java.math.BigDecimal): String =
    NumberFormat.getNumberInstance(polishLocale)
        .apply {
            minimumFractionDigits = 2
            maximumFractionDigits = amount.scale().coerceAtLeast(2)
        }
        .format(amount)

@Composable
internal fun BalanceLines(expenses: List<Expense>, user: Long?) {
    val amounts = memberBalances(expenses, user)
    if (amounts.isEmpty()) Text("Rozliczono")
    amounts.entries.sortedBy { it.key != "PLN" }.forEach { (currency, value) ->
        Text(
            cash(value, currency, true),
            style = MaterialTheme.typography.titleMedium,
            color =
                if (value.signum() < 0) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
        )
    }
}

internal fun monthLabel(value: String): String {
    val month = try {
        java.time.YearMonth.parse(value)
    } catch (_: java.time.format.DateTimeParseException) {
        return value
    }
    return month.format(
        java.time.format.DateTimeFormatter.ofPattern(
            "LLLL yyyy",
            java.util.Locale.forLanguageTag("pl")
        )
    )
        .replaceFirstChar { it.titlecase() }
}
