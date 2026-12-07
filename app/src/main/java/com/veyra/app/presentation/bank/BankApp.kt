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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import com.veyra.app.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import com.veyra.app.presentation.auth.*
import com.veyra.app.presentation.fx.FxScreen
import com.veyra.app.presentation.v2.AccountsScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

private val Mint = Color(0xFF8CE6D0)

@Composable
private fun BankPage(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp), content = content)
    }
}

@Composable
private fun Brand() {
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
                    listOf("accounts", "transfer").forEach { route ->
                        composable(route) {
                            if (session.authenticated) AccountsScreen(
                                model = accounts,
                                back = { nav.popBackStack() },
                                changed = { fx.refresh(); dashboard.refresh() },
                                startWithTransfer = route == "transfer",
                                exchange = { source, target, amount ->
                                    fx.prepareTransfer(source, target, amount)
                                    nav.navigate("exchange")
                                }
                            )
                        }
                    }
                    composable("security") { if (session.authenticated) com.veyra.app.presentation.v2.SecurityScreen(pin) { nav.popBackStack() } }
                    composable("welcome") {
                        BankPage {
                            Brand()
                            Spacer(Modifier.height(28.dp))
                            Text("Więcej spokoju.\nWięcej możliwości.", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                            Text("Twoja codzienność finansowa, w jednym przemyślanym miejscu.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Box(Modifier.fillMaxWidth().height(205.dp).background(
                                Brush.linearGradient(listOf(Color(0xFF35568D), Color(0xFF18283F), Color(0xFF184D50))),
                                RoundedCornerShape(28.dp)).padding(28.dp)) {
                                Text("veyra", color = Mint, fontWeight = FontWeight.Bold)
                                Text("Przestrzeń dla\nTwoich finansów", Modifier.align(Alignment.CenterStart), fontSize = 24.sp)
                                Text("◎", Modifier.align(Alignment.BottomEnd), fontSize = 36.sp, color = Mint)
                            }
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
                                    state, { dashboard.refresh() }, pin::logout, hideBalance,
                                    openTransfer = { nav.navigate("transfer") },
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
    var visible by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val submit = {
        focus.clearFocus()
        model.submit(email, password)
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
                color = Color(0xFF142033)) {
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
private fun Dashboard(
    state: DashboardState,
    refresh: () -> Unit,
    logout: () -> Unit,
    hideBalance: Boolean,
    openTransfer: () -> Unit,
    openExchange: () -> Unit,
    openRates: () -> Unit,
    history: TransactionHistoryViewModel
) {
    var tab by remember { mutableStateOf("Pulpit") }
    Scaffold(bottomBar = {
        NavigationBar(containerColor = Color(0xFF101C2C)) {
            listOf("Pulpit", "Historia", "Profil").forEachIndexed { index, title ->
                NavigationBarItem(tab == title, {
                    if (tab != title && title == "Pulpit") refresh()
                    tab = title
                }, icon = {
                    Icon(painterResource(listOf(R.drawable.symbol_home, R.drawable.symbol_history, R.drawable.symbol_person)[index]), contentDescription = null)
                }, label = { Text(title) })
            }
        }
    }) { padding ->
        Box(Modifier.padding(padding)) {
            if (tab == "Historia") {
                TransactionHistory(history)
                return@Box
            }
            BankPage {
                Brand()
                if (tab == "Profil") {
                    Text("Twoja przestrzeń", style = MaterialTheme.typography.headlineLarge)
                    Text(state.data?.user?.email ?: "Pobieranie profilu…")
                    Text("Identyfikator użytkownika: ${state.data?.user?.id ?: "—"}")
                    PrimaryAction("Wyloguj się", onClick = logout)
                } else {
                    Text("Dzień dobry", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(state.data?.user?.email ?: "Twoje konto", style = MaterialTheme.typography.titleLarge)
                    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF304D80), Color(0xFF142B43))), RoundedCornerShape(28.dp))
                        .padding(26.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("DOSTĘPNE ŚRODKI", color = Mint, letterSpacing = 2.sp, fontSize = 11.sp)
                        val account = state.data?.account
                        val balance = account?.let {
                            NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pl-PL")).apply {
                                currency = Currency.getInstance(it.currency)
                            }.format(it.balance)
                        } ?: "—"
                        Text(if (hideBalance) "••••••" else balance, fontSize = 36.sp, fontWeight = FontWeight.SemiBold)
                        Text(account?.let { "Konto #${it.id}  /  ${it.currency}" } ?: "Pobieranie konta", color = Color(0xFFBED0E8))
                    }
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Mint)
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    OutlinedButton(refresh, Modifier.fillMaxWidth(), enabled = !state.loading) { Text("Odśwież saldo") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(openTransfer, Modifier.weight(1f)) { Text("Przelew") }
                        OutlinedButton(openExchange, Modifier.weight(1f)) { Text("Wymiana") }
                    }
                    OutlinedButton(openRates, Modifier.fillMaxWidth()) { Text("Kursy walut") }
                    OutlinedButton({ tab = "Historia" }, Modifier.fillMaxWidth()) { Text("Historia transakcji") }
                }
            }
        }
    }
}
