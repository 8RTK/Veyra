package com.veyra.app.presentation.bank

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import com.veyra.app.presentation.auth.*

@Composable
internal fun AuthForm(
    registration: Boolean,
    model: AuthFormViewModel,
    expired: Boolean,
    switch: () -> Unit,
    back: () -> Unit,
    testLogin: (() -> Unit)? = null,
) {
    val state by model.state.collectAsStateWithLifecycle()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var pinCode by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val submit = {
        focus.clearFocus()
        model.submit(email, password, pinCode, confirmation)
        password = ""
    }
    BankPage {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Brand()
            TextButton(back, enabled = !state.loading) { Text("Wróć") }
        }
        Text(
            if (registration) "Rejestracja" else "Logowanie",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.SemiBold,
        )
        if (expired)
            Text("Sesja wygasła. Zaloguj się ponownie.", color = MaterialTheme.colorScheme.primary)
        if (state.complete && registration) {
            Text(
                "Konto utworzone. Możesz teraz się zalogować.",
                color = MaterialTheme.colorScheme.primary,
            )
            PrimaryAction("Przejdź do logowania", onClick = switch)
        } else {
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedTextField(
                        email,
                        { email = it },
                        Modifier.fillMaxWidth(),
                        enabled = !state.loading,
                        singleLine = true,
                        label = { Text("Adres email") },
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next,
                            ),
                    )
                    OutlinedTextField(
                        password,
                        { password = it },
                        Modifier.fillMaxWidth(),
                        enabled = !state.loading,
                        singleLine = true,
                        label = { Text("Hasło") },
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        visualTransformation =
                            if (visible) VisualTransformation.None
                            else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton({ visible = !visible }) {
                                Text(if (visible) "Ukryj" else "Pokaż")
                            }
                        },
                    )
                    if (registration) {
                        PinEntry("PIN urządzenia", pinCode, !state.loading) { pinCode = it }
                        PinEntry("Powtórz PIN", confirmation, !state.loading) { confirmation = it }
                        Text(
                            "Wybierz 6 cyfr do logowania na tym telefonie.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (registration)
                        Text(
                            "Hasło powinno mieć od 12 do 128 znaków.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    PrimaryAction(
                        if (state.loading) "Proszę czekać…"
                        else if (registration) "Utwórz konto" else "Zaloguj się",
                        enabled = !state.loading,
                        onClick = submit,
                    )
                }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(switch, enabled = !state.loading) {
                    Text(
                        if (registration) "Masz już konto? Zaloguj się"
                        else "Nie masz konta? Utwórz konto"
                    )
                }
                if (testLogin != null) {
                    TextButton(
                        onClick = {
                            password = ""
                            focus.clearFocus()
                            testLogin()
                        },
                        enabled = !state.loading,
                        colors =
                            ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                    ) {
                        Text(
                            "Zaloguj na konto testowe",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinEntry(label: String, value: String, enabled: Boolean, update: (String) -> Unit) {
    OutlinedTextField(
        value,
        { if (it.length <= 6 && it.all { digit -> digit in '0'..'9' }) update(it) },
        Modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        shape = RoundedCornerShape(14.dp),
    )
}
