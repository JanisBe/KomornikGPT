package com.janis.komornikgpt.android

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

internal data class GroupDraft(
    val name: String,
    val description: String,
    val defaultCurrency: String,
    val currencies: List<String>,
    val public: Boolean,
    val members: List<Member>,
    val invitations: List<Pair<String, String>>,
    val sendInvitationEmail: Boolean,
)

private val allCurrencies =
    "AED AUD BRL CAD CHF CLP CNY COP CZK DKK EGP EUR GBP HKD HUF IDR ILS INR JPY KRW KZT MXN MYR NOK NZD PEN PHP PKR PLN RON RUB SAR SEK SGD THB TRY TWD USD VND ZAR"
        .split(" ")

@Composable
internal fun GroupForm(
    state: ScreenState,
    onBack: () -> Unit,
    onLoadMembers: () -> Unit,
    onSave: (GroupDraft) -> Unit,
    modifier: Modifier,
) {
    val group = state.selectedGroup
    val enabled = !state.busy
    val members = (group?.members.orEmpty() + state.availableMembers.orEmpty()).associateBy { it.id }
    var name by rememberSaveable { mutableStateOf(group?.name.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(group?.description.orEmpty()) }
    var currencies by rememberSaveable {
        mutableStateOf<List<String>>(
            ArrayList(
                group?.currencies.orEmpty().ifEmpty { listOf("PLN") })
        )
    }
    var defaultCurrency by rememberSaveable { mutableStateOf(group?.currency.orEmpty().ifBlank { currencies.first() }) }
    var public by rememberSaveable { mutableStateOf(group?.public == true) }
    var selectedIds by rememberSaveable {
        mutableStateOf<List<Long>>(
            ArrayList(
                group?.members.orEmpty().map { it.id })
        )
    }
    var search by rememberSaveable { mutableStateOf("") }
    var inviteName by rememberSaveable { mutableStateOf("") }
    var inviteEmail by rememberSaveable { mutableStateOf("") }
    var sendInvitationEmail by rememberSaveable { mutableStateOf(true) }
    var invitationFields by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val invitations = invitationFields.chunked(2).map { (invitee, email) -> invitee to email }
    val hasInvitationEmail = invitations.any { (_, email) -> email.isNotBlank() }
    val trimmedInviteName = inviteName.trim()
    val trimmedInviteEmail = inviteEmail.trim()
    val canAddPerson = enabled && trimmedInviteName.length in 2..50 &&
            (trimmedInviteEmail.isEmpty() || (
                    trimmedInviteEmail.length <= 255 &&
                            Patterns.EMAIL_ADDRESS.matcher(trimmedInviteEmail).matches() &&
                            invitations.none { it.second.equals(trimmedInviteEmail, ignoreCase = true) }
                    ))
    val addPerson = {
        invitationFields = ArrayList(invitationFields + listOf(trimmedInviteName, trimmedInviteEmail))
        inviteName = ""
        inviteEmail = ""
    }
    val candidates = if (search.isBlank()) emptyList() else members.values.filter {
        it.id != state.userId && it.id !in selectedIds &&
                listOf(it.name, it.username, it.email).any { value -> value.contains(search.trim(), ignoreCase = true) }
    }.take(12)
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenToolbar(if (group == null) "Nowa grupa" else "Edytuj grupę", onBack = onBack, backEnabled = enabled)
        RequestStatus(state)
        OutlinedTextField(
            name,
            { name = it },
            Modifier.fillMaxWidth(),
            label = { Text("Nazwa grupy") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            enabled = enabled
        )
        OutlinedTextField(
            description,
            { description = it },
            Modifier.fillMaxWidth(),
            label = { Text("Opis") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            enabled = enabled
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                ChoiceMenu("Waluta domyślna", defaultCurrency, currencies.map { it to it }, enabled) {
                    defaultCurrency = it
                }
            }
            ChoiceMenu("Dodaj walutę", "", (allCurrencies - currencies.toSet()).map { it to it }, enabled) {
                currencies = ArrayList(currencies + it)
            }
        }
        if (currencies.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                currencies.forEach { currency ->
                    InputChip(
                        selected = false,
                        onClick = {
                            currencies = ArrayList(currencies - currency)
                            if (currency == defaultCurrency) defaultCurrency = currencies.first()
                        },
                        label = { Text(currency) },
                        enabled = enabled,
                        trailingIcon = {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = "Usuń walutę $currency")
                        },
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Podgląd grupy przez link", Modifier.weight(1f))
            Switch(public, { public = it }, enabled = enabled)
        }
        Text("Członkowie", style = MaterialTheme.typography.titleLarge)
        selectedIds.mapNotNull(members::get).forEach { member ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(member.name, Modifier.weight(1f))
                if (member.id != group?.ownerId) {
                    TextButton(onClick = { selectedIds = ArrayList(selectedIds - member.id) }, enabled = enabled) {
                        Text("Usuń")
                    }
                }
            }
        }
        if (state.availableMembers == null) {
            TextButton(onClick = onLoadMembers, enabled = enabled) { Text("Pobierz użytkowników") }
        } else {
            OutlinedTextField(
                search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Szukaj użytkownika") },
                enabled = enabled
            )
            candidates.forEach { member ->
                TextButton(onClick = {
                    selectedIds = ArrayList(selectedIds + member.id)
                    search = ""
                }, enabled = enabled) { Text("${member.name} (${member.username})") }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Dodaj osobę bez konta", style = MaterialTheme.typography.titleMedium)
                invitations.forEachIndexed { index, (invitee, email) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (email.isBlank()) invitee else "$invitee · $email", Modifier.weight(1f))
                        TextButton(onClick = {
                            invitationFields =
                                ArrayList(invitationFields.filterIndexed { fieldIndex, _ -> fieldIndex / 2 != index })
                        }, enabled = enabled) { Text("Usuń") }
                    }
                }
                OutlinedTextField(
                    inviteName, { inviteName = it }, Modifier.fillMaxWidth(), label = { Text("Nazwa osoby") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (canAddPerson) addPerson()
                        defaultKeyboardAction(ImeAction.Done)
                    }),
                    trailingIcon = {
                        ToolbarAction(R.drawable.ic_check, "Zatwierdź dodanie osoby", addPerson, canAddPerson)
                    },
                    enabled = enabled
                )
                OutlinedTextField(
                    inviteEmail,
                    { inviteEmail = it },
                    Modifier.fillMaxWidth(),
                    label = { Text("E-mail (opcjonalnie)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    enabled = enabled,
                )
                OutlinedButton(onClick = addPerson, enabled = canAddPerson) { Text("Dodaj osobę") }
                if (hasInvitationEmail) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sendInvitationEmail, { sendInvitationEmail = it }, enabled = enabled)
                        Text("Wyślij e-mail z zaproszeniem do nowych członków")
                    }
                    Text("Zaproszenia otrzymają tylko osoby z adresem e-mail.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                onSave(
                    GroupDraft(
                        name.trim(), description.trim(), defaultCurrency, currencies, public,
                        selectedIds.mapNotNull(members::get), invitations, hasInvitationEmail && sendInvitationEmail
                    )
                )
            }, enabled = enabled && name.trim().length in 2..50 && description.length <= 1000 &&
                    defaultCurrency in currencies && inviteName.isBlank() && inviteEmail.isBlank()
        ) { Text("Zapisz grupę") }
    }
}
