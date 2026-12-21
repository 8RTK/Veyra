package com.veyra.app.presentation.bank

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.veyra.app.R
import com.veyra.app.ui.theme.LocalChooseTheme
import com.veyra.app.ui.theme.LocalWalletTheme
import com.veyra.app.ui.theme.WalletTheme
import kotlinx.coroutines.launch

@Composable
fun AccountMenu(
    state: DashboardState,
    logout: () -> Unit,
    openAccounts: () -> Unit,
    openSecurity: () -> Unit,
    content: @Composable (Boolean) -> Unit,
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf("Pulpit") }
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    var changeAccount by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("veyra_display", android.content.Context.MODE_PRIVATE)
    }
    var hideBalance by remember {
        mutableStateOf(prefs.getBoolean("hide_dashboard_balance", false))
    }
    BackHandler(drawer.isOpen || page != "Pulpit") {
        if (drawer.isOpen) scope.launch { drawer.close() } else page = "Pulpit"
    }
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                ),
                                RoundedCornerShape(24.dp),
                            )
                            .padding(24.dp)
                    ) {
                        Text(
                            stringResource(R.string.brand_name),
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(state.data?.user?.email ?: "Twoja przestrzeń", color = Color.White)
                    }
                    Spacer(Modifier.height(8.dp))
                    listOf(
                            "Pulpit",
                            "Konto",
                            "Dane osobowe",
                            "Bezpieczeństwo",
                            "Ustawienia",
                            "Pożyczki",
                        )
                        .forEach { title ->
                            NavigationDrawerItem(
                                label = { Text(title) },
                                selected = page == title,
                                onClick = {
                                    if (title == "Konto") openAccounts()
                                    else if (title == "Bezpieczeństwo") openSecurity()
                                    else page = title
                                    scope.launch { drawer.close() }
                                },
                            )
                        }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    TextButton({
                        changeAccount = true
                        confirmLogout = true
                    }) {
                        Text(stringResource(R.string.switch_user))
                    }
                    TextButton({
                        changeAccount = false
                        confirmLogout = true
                    }) {
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Brand()
                if (page != "Pulpit")
                    TextButton({ page = "Pulpit" }) {
                        Text(stringResource(R.string.back_dashboard))
                    }
                FilledTonalButton({ scope.launch { drawer.open() } }) {
                    Text(stringResource(R.string.menu))
                }
            }
            Box(Modifier.weight(1f)) {
                if (page == "Pulpit") content(hideBalance)
                else
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Text(page, style = MaterialTheme.typography.headlineLarge)
                        when (page) {
                            "Konto" -> {
                                MenuCard(
                                    "Twoje konto Veyra",
                                    state.data?.user?.email
                                        ?: "Dane konta są niedostępne. Odśwież pulpit.",
                                )
                                MenuCard(
                                    "Rachunki walutowe",
                                    "Rachunki PLN, EUR i USD znajdziesz w sekcji Wymiana. Tworzenie dodatkowych rachunków i przenoszenie środków wymaga kolejnej aktualizacji usługi.",
                                )
                                OutlinedButton({
                                    changeAccount = true
                                    confirmLogout = true
                                }) {
                                    Text(stringResource(R.string.switch_user))
                                }
                            }
                            "Dane osobowe" -> {
                                MenuCard("Adres e-mail", state.data?.user?.email ?: "Brak danych")
                                MenuCard(
                                    "Identyfikator użytkownika",
                                    state.data?.user?.id?.toString() ?: "Brak danych",
                                )
                                Text(
                                    stringResource(R.string.profile_unavailable),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            "Bezpieczeństwo" -> {
                                MenuCard(
                                    "Logowanie PIN-em",
                                    "Jeszcze niedostępne. Po dodaniu bezpiecznego przypisania urządzenia będzie można włączyć PIN po zalogowaniu hasłem i nadal wybrać innego użytkownika.",
                                )
                                MenuCard(
                                    "Twoja sesja",
                                    "Sesja wygasa automatycznie. Po zamknięciu procesu aplikacji wymagane jest ponowne logowanie. Hasło i token nie są zapisywane na dysku.",
                                )
                            }
                            "Pożyczki" ->
                                BankPanel(highlight = true) {
                                    Text(
                                        stringResource(R.string.coffee_loan),
                                        style = MaterialTheme.typography.headlineMedium,
                                    )
                                    Text(stringResource(R.string.demo_offer))
                                    Text(stringResource(R.string.demo_disclaimer))
                                }
                            "Ustawienia" -> {
                                val choose = LocalChooseTheme.current
                                BankPanel {
                                    Text(
                                        stringResource(R.string.app_theme),
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    WalletTheme.entries.forEach { theme ->
                                        Surface(
                                            onClick = { choose(theme) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp),
                                            color = theme.palette.primaryContainer,
                                        ) {
                                            Row(
                                                Modifier.padding(16.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(theme.label, color = theme.palette.primary)
                                                if (LocalWalletTheme.current == theme)
                                                    Text(
                                                        stringResource(R.string.theme_selected),
                                                        color = theme.palette.primary,
                                                    )
                                            }
                                        }
                                    }
                                }
                                ElevatedCard(Modifier.fillMaxWidth()) {
                                    Column(
                                        Modifier.padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            stringResource(R.string.dashboard_privacy),
                                            style = MaterialTheme.typography.titleLarge,
                                        )
                                        Text(stringResource(R.string.privacy_description))
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                stringResource(R.string.hide_balance),
                                                Modifier.weight(1f),
                                            )
                                            Switch(
                                                hideBalance,
                                                { checked ->
                                                    hideBalance = checked
                                                    prefs.edit {
                                                        putBoolean(
                                                            "hide_dashboard_balance",
                                                            checked,
                                                        )
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                                MenuCard("O aplikacji", "Veyra • kursy referencyjne NBP")
                            }
                        }
                    }
            }
        }
    }
    if (confirmLogout)
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(if (changeAccount) "Zmienić użytkownika?" else "Wylogować się?") },
            text = { Text(stringResource(R.string.switch_user_warning)) },
            confirmButton = {
                TextButton({
                    confirmLogout = false
                    logout()
                }) {
                    Text(stringResource(R.string.sign_out))
                }
            },
            dismissButton = {
                TextButton({ confirmLogout = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
}

@Composable
private fun MenuCard(title: String, description: String) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
