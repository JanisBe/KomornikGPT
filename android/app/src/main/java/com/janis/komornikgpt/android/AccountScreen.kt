package com.janis.komornikgpt.android

import android.content.Intent
import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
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
    val groups = state.myExpenses.orEmpty()
    LazyColumn(modifier, contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = onBack, enabled = !state.busy) { Text("Wróć do grup") }
            Text("Moje wydatki", style = MaterialTheme.typography.headlineMedium)
            RequestStatus(state)
            TextButton(onClick = onReload, enabled = !state.busy) { Text("Odśwież") }
            if (groups.any { it.expenses.isNotEmpty() }) ExportButton(groups, !state.busy)
            if (state.myExpenses?.isEmpty() == true) Text("Nie opłacono jeszcze żadnych wydatków.")
        }
        groups.forEach { group ->
            item {
                Text(group.name, style = MaterialTheme.typography.titleLarge)
                state.groups.orEmpty().firstOrNull { it.id == group.groupId }?.let { availableGroup ->
                    TextButton(onClick = { onOpenGroup(availableGroup) }, enabled = !state.busy) {
                        Text("Otwórz grupę ${group.name}")
                    }
                }
            }
            items(group.expenses, key = { it.id }) { expense ->
                ExpenseCard(expense)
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
    modifier: Modifier,
) {
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack, enabled = !state.busy) { Text("Wróć do grup") }
        Text("Profil", style = MaterialTheme.typography.headlineMedium)
        RequestStatus(state)
        TextButton(onClick = onReload, enabled = !state.busy) { Text("Pobierz ponownie") }
        ChoiceMenu("Motyw", theme.label, ThemeMode.entries.map { it to it.label }, true, onTheme)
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
    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Imię") }, enabled = !busy)
    OutlinedTextField(surname, { surname = it }, Modifier.fillMaxWidth(), label = { Text("Nazwisko") }, enabled = !busy)
    OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("E-mail") }, enabled = !busy)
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
