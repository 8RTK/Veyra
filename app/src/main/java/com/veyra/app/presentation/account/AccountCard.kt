package com.veyra.app.presentation.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.veyra.app.R
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

@Composable
fun AccountCard(state: AccountState, onRefresh: () -> Unit) {
    Card(
        colors =
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.demo_account),
                style = MaterialTheme.typography.titleMedium,
            )
            when (state) {
                AccountState.Loading -> {
                    Text(stringResource(R.string.loading_balance))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                AccountState.Error -> Text(stringResource(R.string.balance_error))
                is AccountState.Ready -> {
                    val formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pl-PL"))
                    formatter.currency = Currency.getInstance(state.account.currency)
                    Text(
                        formatter.format(state.account.balance),
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Text("Konto #${state.account.id} · ${state.account.currency}")
                }
            }
            OutlinedButton(onClick = onRefresh, enabled = state != AccountState.Loading) {
                Text(if (state == AccountState.Error) "Spróbuj ponownie" else "Odśwież saldo")
            }
        }
    }
}
