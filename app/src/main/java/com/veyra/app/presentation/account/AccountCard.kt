package com.veyra.app.presentation.account

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

@Composable
fun AccountCard(state: AccountState, onRefresh: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Konto demonstracyjne", style = MaterialTheme.typography.titleMedium)
            when (state) {
                AccountState.Loading -> {
                    Text("Pobieranie salda…")
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                AccountState.Error -> Text("Nie udało się pobrać salda. Sprawdź połączenie i spróbuj ponownie.")
                is AccountState.Ready -> {
                    val formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pl-PL"))
                    formatter.currency = Currency.getInstance(state.account.currency)
                    Text(formatter.format(state.account.balance), style = MaterialTheme.typography.headlineLarge)
                    Text("Konto #${state.account.id} · ${state.account.currency}")
                }
            }
            OutlinedButton(onClick = onRefresh, enabled = state != AccountState.Loading) {
                Text(if (state == AccountState.Error) "Spróbuj ponownie" else "Odśwież saldo")
            }
        }
    }
}
