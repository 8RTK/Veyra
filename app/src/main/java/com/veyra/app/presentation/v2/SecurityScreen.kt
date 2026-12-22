package com.veyra.app.presentation.v2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veyra.app.R
import com.veyra.app.presentation.bank.BankPanel
import com.veyra.app.presentation.bank.SectionHeader

@Composable
private fun SecretField(
    label: String,
    value: String,
    enabled: Boolean,
    pin: Boolean = false,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        change,
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions =
            KeyboardOptions(
                keyboardType = if (pin) KeyboardType.NumberPassword else KeyboardType.Password
            ),
    )
}

@Composable
fun SecurityScreen(model: PinViewModel, back: () -> Unit) {
    val s by model.state.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("Mój telefon") }
    var reset by remember { mutableStateOf(false) }
    var revoke by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { model.status() }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionHeader("Bezpieczeństwo", back)
        BankPanel(highlight = true) {
            Text(
                if (s.bound) "PIN jest przypisany do tego urządzenia."
                else "Włącz szybkie logowanie na tym urządzeniu."
            )
            Text(stringResource(R.string.pin_help))
        }
        s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        s.message?.let { Text(it) }
        if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        OutlinedTextField(
            name,
            { name = it },
            label = { Text(stringResource(R.string.device_name)) },
            enabled = !s.busy,
            modifier = Modifier.fillMaxWidth(),
        )
        SecretField("Hasło konta", password, !s.busy) { password = it }
        SecretField("Nowy PIN", pin, !s.busy, true) { pin = it }
        SecretField("Powtórz PIN", again, !s.busy, true) { again = it }
        Button(
            {
                model.configure(name, password, pin, again, s.bound)
                password = ""
                pin = ""
                again = ""
            },
            enabled = !s.busy,
        ) {
            Text(if (s.bound) "Zmień PIN" else "Włącz PIN")
        }
        Text(stringResource(R.string.linked_devices), style = MaterialTheme.typography.titleLarge)
        s.lockedUntil?.let { Text("Blokada prób konta do: $it") }
        OutlinedButton(model::status, enabled = !s.busy) {
            Text(stringResource(R.string.refresh_devices))
        }
        s.devices.forEach { d ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(d.name, style = MaterialTheme.typography.titleMedium)
                    Text(if (d.active) "Aktywne • ważne do ${d.expires_at}" else "Nieaktywne")
                    d.locked_until?.let { Text("Blokada do: $it") }
                    if (d.active)
                        TextButton({ revoke = d.id }, enabled = !s.busy) {
                            Text(stringResource(R.string.revoke_device))
                        }
                }
            }
        }
        OutlinedButton({ reset = true }, enabled = !s.busy) {
            Text(stringResource(R.string.reset_devices))
        }
    }
    if (reset)
        AlertDialog(
            onDismissRequest = {
                reset = false
                password = ""
            },
            title = { Text(stringResource(R.string.confirm_revoke_all)) },
            text = { SecretField("Hasło konta", password, !s.busy) { password = it } },
            confirmButton = {
                TextButton({
                    model.reset(password)
                    password = ""
                    reset = false
                }) {
                    Text(stringResource(R.string.revoke_all))
                }
            },
            dismissButton = {
                TextButton({
                    reset = false
                    password = ""
                }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    revoke?.let { id ->
        AlertDialog(
            onDismissRequest = { revoke = null },
            title = { Text(stringResource(R.string.confirm_revoke_device)) },
            text = { Text(stringResource(R.string.revoke_warning)) },
            confirmButton = {
                TextButton({
                    model.revoke(id)
                    revoke = null
                }) {
                    Text(stringResource(R.string.revoke))
                }
            },
            dismissButton = {
                TextButton({ revoke = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
