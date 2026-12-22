package com.veyra.app.presentation.fx

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.veyra.app.R
import com.veyra.app.domain.model.parseTransactionAmount
import com.veyra.app.presentation.bank.BankPanel
import com.veyra.app.presentation.v2.AmountKeypad
import com.veyra.app.presentation.v2.TransferRow
import java.math.RoundingMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExchangeForm(s: FxState, model: FxViewModel, back: () -> Unit) {
    var optionsOpen by rememberSaveable { mutableStateOf(false) }
    val accounts = s.accounts.orEmpty()
    val source =
        accounts.find { it.account_id == s.sourceId }
            ?: accounts.firstOrNull { it.currency == s.source }
            ?: accounts.firstOrNull()
    val destinations = accounts.filter { it.currency != source?.currency }
    val target =
        destinations.find { it.account_id == s.targetId }
            ?: destinations.firstOrNull { it.currency == s.target }
            ?: destinations.firstOrNull()
    val enabled = !s.busy && !s.uncertain && s.quote == null
    LaunchedEffect(source, target, enabled) {
        if (
            enabled &&
                source != null &&
                target != null &&
                (s.sourceId != source.account_id || s.targetId != target.account_id)
        ) {
            model.selectAccounts(source.account_id, target.account_id)
        }
    }
    val amount = parseTransactionAmount(s.amount)
    val rates = s.rates?.rates_in_pln
    val from = rates?.get(source?.currency)?.toBigDecimalOrNull()
    val to = rates?.get(target?.currency)?.toBigDecimalOrNull()
    val rate =
        if (from != null && to != null && to.signum() > 0)
            from.divide(to, 8, RoundingMode.HALF_EVEN)
        else null
    Column(
        Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(back) { Text(stringResource(R.string.back_arrow)) }
            Text(stringResource(R.string.exchange), style = MaterialTheme.typography.headlineMedium)
            if (rate != null)
                Text(
                    "1 ${source?.currency} ≈ ${formatFxNumber(rate.setScale(4, RoundingMode.HALF_EVEN).toPlainString(), 4)} ${target?.currency}",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            val canSwap = source != null && target != null
            // Overlap the two cards with the button's 48 dp touch target, leaving a 4 dp seam.
            Column(verticalArrangement = Arrangement.spacedBy(if (canSwap) (-22).dp else 4.dp)) {
                TransferRow(
                    "Sprzedajesz",
                    accounts,
                    source,
                    enabled,
                    { id ->
                        val next = accounts.first { it.account_id == id }
                        val other =
                            target?.takeIf { it.currency != next.currency }
                                ?: accounts.firstOrNull { it.currency != next.currency }
                        model.selectAccounts(id, other?.account_id)
                    },
                ) {
                    Text(
                        s.amount.ifEmpty { "0,00" },
                        Modifier.semantics {
                            contentDescription = "Kwota w ${source?.currency.orEmpty()}"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.End,
                    )
                }
                if (canSwap) {
                    Box(Modifier.fillMaxWidth().zIndex(1f), contentAlignment = Alignment.Center) {
                        IconButton(
                            onClick = {
                                model.selectAccounts(target.account_id, source.account_id)
                            },
                            enabled = enabled,
                            modifier =
                                Modifier.size(48.dp).semantics {
                                    contentDescription = "Odwróć wymianę"
                                },
                        ) {
                            Surface(
                                Modifier.size(32.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                border =
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        "⇅",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                            }
                        }
                    }
                }
                TransferRow(
                    "Kupujesz",
                    destinations,
                    target,
                    enabled,
                    { model.selectAccounts(source?.account_id, it) },
                ) {
                    val estimate =
                        if (amount != null && rate != null)
                            amount.multiply(rate).setScale(2, RoundingMode.HALF_EVEN)
                        else null
                    Text(
                        estimate?.let { "≈ ${formatFxNumber(it.toPlainString())}" } ?: "—",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
            if (source != null)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    for (preset in listOf("50", "100", "200")) {
                        FilterChip(
                            selected = s.amount == preset,
                            onClick = { model.form(amount = preset) },
                            enabled = enabled,
                            label = { Text("$preset ${source.currency}") },
                        )
                    }
                }
            Column { AmountKeypad(s.amount, enabled) { model.form(amount = it) } }
            if (s.accounts == null && s.accountError == null)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            if (s.accounts != null && target == null)
                Text(stringResource(R.string.exchange_requires_accounts))
            FxNotice(s.accountError, model::refresh)
            FxNotice(s.error)
            s.success?.let { result ->
                BankPanel {
                    Text(
                        stringResource(R.string.exchange_complete),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Otrzymano ${formatFxNumber(result.quote.target_amount)} ${result.quote.target_currency}"
                    )
                    Text("Numer operacji: ${result.id}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        TextButton(
            { optionsOpen = true },
            modifier = Modifier.align(Alignment.CenterHorizontally),
            enabled = enabled,
        ) {
            Text(stringResource(R.string.exchange_options))
        }
        Button(
            model::requestQuote,
            Modifier.fillMaxWidth().heightIn(min = 52.dp),
            enabled =
                enabled &&
                    amount != null &&
                    source != null &&
                    target != null &&
                    source.account_id == s.sourceId &&
                    target.account_id == s.targetId,
        ) {
            Text(if (s.busy) "Pobieranie…" else "Sprawdź wycenę")
        }
    }
    if (optionsOpen)
        ModalBottomSheet(onDismissRequest = { optionsOpen = false }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.recurring_exchange),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(stringResource(R.string.recurring_exchange_hint))
                val pair =
                    if (source != null && target != null) " ${source.currency} → ${target.currency}"
                    else ""
                com.veyra.app.presentation.v2.MonthlyReminder(enabled, "Wymiana$pair w Veyra")
            }
        }
}
