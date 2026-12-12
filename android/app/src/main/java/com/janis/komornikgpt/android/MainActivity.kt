package com.janis.komornikgpt.android

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val model by viewModels<MainViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleLink(intent)
        enableEdgeToEdge()
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val theme by model.theme.collectAsStateWithLifecycle()
            val groupListState = rememberLazyListState()
            val selectedGroup = state.selectedGroup
            BackHandler(
                enabled = selectedGroup != null || state.groupFormOpen || state.accountPage != null ||
                        state.authPage != null || state.sharedLink != null
            ) {
                when {
                    state.authPage != null -> model.openAuthPage(null)
                    state.sharedLink != null -> model.closeSharedGroup()
                    state.accountPage != null -> model.closeAccountPage()
                    state.groupFormOpen -> model.closeGroupForm()
                    state.expenseFormOpen -> model.closeExpenseForm()
                    state.settlementOpen -> model.closeSettlement()
                    else -> model.closeGroup()
                }
            }
            val dark = theme == ThemeMode.DARK || (theme == ThemeMode.SYSTEM && isSystemInDarkTheme())
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Scaffold { insets ->
                    val content = Modifier.padding(insets).fillMaxSize().imePadding()
                    when {
                        state.authPage != null -> AuthScreen(state.authPage!!, state, model, content)
                        state.sharedLink != null && selectedGroup == null ->
                            Column(content.padding(20.dp)) {
                                TextButton(onClick = model::closeSharedGroup, enabled = !state.busy) { Text("Wróć") }
                                RequestStatus(state)
                                if (state.error != null) TextButton(onClick = model::reloadSharedGroup) { Text("Ponów") }
                            }

                        state.sharedLink != null && selectedGroup != null ->
                            GroupScreen(
                                selectedGroup, state, model::reloadSharedGroup, model::closeSharedGroup,
                                {}, {}, {}, {}, content, readOnly = true
                            )

                        state.accountPage == AccountPage.EXPENSES ->
                            MyExpensesScreen(
                                state, model::closeAccountPage, model::reloadAccountPage,
                                model::openGroupFromExpenses, content
                            )

                        state.accountPage == AccountPage.PROFILE ->
                            ProfileScreen(
                                state,
                                model::closeAccountPage,
                                model::reloadAccountPage,
                                model::saveProfile,
                                model::setInitialPassword,
                                model::deletePasskey,
                                { openBrowser("enroll") },
                                theme,
                                model::setTheme,
                                content
                            )

                        state.groupFormOpen ->
                            GroupForm(state, model::closeGroupForm, model::loadMembers, model::saveGroup, content)

                        selectedGroup != null && state.expenseFormOpen ->
                            ExpenseForm(
                                selectedGroup, state.editedExpense, state, model::closeExpenseForm,
                                model::saveExpense, model::deleteExpense, content
                            )

                        selectedGroup != null && state.settlementOpen ->
                            SettlementScreen(
                                selectedGroup, state, model::closeSettlement,
                                model::loadSettlement, model::settleGroup, content
                            )

                        selectedGroup != null ->
                            GroupScreen(
                                selectedGroup, state, model::reloadGroup, model::closeGroup,
                                model::openExpenseForm, model::openSettlement, model::openGroupForm,
                                model::deleteGroup, content
                            )

                        state.signedIn ->
                            GroupsScreen(
                                state, groupListState, model::openGroup, model::openGroupForm,
                                model::openAccountPage, model::reload, model::logout, content
                            )

                        else -> LoginScreen(state, model::login, model::openAuthPage, ::openBrowser, content)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent) {
        val uri = intent.data ?: return
        val backend = Uri.parse(BuildConfig.BACKEND_URL)
        if (intent.action != Intent.ACTION_VIEW || uri.scheme != backend.scheme ||
            uri.host != backend.host || uri.port != backend.port || !uri.isHierarchical
        ) return
        if (uri.path == "/mobile-auth/complete") {
            val state = uri.getQueryParameter("state")?.takeIf { it.length == 43 } ?: return
            val code = uri.getQueryParameter("code")?.takeIf { it.length == 43 }
            val enrolled = uri.getQueryParameter("enrolled") == "true"
            if (code != null || enrolled) model.openLink(AppLink.MobileSignIn(state, code, enrolled))
            return
        }
        val token = uri.getQueryParameter("token")?.takeIf { it.isNotBlank() && it.length <= 2048 }
        val page = when (uri.path) {
            "/confirm-email" -> AuthPage.CONFIRM_EMAIL
            "/reset-password" -> AuthPage.RESET_PASSWORD
            "/set-password" -> AuthPage.SET_PASSWORD
            else -> null
        }
        if (page != null) {
            if (token != null) model.openLink(AppLink.Email(page, token))
        } else if (uri.pathSegments.firstOrNull() == "groups" &&
            (uri.pathSegments.size == 2 || (uri.pathSegments.size == 3 && uri.pathSegments[2] == "expenses"))
        ) {
            val id = uri.pathSegments[1].toLongOrNull()?.takeIf { it > 0 } ?: return
            model.openLink(if (token != null) AppLink.SharedGroup(id, token) else AppLink.MemberGroup(id))
        }
    }

    private fun openBrowser(mode: String) {
        val url = model.beginBrowserSignIn(mode) ?: return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(
                this,
                "Brak przeglądarki do dokończenia operacji.",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }
}

@Composable
private fun LoginScreen(
    state: ScreenState,
    onLogin: (String, String) -> Unit,
    onAuthPage: (AuthPage) -> Unit,
    onBrowserSignIn: (String) -> Unit,
    modifier: Modifier,
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("KomornikGPT", style = MaterialTheme.typography.headlineLarge)
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("E-mail") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                enabled = !state.busy,
                singleLine = true,
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Hasło") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                enabled = !state.busy,
                singleLine = true,
            )
            Button(
                onClick = { onLogin(email, password) },
                enabled = !state.busy && email.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Zaloguj się") }
            TextButton(onClick = { onAuthPage(AuthPage.REGISTER) }, enabled = !state.busy) { Text("Załóż konto") }
            TextButton(
                onClick = { onAuthPage(AuthPage.FORGOT_PASSWORD) },
                enabled = !state.busy
            ) { Text("Nie pamiętam hasła") }
            if (BuildConfig.BACKEND_URL.startsWith("https://")) {
                for ((mode, label) in listOf(
                    "google" to "Google", "github" to "GitHub", "facebook" to "Facebook",
                    "passkey" to "Klucz dostępu"
                )) {
                    TextButton(onClick = { onBrowserSignIn(mode) }, enabled = !state.busy) { Text(label) }
                }
            }
            RequestStatus(state)
        }
    }
}

