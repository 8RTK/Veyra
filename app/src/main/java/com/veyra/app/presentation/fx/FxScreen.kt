package com.veyra.app.presentation.fx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veyra.app.R
import com.veyra.app.presentation.bank.BankPanel
import com.veyra.app.presentation.bank.SectionHeader
import com.veyra.app.presentation.bank.SectionTabs
import java.math.RoundingMode

@Composable
private fun CurrencyChoice(
    label: String,
    selected: String,
    excluded: String,
    enabled: Boolean = true,
    change: (String) -> Unit,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            supportedCurrencies
                .filter { it != excluded }
                .forEach { c ->
                    FilterChip(selected == c, { change(c) }, label = { Text(c) }, enabled = enabled)
                }
        }
    }
}

@Composable
internal fun FxNotice(message: String?, retry: (() -> Unit)? = null) {
    message?.let {
        Text(it, color = MaterialTheme.colorScheme.error)
        if (retry != null) TextButton(retry) { Text(stringResource(R.string.retry)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FxScreen(model: FxViewModel, startWithExchange: Boolean = false, back: () -> Unit) {
    val s by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.refresh() }
    var tab by rememberSaveable { mutableIntStateOf(if (startWithExchange) 1 else 0) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (tab == 1) {
            val leave = { if (startWithExchange) back() else tab = 0 }
            androidx.activity.compose.BackHandler(!startWithExchange && s.quote == null, leave)
            ExchangeForm(s, model, leave)
        } else
            Column(
                Modifier.widthIn(max = 600.dp)
                    .fillMaxSize()
                    .imePadding()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(4.dp))
                SectionHeader(listOf("Kursy walut", "Wymiana walut", "Historia wymian")[tab], back)
                SectionTabs(listOf("Kursy", "Wymiana", "Historia"), tab) { tab = it }
                key(tab) {
                    PullToRefreshBox(
                        isRefreshing = tab == 2 && s.historyLoading,
                        onRefresh = {
                            if (tab == 2) model.loadHistory(true)
                            else {
                                model.refresh()
                                model.loadChart()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            Modifier.fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (tab == 0) {
                                BankPanel(highlight = true) {
                                    Text(
                                        "${s.base}  /  ${s.counter}",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    val rates = s.rates
                                    val base =
                                        rates?.rates_in_pln?.get(s.base)?.toBigDecimalOrNull()
                                    val counter =
                                        rates?.rates_in_pln?.get(s.counter)?.toBigDecimalOrNull()
                                    val rate =
                                        if (
                                            base != null && counter != null && counter.signum() > 0
                                        ) {
                                            base.divide(counter, 8, RoundingMode.HALF_EVEN)
                                        } else null
                                    Text(
                                        "1 ${s.base} = ${rate?.let { formatFxNumber(it.toPlainString(), 4) } ?: "—"} ${s.counter}",
                                        style = MaterialTheme.typography.headlineMedium,
                                    )
                                    Text(
                                        rates?.let {
                                            "NBP · ${it.table_number} · ${formatFxDate(it.date)}"
                                        } ?: "Kurs referencyjny NBP",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    TextButton({
                                        model.refresh()
                                        model.loadChart()
                                    }) {
                                        Text(stringResource(R.string.refresh_rates))
                                    }
                                }
                                FxNotice(s.ratesError, model::refresh)
                                BankPanel {
                                    Text(
                                        stringResource(R.string.quotes),
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    val periods = listOf(7L, 30L, 90L, 365L)
                                    SectionTabs(
                                        listOf("1T", "1M", "3M", "1R"),
                                        periods.indexOf(s.days),
                                    ) {
                                        model.pair(s.base, s.counter, periods[it])
                                    }
                                    if (s.chartLoading)
                                        LinearProgressIndicator(Modifier.fillMaxWidth())
                                    FxNotice(s.chartError, model::loadChart)
                                    if (!s.chartLoading && s.chartError == null)
                                        RateChart(s.points, s.base, s.counter)
                                }
                                BankPanel {
                                    CurrencyChoice("Waluta bazowa", s.base, s.counter) {
                                        model.pair(it, s.counter)
                                    }
                                    TextButton({ model.pair(s.counter, s.base) }) {
                                        Text(stringResource(R.string.reverse_pair))
                                    }
                                    CurrencyChoice("Waluta docelowa", s.counter, s.base) {
                                        model.pair(s.base, it)
                                    }
                                }
                                PortfolioCard(s)
                            } else {
                                Text(
                                    stringResource(R.string.swipe_refresh),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                FxNotice(s.historyError, { model.loadHistory(true) })
                                if (
                                    s.operations.isEmpty() &&
                                        !s.historyLoading &&
                                        s.historyError == null
                                )
                                    Text(stringResource(R.string.no_exchanges))
                                s.operations.forEach { row ->
                                    BankPanel {
                                        Text(
                                            "${row.quote.source_currency} → ${row.quote.target_currency}",
                                            style = MaterialTheme.typography.titleLarge,
                                        )
                                        Text(
                                            "Oddano ${formatFxNumber(row.quote.source_amount)} ${row.quote.source_currency}"
                                        )
                                        Text(
                                            "Otrzymano ${formatFxNumber(row.quote.target_amount)} ${row.quote.target_currency}"
                                        )
                                        Text(formatFxTime(row.created_at))
                                        Text(
                                            "Kurs: ${formatFxNumber(row.quote.rate, 4)} • ${formatFxDate(row.quote.rate_date)}"
                                        )
                                        Text(
                                            "Prowizja: ${formatFxNumber(row.quote.fee)} ${row.quote.source_currency}"
                                        )
                                        Text(
                                            "Rachunki: #${row.quote.source_account_id ?: "—"} → #${row.quote.target_account_id ?: "—"}"
                                        )
                                        Text(
                                            "Numer operacji: ${row.id}",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                                if (s.historyLoading)
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                if (s.more && !s.historyLoading)
                                    OutlinedButton({ model.loadHistory() }) {
                                        Text(stringResource(R.string.load_more))
                                    }
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }
                }
            }
        s.quote?.let { q ->
            ModalBottomSheet(onDismissRequest = model::dismissQuote) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.confirm_exchange),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    BankPanel(highlight = true) {
                        Text(
                            "Rachunki: #${q.source_account_id ?: "—"} → #${q.target_account_id ?: "—"}"
                        )
                        Text("Oddajesz ${formatFxNumber(q.source_amount)} ${q.source_currency}")
                        Text(
                            "Otrzymujesz ${formatFxNumber(q.target_amount)} ${q.target_currency}",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                    Text(
                        "Kurs ${formatFxNumber(q.rate, 4)} • ${formatFxDate(q.rate_date)} • ${q.table_number}"
                    )
                    Text("Prowizja ${formatFxNumber(q.fee)} ${q.source_currency}")
                    Text(
                        if (s.remaining > 0) "Wycena ważna jeszcze ${s.remaining} s"
                        else "Wycena wygasła. Pobierz nową ofertę."
                    )
                    FxNotice(s.error)
                    Button(
                        model::confirm,
                        Modifier.fillMaxWidth(),
                        enabled = !s.busy && (s.remaining > 0 || s.uncertain),
                    ) {
                        Text(
                            if (s.busy) "Sprawdzamy wynik…"
                            else if (s.uncertain) "Sprawdź wynik ponownie"
                            else "Potwierdzam wymianę"
                        )
                    }
                    if (!s.uncertain && !s.busy)
                        TextButton(model::dismissQuote) {
                            Text(stringResource(R.string.back_to_form))
                        }
                }
            }
        }
    }
}
