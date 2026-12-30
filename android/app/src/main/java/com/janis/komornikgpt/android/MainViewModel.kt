package com.janis.komornikgpt.android

import androidx.core.net.toUri
import androidx.core.content.edit
import android.app.Application
import android.net.Uri
import android.content.Context
import android.os.SystemClock
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONException

internal enum class AccountPage { EXPENSES, PROFILE }
internal enum class ThemeMode(val label: String) { SYSTEM("Systemowy"), LIGHT("Jasny"), DARK("Ciemny") }
internal enum class AuthPage { REGISTER, FORGOT_PASSWORD, RESET_PASSWORD, CONFIRM_EMAIL, SET_PASSWORD }

internal sealed interface AppLink {
    data class MemberGroup(val id: Long) : AppLink
    data class SharedGroup(val id: Long, val token: String) : AppLink
    data class Email(val page: AuthPage, val token: String) : AppLink
    data class MobileSignIn(val state: String, val code: String?, val enrolled: Boolean) : AppLink
}

private data class BrowserRequest(val state: String, val verifier: String, val expiresAt: Long, val enrollment: Boolean)

internal data class ScreenState(
    val signedIn: Boolean = false,
    val styles: Map<Long, org.json.JSONObject> = emptyMap(),
    val userId: Long? = null,
    val busy: Boolean = false,
    val groups: List<Group>? = null,
    val selectedGroup: Group? = null,
    val expenses: List<Expense>? = null,
    val quickEntry: String = "",
    val expenseFormOpen: Boolean = false,
    val editedExpense: Expense? = null,
    val settlementOpen: Boolean = false,
    val settlements: List<Settlement>? = null,
    val convertedToPln: Boolean = false,
    val groupFormOpen: Boolean = false,
    val availableMembers: List<Member>? = null,
    val accountPage: AccountPage? = null,
    val myExpenses: List<GroupExpenses>? = null,
    val profile: Profile? = null,
    val passkeys: List<Passkey>? = null,
    val notice: String? = null,
    val authPage: AuthPage? = null,
    val sharedLink: AppLink.SharedGroup? = null,
    val error: String? = null,
)

private const val HTTPS_ = "https://"

internal class MainViewModel(application: Application) : AndroidViewModel(application) {
    val preferences = application.getSharedPreferences("komornik_preferences", Context.MODE_PRIVATE)
    private val currentTheme = MutableStateFlow(
        ThemeMode.entries.firstOrNull { it.name == preferences.getString("theme", null) } ?: ThemeMode.SYSTEM,
    )
    val theme = currentTheme.asStateFlow()
    val api = KomornikApi(
        BuildConfig.BACKEND_URL,
        if (BuildConfig.BACKEND_URL.startsWith(HTTPS_)) SessionStorage(
            application,
            BuildConfig.BACKEND_URL
        ) else null,
    )
    val workspace = WorkspaceRepository(api, preferences) { mutableState.value.userId }
    val mutableState = MutableStateFlow(ScreenState())
    val state = mutableState.asStateFlow()
    val account = AccountActions(this)
    val group = GroupActions(this)
    val expense = ExpenseActions(this)
    val settlement = SettlementActions(this)
    private var emailToken: String? = null
    private var pendingLink: AppLink? = null
    private var groupAfterSignIn: Long? = null
    private var browserRequest: BrowserRequest? = null

    init {
        runRequest {
            api.restoreSession()?.let { signedIn(it) }
        }
    }

    fun login(email: String, password: String) = runRequest(login = true) {
        signedIn(api.login(email.trim(), password))
    }

    fun passkeySignIn(scope: CoroutineScope, selectCredential: suspend (String) -> String?) =
        runRequest(login = true, scope = scope) {
            if (!BuildConfig.BACKEND_URL.startsWith(HTTPS_)) return@runRequest
            val assertion = selectCredential(api.passkeyOptions()) ?: return@runRequest
            signedIn(api.authenticatePasskey(assertion))
        }

    fun googleSignIn(scope: CoroutineScope, selectCredential: suspend (GoogleChallenge) -> String?) =
        runRequest(login = true, scope = scope) {
            if (!BuildConfig.BACKEND_URL.startsWith(HTTPS_)) return@runRequest
            val verifier = randomSignInValue()
            val challenge = api.beginGoogleSignIn(signInChallenge(verifier))
            val token = selectCredential(challenge) ?: return@runRequest
            signedIn(api.googleSignIn(token, verifier))
        }

