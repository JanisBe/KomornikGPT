package com.janis.komornikgpt.android

import android.content.Intent
import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.launch

@Composable
internal fun MyExpensesScreen(
    state: ScreenState,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onOpenGroup: (Group) -> Unit,
    modifier: Modifier,
) {
    var filters by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Filters(by = "Grupa")) }
    val original = state.myExpenses.orEmpty()
    val all = original.flatMap { it.expenses }
    val groups = if (filters.by == "Grupa") original.map { it.copy(expenses = filters.apply(it.expenses)) }
        .filter { it.expenses.isNotEmpty() } else filters.sections(all).map { GroupExpenses(it.key, it.value) }
    LazyColumn(modifier, contentPadding = PaddingValues(20.dp)) {
        item {
            ScreenToolbar("Moje wydatki", onBack = onBack, backEnabled = !state.busy) {
                ToolbarAction(R.drawable.ic_refresh, "Odśwież", onReload, !state.busy)
            }
            RequestStatus(state)
            if (groups.any { it.expenses.isNotEmpty() }) ExportButton(groups, !state.busy)
            if (state.myExpenses?.isEmpty() == true) Text("Nie opłacono jeszcze żadnych wydatków.")
        }
        item { ExpenseFilters(all, filters, { filters = it }, true) }
        groups.forEach { group ->
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(group.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    state.groups.orEmpty().firstOrNull { it.id == group.groupId }?.let { availableGroup ->
                        TextButton(onClick = { onOpenGroup(availableGroup) }, enabled = !state.busy) {
                            Text("Otwórz grupę")
                        }
                    }
                }
            }
            items(group.expenses, key = { it.id }) { expense ->
                ExpenseRow(expense, showYear = true)
            }
        }
    }
}

@Composable
internal fun ExportButton(groups: List<GroupExpenses>, enabled: Boolean) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var exporting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    TextButton(onClick = {
        exporting = true
        error = false
        scope.launch {
            try {
                val uri = exportExpenses(context, groups)
                val share = Intent(Intent.ACTION_SEND).setType(XLSX_TYPE).putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(share, null))
            } catch (_: IOException) {
                error = true
            } finally {
                exporting = false
            }
        }
    }, enabled = enabled && !exporting) { Text(if (exporting) "Tworzę arkusz…" else "Udostępnij XLSX") }
    if (error) Text("Nie udało się utworzyć arkusza.", color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun ProfileScreen(
    state: ScreenState,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onSave: (Profile, String, String) -> Unit,
    onSetInitialPassword: (String) -> Unit,
    onDeletePasskey: (Long) -> Unit,
    onAddPasskey: () -> Unit,
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    onLogout: () -> Unit,
    onRules: () -> Unit,
    modifier: Modifier,
) {
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenToolbar("Profil", onBack = onBack, backEnabled = !state.busy) {
            ToolbarAction(R.drawable.ic_refresh, "Odśwież profil", onReload, !state.busy)
        }
        RequestStatus(state)
        Column {
            TextButton(onRules) { Text("Reguły kategorii") }
            Text("Motyw", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = mode == theme,
                        onClick = { onTheme(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                    ) { Text(mode.label) }
                }
            }
        }
        state.profile?.let { ProfileFields(it, state.busy, state.notice, onSave, onSetInitialPassword) }
        Text("Klucze dostępu", style = MaterialTheme.typography.titleLarge)
        if (BuildConfig.BACKEND_URL.startsWith("https://")) {
            TextButton(onClick = onAddPasskey, enabled = !state.busy) { Text("Dodaj klucz w przeglądarce") }
        }
        if (state.passkeys?.isEmpty() == true) Text("Brak zapisanych kluczy.")
        state.passkeys.orEmpty().forEach { passkey ->
            Text(passkey.label)
            TextButton(onClick = { deleteId = passkey.id }, enabled = !state.busy) { Text("Usuń klucz") }
        }
        TextButton(onClick = onLogout, enabled = !state.busy) { Text("Wyloguj się") }
    }
    deleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("Usunąć klucz dostępu?") },
            confirmButton = { TextButton(onClick = { deleteId = null; onDeletePasskey(id) }) { Text("Usuń") } },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Anuluj") } },
        )
    }
}

@Composable
private fun ProfileFields(
    profile: Profile,
    busy: Boolean,
    notice: String?,
    onSave: (Profile, String, String) -> Unit,
    onSetInitialPassword: (String) -> Unit,
) {
    var name by rememberSaveable(profile.name) { mutableStateOf(profile.name) }
    var surname by rememberSaveable(profile.surname) { mutableStateOf(profile.surname) }
    var email by rememberSaveable(profile.email) { mutableStateOf(profile.email) }
    var password by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    LaunchedEffect(notice) {
        if (notice != null) {
            password = ""
            newPassword = ""
            repeated = ""
        }
    }
    Text(profile.username, style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Imię") }, enabled = !busy,
        singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
    )
    OutlinedTextField(
        surname, { surname = it }, Modifier.fillMaxWidth(), label = { Text("Nazwisko") }, enabled = !busy,
        singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
    )
    OutlinedTextField(
        email, { email = it }, Modifier.fillMaxWidth(), label = { Text("E-mail") }, enabled = !busy,
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
    )
    if (!profile.requiresPasswordSetup) {
        SecretField("Obecne hasło", password, !busy) { password = it }
    }
    SecretField("Nowe hasło", newPassword, !busy) { newPassword = it }
    SecretField("Powtórz nowe hasło", repeated, !busy) { repeated = it }
    if (profile.requiresPasswordSetup) {
        Button(
            onClick = { onSetInitialPassword(newPassword) },
            enabled = !busy && newPassword.length >= 4 && newPassword == repeated
        ) { Text("Ustaw hasło") }
    }
    Button(
        onClick = {
            onSave(
                profile.copy(name = name.trim(), surname = surname.trim(), email = email.trim()),
                password, if (profile.requiresPasswordSetup) "" else newPassword
            )
        },
        enabled = !busy && (name.trim().length in 2..50 || name == profile.name) &&
                (surname.trim().length in 2..50 || surname == profile.surname) &&
                Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() &&
                (profile.requiresPasswordSetup || (newPassword == repeated && (newPassword.isEmpty() ||
                        (password.isNotEmpty() && newPassword.length >= 4))))
    ) {
        Text("Zapisz profil")
    }
}

@Composable
internal fun SecretField(label: String, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, enabled = enabled,
        visualTransformation = PasswordVisualTransformation(), singleLine = true
    )
}