@Composable
private fun GroupsScreen(
    state: ScreenState,
    listState: LazyListState,
    onOpen: (Group) -> Unit,
    onCreate: () -> Unit,
    onAccountPage: (AccountPage) -> Unit,
    onReload: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Moje grupy", style = MaterialTheme.typography.headlineMedium)
            TextButton(onClick = onLogout, enabled = !state.busy) { Text("Wyloguj") }
        }
        TextButton(onClick = onReload, enabled = !state.busy) { Text("Odśwież") }
        Row {
            TextButton(
                onClick = { onAccountPage(AccountPage.EXPENSES) },
                enabled = !state.busy
            ) { Text("Moje wydatki") }
            TextButton(onClick = { onAccountPage(AccountPage.PROFILE) }, enabled = !state.busy) { Text("Profil") }
        }
        Button(onClick = onCreate, enabled = !state.busy) { Text("Nowa grupa") }
        RequestStatus(state)

        val groups = state.groups.orEmpty()
        if (state.groups?.isEmpty() == true) {
            Text("Nie należysz jeszcze do żadnej grupy.")
        }
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(groups, key = { it.id }) { group ->
                Card(onClick = { onOpen(group) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(group.name, style = MaterialTheme.typography.titleLarge)
                        if (group.description.isNotBlank()) Text(group.description)
                        Text(
                            listOf("Liczba członków: ${group.members.size}", group.currency)
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RequestStatus(state: ScreenState) {
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    state.notice?.let { Text(it) }
}