    fun showGoogleAccountMissing() {
        showError(null, "Brak dostępnego konta Google. Dodaj konto w ustawieniach telefonu lub zaloguj się e-mailem.")
    }

    fun showGoogleSignInError() {
        showError(
            null,
            "Nie udało się zalogować przez Google. Sprawdź konto Google na urządzeniu lub wybierz inną metodę."
        )
    }

    fun showGoogleSignInIncomplete() {
        mutableState.value = mutableState.value.copy(notice = "Logowanie przez Google nie zostało ukończone.")
    }

    private suspend fun signedIn(id: Long) {
        mutableState.value = ScreenState(signedIn = true, busy = true, userId = id)
        loadGroups()
        val groupId = groupAfterSignIn
        groupAfterSignIn = null
        if (groupId != null) loadMemberGroup(groupId)
    }

    fun openLink(link: AppLink) {
        val current = mutableState.value
        if (current.busy) {
            pendingLink = link
            return
        }
        when (link) {
            is AppLink.MemberGroup -> {
                if (current.signedIn) runRequest { loadMemberGroup(link.id) }
                else {
                    groupAfterSignIn = link.id
                    mutableState.value = ScreenState(notice = "Zaloguj się, aby otworzyć grupę.")
                }
            }

            is AppLink.SharedGroup -> {
                mutableState.value = current.copy(
                    sharedLink = link, selectedGroup = null, expenses = null,
                    accountPage = null, groupFormOpen = false, expenseFormOpen = false, settlementOpen = false,
                    authPage = null, error = null
                )
                reloadSharedGroup()
            }

            is AppLink.Email -> openAuthPage(link.page, link.token)
            is AppLink.MobileSignIn -> completeBrowserSignIn(link)
        }
    }

    private suspend fun loadMemberGroup(id: Long) {
        mutableState.value = mutableState.value.copy(
            sharedLink = null, selectedGroup = null, expenses = null,
            accountPage = null, groupFormOpen = false, expenseFormOpen = false, settlementOpen = false,
            authPage = null, error = null
        )
        val group = try {
            api.group(id)
        } catch (error: HttpError) {
            if (error.status != 404) throw error
            showError(null, "Grupa jest niedostępna lub została usunięta.")
            return
        }
        val expenses = api.expenses(id)
        mutableState.value = mutableState.value.copy(selectedGroup = group, expenses = expenses)
    }

    fun beginBrowserSignIn(mode: String): Uri? {
        val current = mutableState.value
        if (current.busy || !BuildConfig.BACKEND_URL.startsWith(HTTPS_)) return null
        if (mode == "enroll" && current.userId == null) return null
        val verifier = randomSignInValue()
        val state = randomSignInValue()
        browserRequest = BrowserRequest(state, verifier, SystemClock.elapsedRealtime() + 300_000, mode == "enroll")
        val url = BuildConfig.BACKEND_URL.toUri().buildUpon()
            .appendPath("mobile-auth").appendQueryParameter("mode", mode)
            .appendQueryParameter("state", state).appendQueryParameter("challenge", signInChallenge(verifier))
            .appendQueryParameter("package", BuildConfig.APPLICATION_ID)
        if (mode == "enroll") url.appendQueryParameter("userId", current.userId.toString())
        return url.build()
    }

    private fun randomSignInValue(): String = encodeSignInValue(ByteArray(32).also(SecureRandom()::nextBytes))

