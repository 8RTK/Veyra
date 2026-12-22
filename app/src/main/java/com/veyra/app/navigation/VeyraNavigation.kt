package com.veyra.app.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.veyra.app.presentation.health.HealthViewModel
import com.veyra.app.presentation.screens.DashboardScreen
import com.veyra.app.presentation.screens.PlannedScreen
import com.veyra.app.presentation.screens.ProfileScreen
import com.veyra.app.presentation.screens.WelcomeScreen

private data class Tab(val route: String, val label: String, val symbol: String)

private val tabs =
    listOf(
        Tab("home", "Pulpit", "?"),
        Tab("history", "Historia", "?"),
        Tab("analytics", "Analizy", "?"),
        Tab("profile", "Profil", "?"),
    )

@Composable
fun VeyraNavigation(
    healthViewModel: HealthViewModel,
    accountViewModel: com.veyra.app.presentation.account.AccountViewModel,
) {
    val accountState by accountViewModel.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val state by healthViewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        bottomBar = {
            if (route in tabs.map { it.route })
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Text(tab.symbol) },
                            label = { Text(tab.label) },
                        )
                    }
                }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "welcome",
            modifier = Modifier.padding(padding),
        ) {
            composable("welcome") {
                WelcomeScreen(
                    onLogin = { nav.navigate("login") },
                    onRegister = { nav.navigate("register") },
                    onPreview = { nav.navigate("home") },
                )
            }
            composable("login") {
                PlannedScreen(
                    "Logowanie",
                    "Bezpieczne logowanie pojawi si? w Etapie 2.",
                    onBack = { nav.popBackStack() },
                )
            }
            composable("register") {
                PlannedScreen(
                    "Rejestracja",
                    "Tworzenie u?ytkownika pojawi si? w Etapie 2.",
                    onBack = { nav.popBackStack() },
                )
            }
            composable("home") {
                DashboardScreen(
                    state,
                    healthViewModel::checkConnection,
                    accountState,
                    accountViewModel::refresh,
                    onTransfer = { nav.navigate("transfer") },
                    onExchange = { nav.navigate("exchange") },
                )
            }
            composable("history") {
                PlannedScreen(
                    "Historia",
                    "Tutaj pojawi? si? transakcje z wyszukiwaniem, filtrami i Paging 3. Etap 3.",
                )
            }
            composable("analytics") {
                PlannedScreen(
                    "Statystyki i bud?ety",
                    "Kategorie wydatk?w, wykresy i limity miesi?czne. Etap 4.",
                )
            }
            composable("profile") { ProfileScreen(state, healthViewModel::checkConnection) }
            composable("transfer") {
                PlannedScreen(
                    "Przelewy",
                    "Przelewy zatwierdzane przez serwer. Etap 8.",
                    onBack = { nav.popBackStack() },
                )
            }
            composable("exchange") {
                PlannedScreen(
                    "Wymiana walut",
                    "Konta PLN, EUR i USD oraz kursy z API. Etap 5.",
                    onBack = { nav.popBackStack() },
                )
            }
        }
    }
}
