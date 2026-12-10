package com.veyra.app.presentation.v2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veyra.app.presentation.bank.BankPanel
import com.veyra.app.presentation.bank.SectionHeader
import com.veyra.app.presentation.bank.SectionTabs
import com.veyra.app.data.remote.FxAccount
import java.text.NumberFormat
import java.util.Locale

fun accountLabel(account: FxAccount) = "${account.name ?: account.currency} · #${account.account_id} · ${account.currency}"
fun money(value: String): String = runCatching { NumberFormat.getNumberInstance(Locale.forLanguageTag("pl-PL")).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(value.toBigDecimal()) }.getOrDefault(value)
@Composable fun AccountPicker(title: String, accounts: List<FxAccount>, selected: Long?, enabled: Boolean = true, choose: (Long) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton({ expanded = true }, enabled = enabled && accounts.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                val account = accounts.find { it.account_id == selected }
                account?.let { CurrencyFlag(it.currency); Spacer(Modifier.width(8.dp)) }
                Text(account?.let(::accountLabel) ?: "Wybierz rachunek")
            }
            DropdownMenu(expanded, { expanded = false }) { accounts.forEach { account -> DropdownMenuItem(leadingIcon = { CurrencyFlag(account.currency) }, text = { Text("${accountLabel(account)}\n${money(account.balance)} ${account.currency}") }, onClick = { expanded = false; choose(account.account_id) }) } }
        }
    }
}
@Composable fun AccountsScreen(
    model: AccountsViewModel,
    back: () -> Unit,
    changed: () -> Unit,
    startWithTransfer: Boolean = false,
    initialSource: Long? = null,
    createOnly: Boolean = false,
    exchange: ((FxAccount, FxAccount, String) -> Unit)? = null
) {
    val s by model.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(if (startWithTransfer) 1 else 0) }
    var name by rememberSaveable { mutableStateOf("") }; var currency by rememberSaveable { mutableStateOf("PLN") }
    var edit by rememberSaveable { mutableStateOf<Long?>(null) }
    var source by rememberSaveable { mutableStateOf(initialSource) }; var target by rememberSaveable { mutableStateOf<Long?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }; var description by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { model.refresh() }
    LaunchedEffect(s.accounts) { changed() }
    if (tab == 1) {
        val goBack = { if (startWithTransfer) back() else tab = 0 }
        androidx.activity.compose.BackHandler(!startWithTransfer && s.pending == null, goBack)
        val a = s.accounts.find { it.account_id == source }
        val destinations = s.accounts.filter { a != null && it.account_id != source && (exchange != null || it.currency == a.currency) }
        val b = destinations.find { it.account_id == target }
        val convert = a != null && b != null && a.currency != b.currency
        val enabled = !s.busy && s.pending == null
        val focus = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        var opened by remember { mutableStateOf(false) }
        var options by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(s.accounts) {
            if (a == null) source = (s.accounts.firstOrNull { it.is_default } ?: s.accounts.firstOrNull())?.account_id
        }
        LaunchedEffect(enabled, a?.account_id) {
            if (enabled && a != null && !opened) {
                opened = true
                focus.requestFocus()
                keyboard?.show()
            }
        }
        Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(goBack) { Text("←  Wróć") }
                Text("Przenieś środki", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(4.dp))
                TransferRow("Z rachunku", s.accounts, a, enabled, { source = it; if (target == it) target = null }) {
                    Box(contentAlignment = Alignment.CenterEnd) {
                        if (amount.isEmpty()) Text("0,00", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BasicTextField(amount, { amount = it }, Modifier.width(110.dp).focusRequester(focus)
                            .semantics { contentDescription = "Kwota w ${a?.currency.orEmpty()}" },
                            enabled = enabled, singleLine = true,
                            textStyle = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    }
                }
                TransferRow("Na rachunek", destinations, b, enabled, { target = it }) {
                    if (b != null && !convert) Text("+${money(amount.replace(',', '.').ifBlank { "0" })}", style = MaterialTheme.typography.titleLarge)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ if (a != null) amount = a.balance.replace('.', ',') }, enabled = enabled && a != null) { Text("Całe saldo") }
                    TextButton({ options = !options }) { Text(if (options) "Ukryj opcje" else "Więcej opcji") }
                }
                if (convert) Text("Kurs średni NBP · prowizja 0,00 ${a?.currency.orEmpty()}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                if (options) {
                    if (!convert) OutlinedTextField(description, { description = it.take(200) }, Modifier.fillMaxWidth(), enabled = enabled, label = { Text("Notatka (opcjonalnie)") })
                    MonthlyReminder(enabled, "Przenieś środki w Veyra")
                }
                s.error?.let { Text(it, color = MaterialTheme.colorScheme.error); TextButton(model::refresh) { Text("Odśwież") } }
                s.message?.let { Text(it) }
            }
            Button({
                keyboard?.hide()
                if (convert) exchange?.invoke(a, b, amount)
                else model.prepare(source, target, amount, description)
            }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled && b != null && com.veyra.app.presentation.fx.parseFxAmount(amount) != null) {
                Text(if (convert) "Przejdź do wyceny" else "Przejdź do potwierdzenia")
            }
        }
    } else Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionHeader(if (createOnly) "Dodaj rachunek" else listOf("Twoje rachunki", "Przelew własny", "Historia przelewów")[tab], back)
        if (!createOnly) SectionTabs(listOf("Rachunki", "Przelew", "Historia"), tab) { tab = it }
        if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }; s.message?.let { Text(it) }
        OutlinedButton(model::refresh, enabled = !s.busy) { Text("Odśwież") }
        when (tab) {
            0 -> {
                Text("${s.accounts.size} / 20 rachunków", style = MaterialTheme.typography.labelLarge)
                if (!createOnly) s.accounts.forEach { a -> BankPanel(highlight = a.is_default) {
                    Text(accountLabel(a), style = MaterialTheme.typography.titleMedium)
                    Text("${money(a.balance)} ${a.currency}", style = MaterialTheme.typography.headlineSmall)
                    if (a.is_default) Text("Rachunek domyślny", color = MaterialTheme.colorScheme.primary)
                    TextButton({ edit = a.account_id; name = a.name ?: ""; currency = a.currency }, enabled = !s.busy && s.pending == null) { Text("Zmień nazwę") }
                } }
                BankPanel {
                    Text(if (edit == null) "Nowy rachunek" else "Zmień nazwę #$edit", style = MaterialTheme.typography.titleLarge)
                    Row { listOf("PLN", "EUR", "USD").forEach { c -> FilterChip(currency == c, { currency = c }, label = { Text(c) }, enabled = edit == null && !s.busy) } }
                    OutlinedTextField(name, { name = it }, label = { Text("Nazwa rachunku") }, modifier = Modifier.fillMaxWidth(), enabled = !s.busy, singleLine = true)
                    Button({ model.save(currency, name, edit) }, enabled = !s.busy && s.pending == null) { Text(if (edit == null) "Utwórz z saldem 0,00" else "Zapisz nazwę") }
                    if (edit != null) TextButton({ edit = null; name = "" }) { Text("Anuluj edycję") }
                }
            }
            2 -> {
                if (s.history.isEmpty() && !s.busy) Text("Brak przeniesień.")
                s.history.forEach { row -> ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${money(row.amount)} ${row.currency}", style = MaterialTheme.typography.titleLarge)
                    Text("#${row.source_account_id} → #${row.target_account_id}")
                    row.description?.let { Text(it) }
                    Text(runCatching { java.time.Instant.parse(row.created_at).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) }.getOrDefault(row.created_at))
                    Text("Numer: ${row.id}", style = MaterialTheme.typography.bodySmall)
                } } }
                if (s.more) TextButton(model::more, enabled = !s.busy) { Text("Wczytaj kolejne") }
            }
        }
    }
    s.pending?.let { pending -> AlertDialog(onDismissRequest = model::dismiss, title = { Text("Potwierdź przeniesienie") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${money(pending.body.amount)} ${s.accounts.find { it.account_id == pending.body.source_account_id }?.currency.orEmpty()}")
            Text("Z #${pending.body.source_account_id} na #${pending.body.target_account_id}")
            pending.body.description?.let { Text(it) }; s.error?.let { Text(it) }
        }
    }, confirmButton = { TextButton(model::confirm, enabled = !s.busy) { Text(if (s.uncertain) "Sprawdź wynik ponownie" else "Potwierdzam") } }, dismissButton = { if (!s.uncertain) TextButton(model::dismiss, enabled = !s.busy) { Text("Anuluj") } }) }
}
@Composable internal fun TransferRow(label: String, accounts: List<FxAccount>, selected: FxAccount?, enabled: Boolean,
    choose: (Long) -> Unit, amount: @Composable () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) {
                Column(Modifier.fillMaxWidth().clickable(enabled && accounts.isNotEmpty()) { expanded = true }) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        selected?.let { CurrencyFlag(it.currency) }
                        Text(selected?.let { (it.name ?: it.currency) + " ▾" } ?: "Wybierz rachunek",
                            style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    selected?.let { Text("Saldo ${money(it.balance)} ${it.currency}", style = MaterialTheme.typography.bodySmall) }
                }
                DropdownMenu(expanded, { expanded = false }) {
                    accounts.forEach { account ->
                        DropdownMenuItem(leadingIcon = { CurrencyFlag(account.currency) }, text = { Text("${accountLabel(account)}\n${money(account.balance)} ${account.currency}") },
                            onClick = { expanded = false; choose(account.account_id) })
                    }
                }
            }
            amount()
        }
    }
}

