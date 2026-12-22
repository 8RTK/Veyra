package com.veyra.app.presentation.bank

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veyra.app.R
import com.veyra.app.presentation.auth.AuthFormViewModel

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
            TextButton(back, enabled = !state.loading) { Text(stringResource(R.string.back)) }
        }
        Text(
            if (registration) stringResource(R.string.register_title)
            else stringResource(R.string.login_title),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.SemiBold,
        )
        if (expired)
            Text(
                stringResource(R.string.session_expired),
                color = MaterialTheme.colorScheme.primary,
            )
        if (state.complete && registration) {
            Text(
                stringResource(R.string.registration_success),
                color = MaterialTheme.colorScheme.primary,
            )
            PrimaryAction(stringResource(R.string.go_to_login), onClick = switch)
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
                        label = { Text(stringResource(R.string.email)) },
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
                        label = { Text(stringResource(R.string.password)) },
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
                                Text(
                                    if (visible) stringResource(R.string.hide)
                                    else stringResource(R.string.show)
                                )
                            }
                        },
                    )
                    if (registration) {
                        PinEntry(stringResource(R.string.device_pin), pinCode, !state.loading) {
                            pinCode = it
                        }
                        PinEntry(
                            stringResource(R.string.repeat_pin),
                            confirmation,
                            !state.loading,
                        ) {
                            confirmation = it
                        }
                        Text(
                            stringResource(R.string.pin_hint),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (registration)
                        Text(
                            stringResource(R.string.password_hint),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    PrimaryAction(
                        if (state.loading) stringResource(R.string.please_wait)
                        else if (registration) stringResource(R.string.create_account)
                        else stringResource(R.string.sign_in),
                        enabled = !state.loading,
                        onClick = submit,
                    )
                }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(switch, enabled = !state.loading) {
                    Text(
                        if (registration) stringResource(R.string.existing_account)
                        else stringResource(R.string.need_account)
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
                            stringResource(R.string.demo_login),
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