    private fun signInChallenge(verifier: String): String =
        encodeSignInValue(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    private fun encodeSignInValue(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE)

    private fun completeBrowserSignIn(link: AppLink.MobileSignIn) {
        val pending = browserRequest ?: return
        if (pending.state != link.state) return
        browserRequest = null
        if (pending.expiresAt < SystemClock.elapsedRealtime() || pending.enrollment != link.enrolled) {
            mutableState.value = mutableState.value.copy(error = "Upłynął czas operacji. Rozpocznij ją ponownie.")
            return
        }
        if (pending.enrollment) {
            account.reloadAccountPage()
        } else if (link.code != null) {
            runRequest(login = true) { signedIn(api.exchangeMobileCode(link.code, pending.verifier)) }
        }
    }

    fun reloadSharedGroup() = runRequest {
        val link = mutableState.value.sharedLink ?: return@runRequest
        val group = api.group(link.id, link.token)
        val expenses = api.expenses(link.id, link.token)
        mutableState.value = mutableState.value.copy(selectedGroup = group, expenses = expenses)
    }

    fun closeSharedGroup() {
        val current = mutableState.value
        if (current.busy) return
        mutableState.value = current.copy(sharedLink = null, selectedGroup = null, expenses = null, error = null)
    }

    fun openAuthPage(page: AuthPage?, token: String? = null) {
        val current = mutableState.value
        if (current.busy) return
        emailToken = token
        mutableState.value = current.copy(authPage = page, error = null, notice = null)
    }

    fun register(username: String, email: String, name: String, surname: String, password: String) = runRequest {
        api.register(username, email, name, surname, password)
        mutableState.value = mutableState.value.copy(
            authPage = null,
            notice = "Sprawdź pocztę i potwierdź adres e-mail."
        )
    }

    fun forgotPassword(email: String) = runRequest {
        api.forgotPassword(email)
        mutableState.value = mutableState.value.copy(
            authPage = null,
            notice = "Jeśli konto istnieje, otrzymasz e-mail z linkiem do zmiany hasła."
        )
    }

    fun finishEmailFlow(password: String) = runRequest {
        val page = mutableState.value.authPage ?: return@runRequest
        val token = emailToken ?: return@runRequest
        val id = api.finishEmailFlow(page, token, password)
        emailToken = null
        signedIn(id)
    }

    fun reload() = runRequest { loadGroups() }

    fun setTheme(theme: ThemeMode) {
        currentTheme.value = theme
        preferences.edit { putString("theme", theme.name) }
    }

    fun openGroupFromExpenses(group: Group) {
        if (mutableState.value.busy) return
        account.closeAccountPage()
        this.group.openGroup(group)
    }

    fun logout() = runRequest {
        api.logout()
        try {
            CredentialManager.create(getApplication<Application>()).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: ClearCredentialException) {
            // The Komornik session has already been closed.
        }
        mutableState.value = ScreenState()
    }

    private suspend fun loadGroups() {
        val groups = api.groups()
        mutableState.value = mutableState.value.copy(groups = groups)
        mutableState.value = mutableState.value.copy(styles = workspace.styles())
    }

    fun runRequest(login: Boolean = false, scope: CoroutineScope = viewModelScope, action: suspend () -> Unit) {
        if (mutableState.value.busy) return
        val groupId = mutableState.value.selectedGroup?.id
        mutableState.value = mutableState.value.copy(busy = true, error = null, notice = null)
        scope.launch {
            try {
                action()
            } catch (error: HttpError) {
                val current = mutableState.value
                mutableState.value = when {
                    error.status == 401 && current.signedIn && current.sharedLink == null && current.authPage == null ->
                        ScreenState(error = "Sesja wygasła. Zaloguj się ponownie.")

                    groupId != current.selectedGroup?.id -> current
                    login && !current.signedIn && error.status in listOf(400, 401, 403) ->
                        current.copy(error = "Logowanie odrzucone. Sprawdź dane konta.")

                    error.status == 403 -> current.copy(error = "Brak dostępu do tej operacji.")
                    error.status == 404 && (groupId != null || current.sharedLink != null) ->
                        current.copy(error = "Grupa jest niedostępna lub została usunięta.")

                    current.authPage != null && error.status in listOf(400, 404, 409) ->
                        current.copy(error = "Sprawdź dane formularza lub ważność linku.")

                    else -> current.copy(error = "Serwer zwrócił błąd (${error.status}). Spróbuj ponownie.")
                }
            } catch (_: IOException) {
                showError(groupId, "Nie udało się połączyć z serwerem.")
            } catch (_: JSONException) {
                showError(groupId, "Nie można odczytać odpowiedzi serwera.")
            } finally {
                mutableState.value = mutableState.value.copy(busy = false)
                val link = pendingLink
                pendingLink = null
                if (link != null) openLink(link)
            }
        }
    }

    fun showError(groupId: Long?, message: String) {
        val current = mutableState.value
        if (groupId == current.selectedGroup?.id) {
            mutableState.value = current.copy(error = message)
        }
    }
}
