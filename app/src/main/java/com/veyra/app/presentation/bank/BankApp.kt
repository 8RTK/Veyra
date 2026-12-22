package com.veyra.app.presentation.bank

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.veyra.app.R
import com.veyra.app.presentation.auth.LoginViewModel
import com.veyra.app.presentation.auth.RegisterViewModel
import com.veyra.app.presentation.fx.FxScreen
import com.veyra.app.presentation.fx.FxViewModel
import com.veyra.app.presentation.v2.AccountsScreen
import com.veyra.app.presentation.v2.AccountsViewModel
import com.veyra.app.presentation.v2.PinLoginPanel
import com.veyra.app.presentation.v2.PinViewModel
import com.veyra.app.presentation.v2.RecipientTransferScreen
import com.veyra.app.presentation.v2.SecurityScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun BankApp(
    login: LoginViewModel,
    register: RegisterViewModel,
    dashboard: DashboardViewModel,
    fx: FxViewModel,
    accounts: AccountsViewModel,
    pin: PinViewModel,
    history: TransactionHistoryViewModel,
) {
    val session by dashboard.sessionState.collectAsStateWithLifecycle()
    val state by dashboard.state.collectAsStateWithLifecycle()
    val pinState by pin.state.collectAsStateWithLifecycle()
    LaunchedEffect(fx, dashboard) {
        fx.state
            .map { it.success?.id }
            .distinctUntilChanged()
            .collect { operationId ->
                if (operationId != null) {
                    dashboard.refresh()
                    history.refresh()
                }
            }
    }
    key(session.generation, pinState.bound) {
        if (session.authenticated) {
            WalletSync {
                dashboard.refresh()
                history.refresh()
                if (accounts.state.value.pending == null) accounts.refresh()
                fx.refresh()
                fx.loadHistory(true)
                fx.loadChart()
            }
        }
        val nav = rememberNavController()
        Scaffold(snackbarHost = { pinState.message?.let { Snackbar { Text(it) } } }) { padding ->
            Box(Modifier.padding(padding)) {
                NavHost(
                    nav,
                    startDestination =
                        when {
                            session.authenticated -> "home"
                            pinState.bound -> "pin"
                            session.expired -> "login"
                            else -> "welcome"
                        },
                ) {
                    composable("pin") { PinLoginPanel(pin) { nav.navigate("login") } }
                    listOf("accounts", "newAccount").forEach { route ->
                        composable(route) {
                            if (session.authenticated)
                                AccountsScreen(
                                    model = accounts,
                                    back = { nav.popBackStack() },
                                    changed = {
                                        fx.refresh()
                                        dashboard.refresh()
                                        history.refresh()
                                    },
                                    createOnly = route == "newAccount",
                                    exchange = { source, target, amount ->
                                        fx.prepareTransfer(source, target, amount)
                                        nav.navigate("exchange")
                                    },
                                )
                        }
                    }
                    composable("transfer/{sourceId}") { entry ->
                        if (session.authenticated)
                            RecipientTransferScreen(
                                accounts,
                                entry.arguments?.getString("sourceId")?.toLongOrNull(),
                            ) {
                                nav.popBackStack()
                            }
                    }
                    composable("history/{accountId}") { entry ->
                        if (session.authenticated)
                            TransactionHistory(
                                history,
                                entry.arguments?.getString("accountId")?.toLongOrNull(),
                            ) {
                                nav.popBackStack()
                            }
                    }
                    composable("security") {
                        if (session.authenticated) SecurityScreen(pin) { nav.popBackStack() }
                    }
                    composable("welcome") {
                        BankPage {
                            Brand()
                            PrimaryAction(stringResource(R.string.sign_in)) {
                                nav.navigate("login")
                            }
                            OutlinedButton(
                                { nav.navigate("register") },
                                Modifier.fillMaxWidth().height(56.dp),
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                Text(stringResource(R.string.create_account))
                            }
                        }
                    }
                    composable("login") {
                        LaunchedEffect(Unit) { login.reset() }
                        AuthForm(
                            false,
                            login,
                            session.expired,
                            { nav.navigate("register") },
                            { nav.popBackStack() },
                            testLogin = if (login.hasDevLogin) login::loginAsTestUser else null,
                        )
                    }
                    composable("register") {
                        LaunchedEffect(Unit) { register.reset() }
                        AuthForm(
                            true,
                            register,
                            false,
                            { nav.navigate("login") { popUpTo("register") { inclusive = true } } },
                            { nav.popBackStack() },
                        )
                    }
                    listOf("rates", "exchange").forEach { route ->
                        composable(route) {
                            if (session.authenticated) {
                                FxScreen(fx, startWithExchange = route == "exchange") {
                                    nav.popBackStack()
                                }
                            }
                        }
                    }
                    composable("home") {
                        if (session.authenticated) {
                            val owner = LocalLifecycleOwner.current
                            DisposableEffect(owner) {
                                val observer = LifecycleEventObserver { _, event ->
                                    if (event == Lifecycle.Event.ON_RESUME)
                                        dashboard.refresh(staleOnly = true)
                                }
                                owner.lifecycle.addObserver(observer)
                                onDispose { owner.lifecycle.removeObserver(observer) }
                            }
                            LaunchedEffect(Unit) { dashboard.refresh(staleOnly = true) }
                            AccountMenu(
                                state,
                                pin::logout,
                                { nav.navigate("accounts") },
                                { nav.navigate("security") },
                            ) { hideBalance ->
                                Dashboard(
                                    state,
                                    {
                                        dashboard.refresh()
                                        history.refresh()
                                    },
                                    hideBalance,
                                    addAccount = { nav.navigate("newAccount") },
                                    fullHistory = { nav.navigate("history/${it ?: "all"}") },
                                    openTransfer = { nav.navigate("transfer/${it ?: "default"}") },
                                    openExchange = { nav.navigate("exchange") },
                                    openRates = { nav.navigate("rates") },
                                    history = history,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
