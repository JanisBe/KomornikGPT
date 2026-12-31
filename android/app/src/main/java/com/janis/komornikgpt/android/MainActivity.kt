package com.janis.komornikgpt.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.credentials.CredentialManager
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

class MainActivity : ComponentActivity() {
    private val history by viewModels<HistoryViewModel>()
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
            val activeGroups = groups.filterNot { state.styles[it.id]?.optBoolean("archived") == true }
            var page by rememberSaveable(state.userId) { mutableStateOf(Page.HOME) }
            val navigate: (Page) -> Unit = { target ->
                if (!state.busy)
                    when (target) {
                        Page.ADD ->
                            if (activeGroups.isEmpty()) {
                                model.group.showGroups()
                                page = Page.GROUPS
                            } else if (activeGroups.size == 1)
                                model.expense.startExpenseInGroup(activeGroups.single())
                            else chooseExpenseGroup = true

                        Page.PROFILE -> model.account.openAccountPage(AccountPage.PROFILE)
                        else -> {
                            model.group.showGroups()
                            page = target
                        }
                    }
            }
            val showHeader =
                state.signedIn &&
                        state.authPage == null &&
                        state.sharedLink == null &&
                        !state.groupFormOpen &&
                        !state.expenseFormOpen
            BackHandler(
                enabled =
                    page != Page.HOME ||
                            selectedGroup != null ||
                            state.groupFormOpen ||
                            state.accountPage != null ||
                            state.authPage != null ||
                            state.sharedLink != null
            ) {
                when {
                    state.authPage != null -> model.openAuthPage(null)
                    state.sharedLink != null -> model.closeSharedGroup()
                    state.accountPage != null -> model.account.closeAccountPage()
                    state.groupFormOpen -> model.group.closeGroupForm()
                    state.expenseFormOpen -> model.expense.closeExpenseForm()
                    state.settlementOpen -> model.settlement.closeSettlement()
                    selectedGroup != null -> model.group.closeGroup()
                    else -> page = Page.HOME
                }
            }
            val dark =
                theme == ThemeMode.DARK || (theme == ThemeMode.SYSTEM && isSystemInDarkTheme())
            HybridTheme(dark) {
                if (!BuildConfig.DEBUG) ApkUpdatePrompt()
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalWorkspace provides model.workspace
                ) {
                    Scaffold(
                        bottomBar = {
                            if (showHeader)
                                Navigation(
                                    when {
                                        state.accountPage == AccountPage.PROFILE -> Page.PROFILE
                                        selectedGroup != null -> Page.GROUPS
                                        else -> page
                                    },
                                    !state.busy,
                                ) { target ->
                                    if (
                                        target == Page.ADD &&
                                        selectedGroup != null &&
                                        state.accountPage == null
                                    ) {
                                        if (state.settlementOpen)
                                            model.expense.startExpenseInGroup(selectedGroup)
                                        else model.expense.openExpenseForm(null)
                                    } else navigate(target)
                                }
                        }
                    ) { insets ->
                        val content = Modifier.padding(insets).fillMaxSize().imePadding()
                        when {
                            state.authPage != null ->
                                AuthScreen(state.authPage!!, state, model, content)
                            state.sharedLink != null && selectedGroup == null ->
                                Column(content.padding(20.dp)) {
                                    TextButton(
                                        onClick = model::closeSharedGroup,
                                        enabled = !state.busy,
                                    ) {
                                        Text("Wróć")
                                    }
                                    RequestStatus(state)
                                    if (state.error != null)
                                        TextButton(onClick = model::reloadSharedGroup) {
                                            Text("Ponów")
                                        }
                                }

                            state.sharedLink != null && selectedGroup != null ->
                                GroupScreen(
                                    selectedGroup,
                                    state,
                                    model::reloadSharedGroup,
                                    model::closeSharedGroup,
                                    {},
                                    {},
                                    {},
                                    {},
                                    content,
                                    readOnly = true,
                                )

                            state.accountPage == AccountPage.EXPENSES ->
                                MyExpensesScreen(
                                    state,
                                    model.account::closeAccountPage,
                                    model.account::reloadAccountPage,
                                    model::openGroupFromExpenses,
                                    content,
                                )

                            state.accountPage == AccountPage.PROFILE ->
                                ProfileScreen(
                                    state,
                                    model.account::closeAccountPage,
                                    model.account::reloadAccountPage,
                                    model.account::saveProfile,
                                    model.account::setInitialPassword,
                                    model.account::deletePasskey,
                                    { openBrowser("enroll") },
                                    theme,
                                    model::setTheme,
                                    model::logout,
                                    { navigate(Page.RULES) },
                                    content,
                                )

                            state.groupFormOpen ->
                                GroupForm(
                                    state,
                                    model.group::closeGroupForm,
                                    model.group::loadMembers,
                                    model.group::saveGroup,
                                    content,
                                )

                            selectedGroup != null && state.expenseFormOpen ->
                                ExpenseForm(
                                    selectedGroup,
                                    state.editedExpense,
                                    state,
                                    model.expense::closeExpenseForm,
                                    model.expense::saveExpense,
                                    model.expense::deleteExpense,
                                    content,
                                )

                            selectedGroup != null && state.settlementOpen ->
                                SettlementScreen(
                                    selectedGroup,
                                    state,
                                    model.settlement::closeSettlement,
                                    model.settlement::loadSettlement,
                                    model.settlement::settleGroup,
                                    content,
                                )

                            selectedGroup != null ->
                                GroupScreen(
                                    selectedGroup,
                                    state,
                                    model.group::reloadGroup,
                                    model.group::closeGroup,
                                    model.expense::openExpenseForm,
                                    model.settlement::openSettlement,
                                    model.group::openGroupForm,
                                    model.group::deleteGroup,
                                    content,
                                )

                            state.signedIn && page != Page.GROUPS ->
                                WorkspaceScreen(page, state, content, model, history, navigate)

                            state.signedIn ->
                                GroupsScreen(
                                    state = state,
                                    listState = groupListState,
                                    onOpen = model.group::openGroup,
                                    onCreate = model.group::openGroupForm,
                                    onReload = model::reload,
                                    onAddExpense = model.expense::startExpenseInGroup,
                                    onSettlement = model.settlement::openSettlementFromList,
                                    onEdit = model.group::editGroupFromList,
                                    onDelete = model.group::deleteGroupFromList,
                                    onStyle = model.group::saveStyle,
                                    modifier = content,
                                )

                            else ->
                                LoginScreen(
                                    state,
                                    model::login,
                                    model::openAuthPage,
                                    ::openBrowser,
                                    ::openGoogleSignIn,
                                    ::openPasskeySignIn,
                                    content,
                                )
                        }
                    }
                }
                if (showHeader && chooseExpenseGroup) {
                    ExpenseGroupPicker(
                        activeGroups,
                        state.styles.filterValues { it.optBoolean("pinned") }.keys,
                        onDismiss = { chooseExpenseGroup = false },
                        onSelect = { group, input ->
                            chooseExpenseGroup = false
                            model.expense.startQuickEntry(group, input)
                        },
                    )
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
        val backend = BuildConfig.BACKEND_URL.toUri()
        if (
            intent.action != Intent.ACTION_VIEW ||
            uri.scheme != backend.scheme ||
            uri.host != backend.host ||
            uri.port != backend.port ||
            !uri.isHierarchical
        )
            return
        if (uri.path == "/mobile-auth/complete") {
            val state = uri.getQueryParameter("state")?.takeIf { it.length == 43 } ?: return
            val code = uri.getQueryParameter("code")?.takeIf { it.length == 43 }
            val enrolled = uri.getQueryParameter("enrolled") == "true"
            if (code != null || enrolled)
                model.openLink(AppLink.MobileSignIn(state, code, enrolled))
            return
        }
        val token = uri.getQueryParameter("token")?.takeIf { it.isNotBlank() && it.length <= 2048 }
        val page =
            when (uri.path) {
                "/confirm-email" -> AuthPage.CONFIRM_EMAIL
                "/reset-password" -> AuthPage.RESET_PASSWORD
                "/set-password" -> AuthPage.SET_PASSWORD
                else -> null
            }
        if (page != null) {
            if (token != null) model.openLink(AppLink.Email(page, token))
        } else if (
            uri.pathSegments.firstOrNull() == "groups" &&
            (uri.pathSegments.size == 2 ||
                    (uri.pathSegments.size == 3 && uri.pathSegments[2] == "expenses"))
        ) {
            val id = uri.pathSegments[1].toLongOrNull()?.takeIf { it > 0 } ?: return
            model.openLink(
                if (token != null) AppLink.SharedGroup(id, token) else AppLink.MemberGroup(id)
            )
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
                android.widget.Toast.LENGTH_LONG,
            )
                .show()
        }
    }

    private fun openPasskeySignIn() =
        model.passkeySignIn(lifecycleScope) { options ->
            try {
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(GetPublicKeyCredentialOption(options))
                    .build()
                val credential = CredentialManager.create(this).getCredential(this, request).credential
                (credential as? PublicKeyCredential)?.authenticationResponseJson
            } catch (_: GetCredentialCancellationException) {
                null
            } catch (_: androidx.credentials.exceptions.NoCredentialException) {
                model.showError(null, "Nie znaleziono klucza. Zaloguj się hasłem i dodaj klucz w profilu.")
                null
            } catch (_: GetCredentialException) {
                model.showError(null, "Klucz niedostępny. Spróbuj logowania w przeglądarce.")
                null
            }
        }

    private fun openGoogleSignIn() =
        model.googleSignIn(lifecycleScope) { challenge ->
            val option =
                GetSignInWithGoogleOption.Builder(challenge.clientId)
                    .setNonce(challenge.nonce)
                    .build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            try {
                val credential =
                    CredentialManager.create(this).getCredential(this, request).credential
                if (
                    credential is CustomCredential &&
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
            } catch (_: androidx.credentials.exceptions.NoCredentialException) {
                model.showGoogleAccountMissing()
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
private fun ExpenseGroupPicker(
    groups: List<Group>,
    pinned: Set<Long>,
    onDismiss: () -> Unit,
    onSelect: (Group, String) -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    val match = quickGroup(input, groups, pinned)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wybierz grupę") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item {
                    OutlinedTextField(
                        input,
                        { input = it },
                        label = { Text("Szybki wpis (opcjonalnie)") },
                        placeholder = { Text("Biedronka 100") },
                    )
                    if (match != null) {
                        Text("Wydatek trafi do grupy „${match.name}”.")
                        if (input.isNotBlank())
                            TextButton({ onSelect(match, input) }) { Text("Uzupełnij formularz") }
                    } else {
                        Text("Wpisz nazwę grupy na początku lub wybierz grupę poniżej.")
                    }
                }
                items(groups, key = { it.id }) { group ->
                    ListItem(modifier = Modifier.clickable { onSelect(group, input) }) {
                        Text(group.name)
                    }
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
    onPasskeySignIn: () -> Unit,
    modifier: Modifier,
) {
    val secure = BuildConfig.BACKEND_URL.startsWith("https://")
    val nativePasskeys = android.os.Build.VERSION.SDK_INT >= 28
    val shape = RoundedCornerShape(16.dp)
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.padding(bottom = 6.dp)) {
                Text(
                    stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Zaloguj się, aby zarządzać wspólnymi wydatkami.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                shape = shape,
                value = email,
                onValueChange = { email = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("E-mail") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                enabled = !state.busy,
                singleLine = true,
            )
            OutlinedTextField(
                shape = shape,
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
            ) {
                Text("Zaloguj się")
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { onAuthPage(AuthPage.REGISTER) }, enabled = !state.busy) {
                    Text("Załóż konto")
                }
                TextButton(
                    onClick = { onAuthPage(AuthPage.FORGOT_PASSWORD) },
                    enabled = !state.busy,
                ) {
                    Text("Nie pamiętam hasła")
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HorizontalDivider(Modifier.weight(1f))
                    Text("lub zaloguj się przez", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((mode, label, logo) in
                    listOf(
                        Triple("google", "Google", R.drawable.ic_oauth_google),
                        Triple("facebook", "Facebook", R.drawable.ic_oauth_facebook),
                        Triple("github", "GitHub", R.drawable.ic_oauth_github),
                    )) {
                        OutlinedButton(
                            onClick = {
                                if (mode == "google") onGoogleSignIn() else onBrowserSignIn(mode)
                            },
                            shape = shape,
                            enabled = secure && !state.busy,
                            colors = ButtonDefaults.outlinedButtonColors(
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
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
                                    tint =
                                        if (mode == "github" || !secure || state.busy)
                                            LocalContentColor.current
                                        else Color.Unspecified,
                                )
                                Text(label, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                androidx.compose.material3.FilledTonalButton(
                    onClick = { if (nativePasskeys) onPasskeySignIn() else onBrowserSignIn("passkey") },
                    enabled = secure && !state.busy,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    shape = shape,
                ) {
                    Icon(painterResource(R.drawable.ic_fingerprint), contentDescription = null)
                    Text("Zaloguj kluczem dostępu", Modifier.padding(start = 10.dp))
                }
                Text(
                    if (!secure) "Wersja lokalna HTTP • Dostępne jest logowanie e-mailem. Pozostałe metody wymagają HTTPS."
                    else "Potwierdź dostęp odciskiem palca, twarzą lub kodem blokady urządzenia.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (secure && nativePasskeys) {
                    TextButton({ onBrowserSignIn("passkey") }, enabled = !state.busy) {
                        Text("Użyj klucza w przeglądarce")
                    }
                }
            }
            RequestStatus(state)
        }
    }
}

@Composable
internal fun RequestStatus(state: ScreenState) {
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    state.notice?.let { Text(it) }
}
