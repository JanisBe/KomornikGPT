package com.janis.komornikgpt.android

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
internal fun AuthScreen(
    page: AuthPage,
    state: ScreenState,
    model: MainViewModel,
    modifier: Modifier,
) {
    val enabled = !state.busy
    var email by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var surname by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val emailValid = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenToolbar(
            when (page) {
                AuthPage.REGISTER -> "Załóż konto"
                AuthPage.FORGOT_PASSWORD -> "Odzyskaj hasło"
                AuthPage.RESET_PASSWORD -> "Zmień zapomniane hasło"
                AuthPage.SET_PASSWORD -> "Ustaw hasło"
                AuthPage.CONFIRM_EMAIL -> "Potwierdź adres e-mail"
            },
            onBack = { model.openAuthPage(null) },
            backEnabled = enabled,
        )
        RequestStatus(state)
        when (page) {
            AuthPage.REGISTER -> {
                OutlinedTextField(
                    username, { username = it }, Modifier.fillMaxWidth(),
                    label = { Text("Nazwa użytkownika") }, enabled = enabled, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    email, { email = it }, Modifier.fillMaxWidth(),
                    label = { Text("E-mail") }, enabled = enabled, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth(),
                    label = { Text("Imię") }, enabled = enabled, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    surname, { surname = it }, Modifier.fillMaxWidth(),
                    label = { Text("Nazwisko") }, enabled = enabled, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                SecretField("Hasło", password, enabled) { password = it }
                SecretField("Powtórz hasło", repeat, enabled) { repeat = it }
                Button(
                    onClick = { model.register(username.trim(), email.trim(), name.trim(), surname.trim(), password) },
                    enabled = enabled && emailValid && username.isNotBlank() && name.isNotBlank() &&
                            surname.isNotBlank() && password.length >= 4 && password == repeat
                ) { Text("Zarejestruj się") }
            }

            AuthPage.FORGOT_PASSWORD -> {
                OutlinedTextField(
                    email, { email = it }, Modifier.fillMaxWidth(),
                    label = { Text("E-mail") }, enabled = enabled
                )
                Button(onClick = { model.forgotPassword(email.trim()) }, enabled = enabled && emailValid) {
                    Text("Wyślij link")
                }
            }

            AuthPage.CONFIRM_EMAIL -> {
                Button(onClick = { model.finishEmailFlow("") }, enabled = enabled) { Text("Potwierdź i zaloguj") }
            }

            AuthPage.RESET_PASSWORD, AuthPage.SET_PASSWORD -> {
                SecretField("Nowe hasło", password, enabled) { password = it }
                SecretField("Powtórz nowe hasło", repeat, enabled) { repeat = it }
                Button(
                    onClick = { model.finishEmailFlow(password) },
                    enabled = enabled && password.length >= 4 && password == repeat
                ) { Text("Zapisz hasło") }
            }
        }
    }
}
