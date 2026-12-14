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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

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
            var chooseExpenseGroup by rememberSaveable { mutableStateOf(false) }
            val groups = state.groups.orEmpty()
            val showHeader = state.signedIn && state.authPage == null && state.sharedLink == null &&
                    !state.groupFormOpen && !state.expenseFormOpen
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
                if (!BuildConfig.DEBUG) ApkUpdatePrompt()
                Scaffold(topBar = {
                    if (showHeader) {
                        ExpenseAppHeader(
                            canAdd = !state.busy && (selectedGroup != null || groups.isNotEmpty()),
                            enabled = !state.busy,
                            onAdd = {
                                when {
                                    selectedGroup != null && state.accountPage == null -> {
                                        if (!state.settlementOpen && state.expenses != null) model.openExpenseForm(null)
                                        else model.startExpenseInGroup(selectedGroup)
                                    }

                                    groups.size == 1 -> model.startExpenseInGroup(groups.single())
                                    groups.size > 1 -> chooseExpenseGroup = true
                                }
                            },
                            onGroups = model::showGroups,
                            onProfile = {
                                if (state.accountPage != AccountPage.PROFILE) model.openAccountPage(AccountPage.PROFILE)
                            },
                        )
                    }
                }) { insets ->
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
                                model::logout,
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
                                state = state,
                                listState = groupListState,
                                onOpen = model::openGroup,
                                onCreate = model::openGroupForm,
                                onAccountPage = model::openAccountPage,
                                onReload = model::reload,
                                onAddExpense = model::startExpenseInGroup,
                                onSettlement = model::openSettlementFromList,
                                onEdit = model::editGroupFromList,
                                onDelete = model::deleteGroupFromList,
                                modifier = content,
                            )

                        else -> LoginScreen(
                            state,
                            model::login,
                            model::openAuthPage,
                            ::openBrowser,
                            ::openGoogleSignIn,
                            content
                        )
                    }
                }
                if (showHeader && chooseExpenseGroup) {
                    ExpenseGroupPicker(groups, onDismiss = { chooseExpenseGroup = false }, onSelect = {
                        chooseExpenseGroup = false
                        model.startExpenseInGroup(it)
                    })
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

    private fun openGoogleSignIn() = model.googleSignIn(lifecycleScope) { challenge ->
        val option = GetSignInWithGoogleOption.Builder(challenge.clientId).setNonce(challenge.nonce).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        try {
            val credential = CredentialManager.create(this).getCredential(this, request).credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                GoogleIdTokenCredential.createFrom(credential.data).idToken
            } else {
                model.showGoogleSignInError()
                null
            }
        } catch (_: GetCredentialCancellationException) {
            model.showGoogleSignInIncomplete()
            null
        } catch (_: GetCredentialException) {
            model.showGoogleSignInError()
            null
        } catch (_: GoogleIdTokenParsingException) {
            model.showGoogleSignInError()
            null
        }
    }
}

@Composable
private fun ExpenseAppHeader(
    canAdd: Boolean,
    enabled: Boolean,
    onAdd: () -> Unit,
    onGroups: () -> Unit,
    onProfile: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onAdd,
                enabled = canAdd,
                modifier = Modifier.weight(1f, fill = false).heightIn(min = 48.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(20.dp))
                Text("Dodaj wydatek", Modifier.padding(start = 8.dp))
            }
            Row {
                ToolbarAction(R.drawable.ic_groups, "Moje grupy", onGroups, enabled)
                ToolbarAction(R.drawable.ic_profile, "Profil", onProfile, enabled)
            }
        }
    }
}

@Composable
private fun ExpenseGroupPicker(groups: List<Group>, onDismiss: () -> Unit, onSelect: (Group) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wybierz grupę") },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(groups, key = { it.id }) { group ->
                    ListItem(
                        headlineContent = { Text(group.name) },
                        modifier = Modifier.clickable { onSelect(group) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

@Composable
private fun LoginScreen(
    state: ScreenState,
    onLogin: (String, String) -> Unit,
    onAuthPage: (AuthPage) -> Unit,
    onBrowserSignIn: (String) -> Unit,
    onGoogleSignIn: () -> Unit,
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
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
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
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { onAuthPage(AuthPage.REGISTER) }, enabled = !state.busy) {
                    Text("Załóż konto")
                }
                TextButton(onClick = { onAuthPage(AuthPage.FORGOT_PASSWORD) }, enabled = !state.busy) {
                    Text("Nie pamiętam hasła")
                }
            }
            if (BuildConfig.BACKEND_URL.startsWith("https://")) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HorizontalDivider(Modifier.weight(1f))
                    Text("lub zaloguj się przez", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((mode, label, logo) in listOf(
                        Triple("google", "Google", R.drawable.ic_oauth_google),
                        Triple("facebook", "Facebook", R.drawable.ic_oauth_facebook),
                        Triple("github", "GitHub", R.drawable.ic_oauth_github),
                    )) {
                        OutlinedButton(
                            onClick = { if (mode == "google") onGoogleSignIn() else onBrowserSignIn(mode) },
                            enabled = !state.busy,
                            modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    painter = painterResource(logo),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = if (mode == "github" || state.busy) LocalContentColor.current else Color.Unspecified,
                                )
                                Text(label, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onBrowserSignIn("passkey") },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Zaloguj kluczem dostępu") }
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
    onAddExpense: (Group) -> Unit,
    onSettlement: (Group) -> Unit,
    onEdit: (Group) -> Unit,
    onDelete: (Group) -> Unit,
    modifier: Modifier,
) {
    Column(modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenToolbar("Moje grupy") {
            ToolbarAction(R.drawable.ic_refresh, "Odśwież", onReload, !state.busy)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCreate, enabled = !state.busy) { Text("Nowa grupa") }
            FilledTonalButton(
                onClick = { onAccountPage(AccountPage.EXPENSES) },
                enabled = !state.busy
            ) { Text("Moje wydatki") }
        }
        RequestStatus(state)

        val groups = state.groups.orEmpty()
        if (state.groups?.isEmpty() == true) {
            Text("Utwórz grupę, żeby dodać pierwszy wydatek.")
        }
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(groups, key = { it.id }) { group ->
                var menuOpen by remember { mutableStateOf(false) }
                var confirmDelete by rememberSaveable { mutableStateOf(false) }
                val canManage = state.userId != null && state.userId == group.ownerId
                Card(onClick = { onOpen(group) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            group.name, Modifier.weight(1f).padding(vertical = 10.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        ToolbarAction(R.drawable.ic_add, "Dodaj wydatek", { onAddExpense(group) }, !state.busy)
                        ToolbarAction(R.drawable.ic_settlement, "Rozliczenia", { onSettlement(group) }, !state.busy)
                        Box {
                            ToolbarAction(R.drawable.ic_more_vertical, "Opcje grupy", { menuOpen = true }, !state.busy)
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Edytuj grupę") }, enabled = canManage && !state.busy, onClick = {
                                    menuOpen = false
                                    onEdit(group)
                                })
                                DropdownMenuItem(
                                    text = { Text("Usuń grupę") },
                                    enabled = canManage && !state.busy,
                                    colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error),
                                    onClick = {
                                        menuOpen = false
                                        confirmDelete = true
                                    },
                                )
                            }
                        }
                    }
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (group.description.isNotBlank()) Text(group.description)
                        Text(
                            listOf("Liczba członków: ${group.members.size}", group.currency)
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (confirmDelete && canManage) {
                    GroupDeleteDialog(group.name, { confirmDelete = false }, { onDelete(group) })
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
