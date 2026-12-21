package com.veyra.app.presentation.v2

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veyra.app.R
import com.veyra.app.domain.model.parseTransactionAmount
import com.veyra.app.presentation.bank.BankPanel
import com.veyra.app.presentation.bank.SectionHeader
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class TransferType(val label: String, val fee: BigDecimal) {
    Standard("Standardowy", BigDecimal.ZERO),
    Instant("Natychmiastowy", BigDecimal("5.00")),
}

@Composable
internal fun RecipientTransferScreen(
    model: AccountsViewModel,
    initialSource: Long?,
    back: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val accounts = state.accounts.filter { it.currency == "PLN" }
    var sourceId by rememberSaveable { mutableStateOf(initialSource) }
    val source =
        accounts.find { it.account_id == sourceId }
            ?: accounts.firstOrNull { it.is_default }
            ?: accounts.firstOrNull()
    var recipient by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var type by rememberSaveable { mutableStateOf(TransferType.Standard) }
    var review by rememberSaveable { mutableStateOf(false) }
    val day = LocalDate.parse(date)
    val dateLabel = day.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    val parsedAmount = parseTransactionAmount(amount)
    val total = parsedAmount?.plus(type.fee)
    val sufficientFunds =
        total != null && source?.balance?.toBigDecimalOrNull()?.let { it >= total } == true
    val context = LocalContext.current

    LaunchedEffect(model) { model.refresh() }
    Scaffold(
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Button(
                    { review = true },
                    Modifier.fillMaxWidth().padding(16.dp),
                    enabled =
                        !state.busy &&
                            sufficientFunds &&
                            recipient.isNotBlank() &&
                            validDomesticAccount(destination) &&
                            title.isNotBlank() &&
                            !day.isBefore(LocalDate.now()),
                ) {
                    Text(stringResource(R.string.review_transfer))
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionHeader("Nowy przelew", back)
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                TextButton(model::refresh, enabled = !state.busy) {
                    Text(stringResource(R.string.refresh_accounts))
                }
            }
            TransferRow("Z rachunku", accounts, source, !state.busy, { sourceId = it }) {
                Text(
                    stringResource(R.string.currency_pln),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (accounts.isEmpty() && !state.busy)
                Text(stringResource(R.string.domestic_account_required))
            BankPanel {
                Text(
                    stringResource(R.string.recipient),
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedTextField(
                    recipient,
                    { recipient = it.take(100) },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.recipient_name)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    destination,
                    { destination = it.filter { char -> char in '0'..'9' }.take(26) },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.recipient_account)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = destination.length == 26 && !validDomesticAccount(destination),
                )
            }
            BankPanel {
                Text(
                    stringResource(R.string.transfer_details),
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedTextField(
                    amount,
                    { amount = it.take(10) },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.amount_pln)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText =
                        if (total != null && source != null && !sufficientFunds) {
                            { Text(stringResource(R.string.insufficient_with_fee)) }
                        } else null,
                )
                OutlinedTextField(
                    title,
                    { title = it.take(140) },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.transfer_title)) },
                    singleLine = true,
                )
                OutlinedButton(
                    {
                        val today = LocalDate.now()
                        val selected = maxOf(day, today)
                        DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    date = LocalDate.of(year, month + 1, dayOfMonth).toString()
                                },
                                selected.year,
                                selected.monthValue - 1,
                                selected.dayOfMonth,
                            )
                            .apply {
                                datePicker.minDate =
                                    today
                                        .atStartOfDay(ZoneId.systemDefault())
                                        .toInstant()
                                        .toEpochMilli()
                            }
                            .show()
                    },
                    Modifier.fillMaxWidth(),
                ) {
                    Text("Data zlecenia · $dateLabel")
                }
                Text(
                    stringResource(R.string.transfer_type),
                    style = MaterialTheme.typography.labelLarge,
                )
                Column {
                    for (option in TransferType.entries) {
                        FilterChip(
                            selected = type == option,
                            onClick = { type = option },
                            label = { Text(option.label) },
                        )
                    }
                }
                total?.let {
                    Text(
                        "Razem · ${money(it.toPlainString())} PLN",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }

    if (review && source != null && total != null) {
        AlertDialog(
            onDismissRequest = { review = false },
            title = { Text(stringResource(R.string.transfer_preview)) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "${money(parsedAmount.toPlainString())} PLN",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text("Z rachunku ${accountLabel(source)}")
                    Text("Odbiorca · $recipient")
                    Text(destination)
                    Text("Tytuł · $title")
                    Text("${type.label} · $dateLabel")
                    Text("Koszt · ${money(type.fee.toPlainString())} PLN")
                    Text("Razem · ${money(total.toPlainString())} PLN")
                }
            },
            confirmButton = {
                TextButton({ review = false }) { Text(stringResource(R.string.done)) }
            },
        )
    }
}

private fun validDomesticAccount(number: String): Boolean {
    if (number.length != 26) return false
    // Polish IBAN checksum: move PL and the check digits to the end and map PL to 2521.
    return (number.drop(2) + "2521" + number.take(2))
        .toBigInteger()
        .mod(97.toBigInteger())
        .toInt() == 1
}
