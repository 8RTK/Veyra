package com.veyra.app.presentation.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veyra.app.R
import com.veyra.app.presentation.bank.Brand

@Composable
fun PinLoginPanel(model: PinViewModel, passwordLogin: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    PinKeypad(state, model::login, passwordLogin, model::forget)
}

@Composable
internal fun PinKeypad(
    state: PinState,
    login: (String) -> Unit,
    passwordLogin: () -> Unit,
    forget: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var confirmForget by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { code = "" }
    var legacyLength by remember { mutableStateOf<Int?>(null) }
    val requiredLength = state.pinLength ?: legacyLength

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val screenHeight = maxHeight
        Column(
            Modifier.widthIn(max = 400.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = screenHeight)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                Modifier.padding(top = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Brand()
                Text(
                    stringResource(R.string.welcome_back),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Column(
                Modifier.padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(R.string.enter_pin),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.pinLength == null) {
                    Text(stringResource(R.string.select_pin_length))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(4, 6).forEach { size ->
                            FilterChip(
                                legacyLength == size,
                                {
                                    code = ""
                                    legacyLength = size
                                },
                                label = { Text(if (size == 4) "4 cyfry" else "6 cyfr") },
                                enabled = !state.busy,
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(12.dp).clearAndSetSemantics {
                        contentDescription = "Liczba wpisanych cyfr: ${code.length}"
                    },
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    repeat(code.length) {
                        Spacer(
                            Modifier.size(12.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                    }
                }
                if (state.busy) LinearProgressIndicator(Modifier.width(100.dp))
                state.error?.let {
                    Text(
                        it,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                for (row in 0..3) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        for (column in 0..2) {
                            val digit =
                                when {
                                    row < 3 -> (row * 3 + column + 1).toString()
                                    column == 1 -> "0"
                                    else -> null
                                }
                            Box(
                                Modifier.weight(1f).heightIn(min = 60.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    digit != null ->
                                        PinKey(digit, !state.busy && requiredLength != null) {
                                            val entered = code + digit
                                            if (entered.length == requiredLength) {
                                                code = ""
                                                login(entered)
                                            } else code = entered
                                        }
                                    column == 2 && code.isNotEmpty() ->
                                        PinKey("⌫", !state.busy, "Usuń ostatnią cyfrę") {
                                            code = code.dropLast(1)
                                        }
                                }
                            }
                        }
                    }
                }
                TextButton(passwordLogin, enabled = !state.busy) {
                    Text(stringResource(R.string.forgot_pin))
                }
                TextButton({ confirmForget = true }, enabled = !state.busy) {
                    Text(
                        stringResource(R.string.switch_user),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (confirmForget)
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text(stringResource(R.string.confirm_switch_user)) },
            text = { Text(stringResource(R.string.remove_pin_warning)) },
            confirmButton = {
                TextButton({
                    confirmForget = false
                    forget()
                }) {
                    Text(stringResource(R.string.switch_user))
                }
            },
            dismissButton = {
                TextButton({ confirmForget = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
}

@Composable
private fun PinKey(
    label: String,
    enabled: Boolean,
    description: String? = null,
    click: () -> Unit,
) {
    Box(
        Modifier.size(64.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = click)
            .semantics { if (description != null) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 30.sp, fontWeight = FontWeight.Medium)
    }
}
