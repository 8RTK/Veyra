package com.veyra.app.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veyra.app.core.ConnectionState

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        content = content,
    )
}

@Composable
fun WelcomeScreen(onLogin: () -> Unit, onRegister: () -> Unit, onPreview: () -> Unit) {
    Page {
        Text(
            "V / VEYRA",
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(40.dp))
        Text(
            "Twoje finanse.\nTwoja przestrze?.",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
        )
        Card {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Zaprojektowane na jutro", style = MaterialTheme.typography.titleLarge)
                Text("PLN  /  EUR  /  USD", color = MaterialTheme.colorScheme.secondary)
            }
        }
        Button(onClick = onPreview, modifier = Modifier.fillMaxWidth()) { Text("Poznaj aplikacj?") }
        OutlinedButton(onClick = onLogin, modifier = Modifier.fillMaxWidth()) {
            Text("Logowanie ? w przygotowaniu")
        }
        TextButton(onClick = onRegister, modifier = Modifier.fillMaxWidth()) {
            Text("Utw?rz konto ? w przygotowaniu")
        }
    }
}

@Composable
fun DashboardScreen(
    state: ConnectionState,
    onCheck: () -> Unit,
    accountState: com.veyra.app.presentation.account.AccountState,
    onRefresh: () -> Unit,
    onTransfer: () -> Unit,
    onExchange: () -> Unit,
) {
    Page {
        Column {
            Text(
                "VEYRA",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                "Dobry dzie?.",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        com.veyra.app.presentation.account.AccountCard(accountState, onRefresh)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onTransfer, modifier = Modifier.weight(1f)) { Text("Przelew") }
            OutlinedButton(onClick = onExchange, modifier = Modifier.weight(1f)) { Text("Wymiana") }
        }
        Text("Twoje konta", style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("PLN", "EUR", "USD").forEach { currency ->
                Card(Modifier.weight(1f)) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(currency, color = MaterialTheme.colorScheme.secondary)
                        Text("?", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        Text("Ostatnia aktywno??", style = MaterialTheme.typography.titleLarge)
        Text(
            "Historia pojawi si? po wdro?eniu kont i transakcji.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ConnectionCard(state, onCheck)
    }
}

@Composable
fun ConnectionCard(state: ConnectionState, onCheck: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Po??czenie z serwerem", style = MaterialTheme.typography.titleMedium)
            Text(
                when (state) {
                    ConnectionState.Idle -> "Po??czenie nie zosta?o jeszcze sprawdzone."
                    ConnectionState.Loading -> "Sprawdzanie API i bazy danych?"
                    ConnectionState.Connected -> "API i PostgreSQL s? dost?pne."
                    ConnectionState.DatabaseUnavailable ->
                        "API odpowiada. PostgreSQL jest niedost?pny."
                    ConnectionState.Unavailable ->
                        "Nie uda?o si? sprawdzi? serwera. Sprawd? backend i po??czenie."
                }
            )
            if (state == ConnectionState.Loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(onClick = onCheck, enabled = state != ConnectionState.Loading) {
                Text("Sprawd? po??czenie")
            }
        }
    }
}

@Composable
fun PlannedScreen(title: String, description: String, onBack: (() -> Unit)? = null) {
    Page {
        Text(
            "VEYRA / W PRZYGOTOWANIU",
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Card { Text(description, Modifier.padding(24.dp)) }
        Text("Etap 1 ? przygotowanie aplikacji", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onBack != null) OutlinedButton(onClick = onBack) { Text("Wr??") }
    }
}

@Composable
fun ProfileScreen(state: ConnectionState, onCheck: () -> Unit) {
    Page {
        Text("Profil i ustawienia", style = MaterialTheme.typography.headlineLarge)
        Text("Tryb podgl?du", color = MaterialTheme.colorScheme.secondary)
        Text(
            "Nie jeste? zalogowany. Sesje i konta u?ytkownik?w powstan? w Etapie 2. Biometria i bezpieczne przechowywanie token?w: Etap 7."
        )
        ConnectionCard(state, onCheck)
    }
}
