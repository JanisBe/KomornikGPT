package com.janis.komornikgpt.android

internal class AccountActions(private val session: MainViewModel) {
    private val api get() = session.api
    private val mutableState get() = session.mutableState
    private fun runRequest(block: suspend () -> Unit) = session.runRequest(action = block)

    fun openAccountPage(page: AccountPage) {
        val current = mutableState.value
        if (current.busy) return
        mutableState.value = current.copy(accountPage = page, notice = null)
        reloadAccountPage()
    }

    fun closeAccountPage() {
        val current = mutableState.value
        if (current.busy) return
        mutableState.value = current.copy(accountPage = null, error = null, notice = null)
    }

    fun reloadAccountPage() = runRequest {
        val current = mutableState.value
        when (current.accountPage) {
            AccountPage.EXPENSES -> current.userId?.let {
                mutableState.value = mutableState.value.copy(myExpenses = api.myExpenses(it))
            }

            AccountPage.PROFILE -> {
                mutableState.value = mutableState.value.copy(profile = api.profile())
                mutableState.value = mutableState.value.copy(passkeys = api.passkeys())
            }

            null -> Unit
        }
    }

    fun saveProfile(profile: Profile, currentPassword: String, newPassword: String) = runRequest {
        val saved = api.updateProfile(profile, currentPassword, newPassword)
        mutableState.value = mutableState.value.copy(profile = saved, notice = "Profil został zapisany.")
    }

    fun setInitialPassword(password: String) = runRequest {
        api.setInitialPassword(password)
        val current = mutableState.value
        mutableState.value = current.copy(
            profile = current.profile?.copy(requiresPasswordSetup = false),
            notice = "Hasło zostało ustawione."
        )
    }

    fun deletePasskey(id: Long) = runRequest {
        api.deletePasskey(id)
        val current = mutableState.value
        mutableState.value = current.copy(passkeys = current.passkeys?.filterNot { it.id == id })
    }
}