@Composable internal fun MonthlyReminder(enabled: Boolean, eventTitle: String) {
    val context = LocalContext.current
    var unavailable by remember { mutableStateOf(false) }
    TextButton(onClick = {
        val intent = android.content.Intent(android.content.Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI)
            .putExtra(android.provider.CalendarContract.Events.TITLE, eventTitle)
            .putExtra(android.provider.CalendarContract.Events.RRULE, "FREQ=MONTHLY")
        try { context.startActivity(intent) }
        catch (_: android.content.ActivityNotFoundException) { unavailable = true }
    }, enabled = enabled) { Text("Dodaj comiesięczne przypomnienie w kalendarzu") }
    if (unavailable) Text("Brak aplikacji kalendarza na urządzeniu.", style = MaterialTheme.typography.bodySmall)
}

@Composable private fun SecretField(label: String, value: String, enabled: Boolean, pin: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) }, enabled = enabled, singleLine = true,
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = if (pin) KeyboardType.NumberPassword else KeyboardType.Password))
}
@Composable fun SecurityScreen(model: PinViewModel, back: () -> Unit) {
    val s by model.state.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }; var pin by remember { mutableStateOf("") }; var again by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("Mój telefon") }
    var reset by remember { mutableStateOf(false) }; var revoke by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { model.status() }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionHeader("Bezpieczeństwo", back)
        BankPanel(highlight = true) {
            Text(if (s.bound) "PIN jest przypisany do tego urządzenia." else "Włącz szybkie logowanie na tym urządzeniu.")
            Text("PIN ma 6 cyfr. Jego konfigurację potwierdzasz hasłem konta. Wylogowanie usuwa przypisanie; zamknięcie aplikacji je zachowuje.")
        }
        s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }; s.message?.let { Text(it) }
        if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        OutlinedTextField(name, { name = it }, label = { Text("Nazwa urządzenia") }, enabled = !s.busy, modifier = Modifier.fillMaxWidth())
        SecretField("Hasło konta", password, !s.busy) { password = it }
        SecretField("Nowy PIN", pin, !s.busy, true) { pin = it }
        SecretField("Powtórz PIN", again, !s.busy, true) { again = it }
        Button({ model.configure(name, password, pin, again, s.bound); password = ""; pin = ""; again = "" }, enabled = !s.busy) { Text(if (s.bound) "Zmień PIN" else "Włącz PIN") }
        Text("Przypisane urządzenia", style = MaterialTheme.typography.titleLarge)
        s.lockedUntil?.let { Text("Blokada prób konta do: $it") }
        OutlinedButton(model::status, enabled = !s.busy) { Text("Odśwież urządzenia") }
        s.devices.forEach { d -> ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(d.name, style = MaterialTheme.typography.titleMedium)
            Text(if (d.active) "Aktywne • ważne do ${d.expires_at}" else "Nieaktywne")
            d.locked_until?.let { Text("Blokada do: $it") }
            if (d.active) TextButton({ revoke = d.id }, enabled = !s.busy) { Text("Odwołaj urządzenie") }
        } } }
        OutlinedButton({ reset = true }, enabled = !s.busy) { Text("Resetuj wszystkie przypisania") }
    }
    if (reset) AlertDialog(onDismissRequest = { reset = false; password = "" }, title = { Text("Odwołać wszystkie urządzenia?") }, text = { SecretField("Hasło konta", password, !s.busy) { password = it } }, confirmButton = { TextButton({ model.reset(password); password = ""; reset = false }) { Text("Odwołaj wszystkie") } }, dismissButton = { TextButton({ reset = false; password = "" }) { Text("Anuluj") } })
    revoke?.let { id -> AlertDialog(onDismissRequest = { revoke = null }, title = { Text("Odwołać urządzenie?") }, text = { Text("Logowanie jego PIN-em przestanie działać. Odwołanie tego telefonu zakończy bieżącą sesję.") }, confirmButton = { TextButton({ model.revoke(id); revoke = null }) { Text("Odwołaj") } }, dismissButton = { TextButton({ revoke = null }) { Text("Anuluj") } }) }
}
