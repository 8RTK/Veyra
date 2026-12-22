package com.veyra.app.presentation.bank

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veyra.app.R

@Composable
private fun WalletAction(label: String, symbol: String, click: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = click,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier.size(40.dp)
                    .background(
                        MaterialTheme.colorScheme.primaryContainer,
                        RoundedCornerShape(14.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(symbol, fontSize = 23.sp, color = MaterialTheme.colorScheme.primary)
            }
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun Dashboard(
    state: DashboardState,
    refresh: () -> Unit,
    hideBalance: Boolean,
    addAccount: () -> Unit,
    fullHistory: (Long?) -> Unit,
    openTransfer: (Long?) -> Unit,
    openExchange: () -> Unit,
    openRates: () -> Unit,
    history: TransactionHistoryViewModel,
) {
    var index by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val accounts = state.data?.accounts
    Scaffold(
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WalletAction(
                        "Przelew",
                        "↗",
                        { openTransfer(accounts?.getOrNull(index)?.id) },
                        Modifier.weight(1f),
                    )
                    WalletAction("Wymiana", "⇄", openExchange, Modifier.weight(1f))
                    WalletAction("Kursy walut", "≈", openRates, Modifier.weight(1f))
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            BankPage {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        stringResource(R.string.wallet),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(refresh, enabled = !state.loading) {
                        Text(stringResource(R.string.refresh))
                    }
                }
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.data?.cachedAt?.let { CachedDataNotice(it) }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (accounts != null) {
                    AccountCarousel(accounts, index, { index = it }, hideBalance, addAccount)
                    val accountId = accounts.getOrNull(index)?.id
                    RecentTransactions(history, accountId, hideBalance) { fullHistory(accountId) }
                }
            }
        }
    }
}
