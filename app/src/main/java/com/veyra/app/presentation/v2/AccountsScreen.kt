package com.veyra.app.presentation.v2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veyra.app.R
import com.veyra.app.data.remote.FxAccount
import com.veyra.app.domain.model.parseTransactionAmount
import com.veyra.app.presentation.bank.BankPanel
import com.veyra.app.presentation.bank.SectionHeader
import com.veyra.app.presentation.bank.SectionTabs

@Composable
fun AccountsScreen(
    model: AccountsViewModel,
    back: () -> Unit,
    changed: () -> Unit,
    createOnly: Boolean = false,
    exchange: ((FxAccount, FxAccount, String) -> Unit)? = null,
) {
    val s by model.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf("PLN") }
    var edit by rememberSaveable { mutableStateOf<Long?>(null) }
    var source by rememberSaveable { mutableStateOf<Long?>(null) }
    var target by rememberSaveable { mutableStateOf<Long?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { model.refresh() }
    LaunchedEffect(s.accounts) { changed() }
    if (tab == 1) {
        val goBack = { tab = 0 }
        androidx.activity.compose.BackHandler(s.pending == null, goBack)
        val a = s.accounts.find { it.account_id == source }
        val destinations =
            s.accounts.filter {
                a != null &&
                    it.account_id != source &&
                    (exchange != null || it.currency == a.currency)
            }
        val b = destinations.find { it.account_id == target }
        val convert = a != null && b != null && a.currency != b.currency
        val enabled = !s.busy && s.pending == null
        val keyboard = LocalSoftwareKeyboardController.current
        var options by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(s.accounts) {
            if (a == null)
                source =
                    (s.accounts.firstOrNull { it.is_default } ?: s.accounts.firstOrNull())
                        ?.account_id
        }
        Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(goBack) { Text(stringResource(R.string.accounts_back)) }
                Text(
                    stringResource(R.string.transfer_funds),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Spacer(Modifier.height(4.dp))
                TransferRow(
                    "Z rachunku",
                    s.accounts,
                    a,
                    enabled,
                    {
                        source = it
                        if (target == it) target = null
                    },
                ) {
                    Text(
                        amount.ifEmpty { "0,00" },
                        Modifier.semantics {
                            contentDescription = "Kwota w ${a?.currency.orEmpty()}"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.End,
                    )
                }
                TransferRow("Na rachunek", destinations, b, enabled, { target = it }) {
                    if (b != null && !convert)
                        Text(
                            "+${money(amount.replace(',', '.').ifBlank { "0" })}",
                            style = MaterialTheme.typography.titleLarge,
                        )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(
                        { if (a != null) amount = a.balance.replace('.', ',') },
                        enabled = enabled && a != null,
                    ) {
                        Text(stringResource(R.string.full_balance))
                    }
                    TextButton({ options = !options }) {
                        Text(if (options) "Ukryj opcje" else "Więcej opcji")
                    }
                }
                if (convert)
                    Text(
                        "Kurs średni NBP · prowizja 0,00 ${a?.currency.orEmpty()}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                Column { AmountKeypad(amount, enabled && a != null) { amount = it } }
                if (options) {
                    if (!convert)
                        OutlinedTextField(
                            description,
                            { description = it.take(200) },
                            Modifier.fillMaxWidth(),
                            enabled = enabled,
                            label = { Text(stringResource(R.string.optional_note)) },
                        )
                    MonthlyReminder(enabled, "Przenieś środki w Veyra")
                }
                s.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    TextButton(model::refresh) { Text(stringResource(R.string.refresh)) }
                }
                s.message?.let { Text(it) }
            }
            Button(
                {
                    keyboard?.hide()
                    if (convert) exchange?.invoke(a, b, amount)
                    else model.prepare(source, target, amount, description)
                },
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                enabled = enabled && b != null && parseTransactionAmount(amount) != null,
            ) {
                Text(if (convert) "Przejdź do wyceny" else "Przejdź do potwierdzenia")
            }
        }
    } else
        Column(
            Modifier.fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionHeader(
                if (createOnly) "Dodaj rachunek"
                else listOf("Twoje rachunki", "Przelew własny", "Historia przelewów")[tab],
                back,
            )
            if (!createOnly)
                SectionTabs(listOf("Rachunki", "Przenieś środki", "Historia"), tab) { tab = it }
            if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            s.message?.let { Text(it) }
            OutlinedButton(model::refresh, enabled = !s.busy) {
                Text(stringResource(R.string.refresh))
            }
            when (tab) {
                0 -> {
                    Text(
                        "${s.accounts.size} / 20 rachunków",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    if (!createOnly)
                        s.accounts.forEach { a ->
                            BankPanel(highlight = a.is_default) {
                                Text(accountLabel(a), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${money(a.balance)} ${a.currency}",
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                if (a.is_default)
                                    Text(
                                        stringResource(R.string.default_account),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                TextButton(
                                    {
                                        edit = a.account_id
                                        name = a.name ?: ""
                                        currency = a.currency
                                    },
                                    enabled = !s.busy && s.pending == null,
                                ) {
                                    Text(stringResource(R.string.rename))
                                }
                            }
                        }
                    BankPanel {
                        Text(
                            if (edit == null) "Nowy rachunek" else "Zmień nazwę #$edit",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Row {
                            listOf("PLN", "EUR", "USD").forEach { c ->
                                FilterChip(
                                    currency == c,
                                    { currency = c },
                                    label = { Text(c) },
                                    enabled = edit == null && !s.busy,
                                )
                            }
                        }
                        OutlinedTextField(
                            name,
                            { name = it },
                            label = { Text(stringResource(R.string.account_name)) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !s.busy,
                            singleLine = true,
                        )
                        Button(
                            { model.save(currency, name, edit) },
                            enabled = !s.busy && s.pending == null,
                        ) {
                            Text(if (edit == null) "Utwórz z saldem 0,00" else "Zapisz nazwę")
                        }
                        if (edit != null)
                            TextButton({
                                edit = null
                                name = ""
                            }) {
                                Text(stringResource(R.string.cancel_edit))
                            }
                    }
                }
                2 -> {
                    if (s.history.isEmpty() && !s.busy) Text(stringResource(R.string.no_transfers))
                    s.history.forEach { row ->
                        ElevatedCard(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    "${money(row.amount)} ${row.currency}",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text("#${row.source_account_id} → #${row.target_account_id}")
                                row.description?.let { Text(it) }
                                Text(
                                    runCatching {
                                            java.time.Instant.parse(row.created_at)
                                                .atZone(java.time.ZoneId.systemDefault())
                                                .format(
                                                    java.time.format.DateTimeFormatter.ofPattern(
                                                        "dd.MM.yyyy HH:mm"
                                                    )
                                                )
                                        }
                                        .getOrDefault(row.created_at)
                                )
                                Text("Numer: ${row.id}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (s.more)
                        TextButton(model::more, enabled = !s.busy) {
                            Text(stringResource(R.string.load_more))
                        }
                }
            }
        }
    s.pending?.let { pending ->
        AlertDialog(
            onDismissRequest = model::dismiss,
            title = { Text(stringResource(R.string.confirm_transfer)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${money(pending.body.amount)} ${s.accounts.find { it.account_id == pending.body.source_account_id }?.currency.orEmpty()}"
                    )
                    Text(
                        "Z #${pending.body.source_account_id} na #${pending.body.target_account_id}"
                    )
                    pending.body.description?.let { Text(it) }
                    s.error?.let { Text(it) }
                }
            },
            confirmButton = {
                TextButton(model::confirm, enabled = !s.busy) {
                    Text(if (s.uncertain) "Sprawdź wynik ponownie" else "Potwierdzam")
                }
            },
            dismissButton = {
                if (!s.uncertain)
                    TextButton(model::dismiss, enabled = !s.busy) {
                        Text(stringResource(R.string.cancel))
                    }
            },
        )
    }
}
