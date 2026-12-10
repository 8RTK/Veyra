package com.veyra.app.presentation.bank

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import com.veyra.app.presentation.auth.*
import com.veyra.app.presentation.fx.FxScreen
import com.veyra.app.presentation.v2.AccountsScreen
import com.veyra.app.presentation.v2.RecipientTransferScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Mint: Color @Composable get() = MaterialTheme.colorScheme.primary

@Composable
private fun BankPage(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp), content = content)
    }
}

@Composable
internal fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(14.dp), color = Mint) {
            Text("V", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = Color(0xFF0A1725),
                fontWeight = FontWeight.Black, fontSize = 24.sp)
        }
        Text("veyra", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp)
    }
}

@Composable
private fun PrimaryAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled,
        shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Color(0xFF071725))) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun BankApp(login: LoginViewModel, register: RegisterViewModel, dashboard: DashboardViewModel, fx: com.veyra.app.presentation.fx.FxViewModel, accounts: com.veyra.app.presentation.v2.AccountsViewModel, pin: com.veyra.app.presentation.v2.PinViewModel, history: TransactionHistoryViewModel) {
    val session by dashboard.sessionState.collectAsStateWithLifecycle()
    val state by dashboard.state.collectAsStateWithLifecycle()
    val pinState by pin.state.collectAsStateWithLifecycle()
    LaunchedEffect(fx, dashboard) {
        fx.state.map { it.success?.id }.distinctUntilChanged().collect { operationId ->
            if (operationId != null) dashboard.refresh()
        }
    }
    key(session.generation, pinState.bound) {
        val nav = rememberNavController()
        Scaffold(snackbarHost = { pinState.message?.let { Snackbar { Text(it) } } }) { padding ->
            Box(Modifier.padding(padding)) {
                NavHost(nav, startDestination = if (session.authenticated) "home" else if (pinState.bound) "pin" else if (session.expired) "login" else "welcome") {
                    composable("pin") { com.veyra.app.presentation.v2.PinLoginPanel(pin) { nav.navigate("login") } }
                    listOf("accounts", "newAccount").forEach { route ->
                        composable(route) {
                            if (session.authenticated) AccountsScreen(
                                model = accounts,
                                back = { nav.popBackStack() },
                                changed = { fx.refresh(); dashboard.refresh() },
                                createOnly = route == "newAccount",
                                exchange = { source, target, amount ->
                                    fx.prepareTransfer(source, target, amount)
                                    nav.navigate("exchange")
                                }
                            )
                        }
                    }
                    composable("transfer/{sourceId}") { entry ->
                        if (session.authenticated) RecipientTransferScreen(
                            accounts, entry.arguments?.getString("sourceId")?.toLongOrNull()
                        ) { nav.popBackStack() }
                    }
                    composable("history/{accountId}") { entry ->
                        if (session.authenticated) TransactionHistory(history, entry.arguments?.getString("accountId")?.toLongOrNull()) { nav.popBackStack() }
                    }
                    composable("security") { if (session.authenticated) com.veyra.app.presentation.v2.SecurityScreen(pin) { nav.popBackStack() } }
                    composable("welcome") {
                        BankPage {
                            Brand()
                            PrimaryAction("Zaloguj się") { nav.navigate("login") }
                            OutlinedButton({ nav.navigate("register") }, Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) { Text("Utwórz konto") }
                        }
                    }
                    composable("login") {
                        LaunchedEffect(Unit) { login.reset() }
                        AuthForm(false, login, session.expired, { nav.navigate("register") }, { nav.popBackStack() },
                            testLogin = if (login.hasDevLogin) login::loginAsTestUser else null)
                    }
                    composable("register") {
                        LaunchedEffect(Unit) { register.reset() }
                        AuthForm(true, register, false, { nav.navigate("login") { popUpTo("register") { inclusive = true } } }, { nav.popBackStack() })
                    }
                    listOf("rates", "exchange").forEach { route ->
                        composable(route) {
                            if (session.authenticated) {
                                FxScreen(fx, startWithExchange = route == "exchange") { nav.popBackStack() }
                            }
                        }
                    }
                    composable("home") {
                        if (session.authenticated) {
                            val owner = LocalLifecycleOwner.current
                            DisposableEffect(owner) {
                                val observer = LifecycleEventObserver { _, event ->
                                    if (event == Lifecycle.Event.ON_RESUME) dashboard.refresh(staleOnly = true)
                                }
                                owner.lifecycle.addObserver(observer)
                                onDispose { owner.lifecycle.removeObserver(observer) }
                            }
                            LaunchedEffect(Unit) { dashboard.refresh(staleOnly = true) }
                            AccountMenu(state, pin::logout, { nav.navigate("accounts") }, { nav.navigate("security") }) { hideBalance ->
                                Dashboard(
                                    state, { dashboard.refresh() }, hideBalance,
                                    addAccount = { nav.navigate("newAccount") },
                                    fullHistory = { nav.navigate("history/${it ?: "all"}") },
                                    openTransfer = { nav.navigate("transfer/${it ?: "default"}") },
                                    openExchange = { nav.navigate("exchange") },
                                    openRates = { nav.navigate("rates") },
                                    history = history
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthForm(registration: Boolean, model: AuthFormViewModel, expired: Boolean, switch: () -> Unit, back: () -> Unit, testLogin: (() -> Unit)? = null) {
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Brand()
            TextButton(back, enabled = !state.loading) { Text("Wróć") }
        }
        Text(if (registration) "Rejestracja" else "Logowanie",
            style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
        if (expired) Text("Sesja wygasła. Zaloguj się ponownie.", color = Mint)
        if (state.complete && registration) {
            Text("Konto utworzone. Możesz teraz się zalogować.", color = Mint)
            PrimaryAction("Przejdź do logowania", onClick = switch)
        } else {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(),
                        enabled = !state.loading, singleLine = true, label = { Text("Adres email") },
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
                    OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(),
                        enabled = !state.loading, singleLine = true, label = { Text("Hasło") },
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton({ visible = !visible }) { Text(if (visible) "Ukryj" else "Pokaż") }
                        })
                    if (registration) {
                        PinEntry("PIN urządzenia", pinCode, !state.loading) { pinCode = it }
                        PinEntry("Powtórz PIN", confirmation, !state.loading) { confirmation = it }
                        Text("Wybierz 6 cyfr do logowania na tym telefonie.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (registration) Text("Hasło powinno mieć od 12 do 128 znaków.",
                        style = MaterialTheme.typography.bodySmall)
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    PrimaryAction(if (state.loading) "Proszę czekać…" else if (registration) "Utwórz konto" else "Zaloguj się",
                        enabled = !state.loading, onClick = submit)
                }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(switch, enabled = !state.loading) {
                    Text(if (registration) "Masz już konto? Zaloguj się" else "Nie masz konta? Utwórz konto")
                }
                if (testLogin != null) {
                    TextButton(onClick = { password = ""; focus.clearFocus(); testLogin() }, enabled = !state.loading,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                        Text("Zaloguj na konto testowe", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletAction(label: String, symbol: String, click: () -> Unit, modifier: Modifier) {
    Surface(onClick = click, modifier = modifier, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(vertical = 14.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center) {
                Text(symbol, fontSize = 23.sp, color = Mint)
            }
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun PinEntry(label: String, value: String, enabled: Boolean, update: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= 6 && it.all { digit -> digit in '0'..'9' }) update(it) },
        Modifier.fillMaxWidth(), enabled = enabled, singleLine = true, label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        shape = RoundedCornerShape(14.dp))
}

@Composable
private fun Dashboard(
    state: DashboardState,
    refresh: () -> Unit,
    hideBalance: Boolean,
    addAccount: () -> Unit,
    fullHistory: (Long?) -> Unit,
    openTransfer: (Long?) -> Unit,
    openExchange: () -> Unit,
    openRates: () -> Unit,
    history: TransactionHistoryViewModel
) {
    var index by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val accounts = state.data?.accounts
    Scaffold(bottomBar = {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WalletAction("Przelew", "↗", { openTransfer(accounts?.getOrNull(index)?.id) }, Modifier.weight(1f))
                WalletAction("Wymiana", "⇄", openExchange, Modifier.weight(1f))
                WalletAction("Kursy walut", "≈", openRates, Modifier.weight(1f))
            }
        }
    }) { padding ->
        Box(Modifier.padding(padding)) {
            BankPage {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Portfel", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
                    TextButton(refresh, enabled = !state.loading) { Text("Odśwież") }
                }
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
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
