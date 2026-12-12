package com.janis.komornikgpt.android

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.unit.dp

internal data class GroupDraft(
    val name: String,
    val description: String,
    val defaultCurrency: String,
    val currencies: List<String>,
    val public: Boolean,
    val members: List<Member>,
    val invitations: List<Pair<String, String>>,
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
        mutableStateOf(
            ArrayList(
                group?.currencies.orEmpty().ifEmpty { listOf("PLN") })
        )
    }
    var defaultCurrency by rememberSaveable { mutableStateOf(group?.currency.orEmpty().ifBlank { currencies.first() }) }
    var public by rememberSaveable { mutableStateOf(group?.public == true) }
    var selectedIds by rememberSaveable { mutableStateOf(ArrayList(group?.members.orEmpty().map { it.id })) }
    var search by rememberSaveable { mutableStateOf("") }
    var inviteName by rememberSaveable { mutableStateOf("") }
    var inviteEmail by rememberSaveable { mutableStateOf("") }
    var invitationFields by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val invitations = invitationFields.chunked(2).map { (invitee, email) -> invitee to email }
    val candidates = if (search.isBlank()) emptyList() else members.values.filter {
        it.id != state.userId && it.id !in selectedIds &&
                listOf(it.name, it.username, it.email).any { value -> value.contains(search.trim(), ignoreCase = true) }
    }.take(12)
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack, enabled = enabled) { Text("Wróć") }
        Text(if (group == null) "Nowa grupa" else "Edytuj grupę", style = MaterialTheme.typography.headlineMedium)
        RequestStatus(state)
        OutlinedTextField(
            name,
            { name = it },
            Modifier.fillMaxWidth(),
            label = { Text("Nazwa grupy") },
            enabled = enabled
        )
        OutlinedTextField(
            description,
            { description = it },
            Modifier.fillMaxWidth(),
            label = { Text("Opis") },
            enabled = enabled
        )
        ChoiceMenu("Waluta domyślna", defaultCurrency, currencies.map { it to it }, enabled) { defaultCurrency = it }
        currencies.forEach { currency ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(currency, Modifier.weight(1f))
                TextButton(enabled = enabled && currencies.size > 1, onClick = {
                    currencies = ArrayList(currencies - currency)
                    if (currency == defaultCurrency) defaultCurrency = currencies.first()
                }) { Text("Usuń walutę") }
            }
        }
        ChoiceMenu("Dodaj walutę", "", (allCurrencies - currencies.toSet()).map { it to it }, enabled) {
            currencies = ArrayList(currencies + it)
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
        Text("Zaproś przez e-mail", style = MaterialTheme.typography.titleMedium)
        invitations.forEachIndexed { index, (invitee, email) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$invitee · $email", Modifier.weight(1f))
                TextButton(onClick = {
                    invitationFields =
                        ArrayList(invitationFields.filterIndexed { fieldIndex, _ -> fieldIndex / 2 != index })
                }, enabled = enabled) { Text("Usuń") }
            }
        }
        OutlinedTextField(
            inviteName, { inviteName = it }, Modifier.fillMaxWidth(), label = { Text("Nazwa osoby") },
            enabled = enabled
        )
        OutlinedTextField(
            inviteEmail, { inviteEmail = it }, Modifier.fillMaxWidth(), label = { Text("E-mail osoby") },
            enabled = enabled
        )
        TextButton(
            onClick = {
                invitationFields = ArrayList(invitationFields + listOf(inviteName.trim(), inviteEmail.trim()))
                inviteName = ""
                inviteEmail = ""
            }, enabled = enabled && inviteName.trim().length in 2..50 &&
                    Patterns.EMAIL_ADDRESS.matcher(inviteEmail.trim()).matches() &&
                    invitations.none {
                        it.second.equals(
                            inviteEmail.trim(),
                            ignoreCase = true
                        )
                    }) { Text("Dodaj zaproszenie") }
        Button(
            onClick = {
                onSave(
                    GroupDraft(
                        name.trim(), description.trim(), defaultCurrency, currencies, public,
                        selectedIds.mapNotNull(members::get), invitations
                    )
                )
            }, enabled = enabled && name.trim().length in 2..50 && description.length <= 1000 &&
                    defaultCurrency in currencies && inviteName.isBlank() && inviteEmail.isBlank()
        ) { Text("Zapisz grupę") }
    }
}
