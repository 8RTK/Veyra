package com.veyra.app.presentation.fx

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veyra.app.data.remote.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val currencies = listOf("PLN", "EUR", "USD")
private fun number(value: String, digits: Int = 2): String = runCatching {
    NumberFormat.getNumberInstance(Locale.forLanguageTag("pl-PL")).apply { minimumFractionDigits = digits; maximumFractionDigits = maxOf(digits, value.substringAfter('.', "").length) }.format(value.toBigDecimal())
}.getOrDefault(value)
private fun date(value: String): String = runCatching { LocalDate.parse(value).format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) }.getOrDefault(value)
private fun time(value: String): String = runCatching { Instant.parse(value).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) }.getOrDefault(value)

@Composable private fun CurrencyChoice(label: String, selected: String, excluded: String, enabled: Boolean = true, change: (String) -> Unit) {
    Column { Text(label, style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { currencies.filter { it != excluded }.forEach { c -> FilterChip(selected == c, { change(c) }, label = { Text(c) }, enabled = enabled) } }
    }
}
@Composable private fun Notice(message: String?, retry: (() -> Unit)? = null) {
    message?.let { Text(it, color = MaterialTheme.colorScheme.error); if (retry != null) TextButton(retry) { Text("Spróbuj ponownie") } }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun FxScreen(model: FxViewModel, startWithExchange: Boolean = false, back: () -> Unit) {
    val s by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.refresh() }
    var tab by rememberSaveable { mutableIntStateOf(if (startWithExchange) 1 else 0) }
    MaterialTheme(colorScheme = if (androidx.compose.foundation.isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF8CE6D0)) else lightColorScheme(primary = Color(0xFF006B58))) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                TextButton(back) { Text("← Wróć") }
                Text("Waluty", style = MaterialTheme.typography.headlineLarge)
                PrimaryTabRow(tab) { listOf("Kursy", "Wymiana", "Historia").forEachIndexed { i, name -> Tab(tab == i, { tab = i }, text = { Text(name) }) } }
                PullToRefreshBox(isRefreshing = tab == 2 && s.historyLoading, onRefresh = { if (tab == 2) model.loadHistory(true) else { model.refresh(); model.loadChart() } }, modifier = Modifier.weight(1f)) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (tab == 0) {
                            Text("Kursy referencyjne NBP", style = MaterialTheme.typography.titleLarge)
                            Text("Tabela A • publikacja dzienna • bez prowizji i spreadu", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton({ model.refresh(); model.loadChart() }) { Text("Odśwież kursy") }
                            CurrencyChoice("Waluta bazowa", s.base, s.counter) { model.pair(it, s.counter) }
                            TextButton({ model.pair(s.counter, s.base) }) { Text("⇄ Odwróć parę") }
                            CurrencyChoice("Waluta docelowa", s.counter, s.base) { model.pair(s.base, it) }
                            s.rates?.let { rates ->
                                val base = rates.rates_in_pln[s.base]?.toBigDecimalOrNull()
                                val counter = rates.rates_in_pln[s.counter]?.toBigDecimalOrNull()
                                val rate = if (base != null && counter != null && counter.signum() > 0) {
                                    base.divide(counter, 8, RoundingMode.HALF_EVEN)
                                } else null
                                Text("1 ${s.base} = ${rate?.let { number(it.toPlainString(), 4) } ?: "—"} ${s.counter}", style = MaterialTheme.typography.headlineSmall)
                                Text("Publikacja: ${date(rates.date)} • ${rates.table_number}")
                            }
                            Notice(s.ratesError, model::refresh)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("1T" to 7L, "1M" to 30L, "3M" to 90L, "1R" to 365L).forEach { (label, days) -> FilterChip(s.days == days, { model.pair(s.base, s.counter, days) }, label = { Text(label) }) } }
                            if (s.chartLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Notice(s.chartError, model::loadChart)
                            if (!s.chartLoading && s.chartError == null) ElevatedCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Historia kursu • ${s.base}/${s.counter}", style = MaterialTheme.typography.titleLarge)
                                    RateChart(s.points, s.base, s.counter)
                                    Text("Przesuń palcem po wykresie, aby sprawdzić notowanie.", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        } else if (tab == 1) {
                            Notice(s.accountError, model::refresh)
                            val enabled = !s.busy && !s.uncertain
                            CurrencyChoice("Z konta", s.source, s.target, enabled) { model.form(source = it) }
                            TextButton({ model.form(source = s.target, target = s.source) }, enabled = enabled) { Text("⇄ Odwróć waluty") }
                            CurrencyChoice("Na konto", s.target, s.source, enabled) { model.form(target = it) }
                            val sourceAccounts = s.accounts.orEmpty().filter { it.currency == s.source }
                            val targetAccounts = s.accounts.orEmpty().filter { it.currency == s.target }
                            com.veyra.app.presentation.v2.AccountPicker("Rachunek źródłowy", sourceAccounts, s.sourceId, enabled) { model.selectAccounts(it, s.targetId) }
                            com.veyra.app.presentation.v2.AccountPicker("Rachunek docelowy", targetAccounts, s.targetId, enabled) { model.selectAccounts(s.sourceId, it) }
                            Text("Dostępne na rachunku: ${sourceAccounts.find { it.account_id == s.sourceId }?.let { number(it.balance) } ?: "—"} ${s.source}")
                            if (sourceAccounts.isEmpty() || targetAccounts.isEmpty()) Text("Utwórz rachunek potrzebnej waluty w Menu → Konto.")
                            OutlinedTextField(s.amount, { model.form(amount = it) }, Modifier.fillMaxWidth(), enabled = enabled, label = { Text("Kwota w ${s.source}") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                            Notice(s.error)
                            Button(model::requestQuote, Modifier.fillMaxWidth(), enabled = enabled && s.sourceId != null && s.targetId != null) { Text(if (s.busy) "Pobieranie…" else "Sprawdź wycenę") }
                            s.success?.let { result -> ElevatedCard { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Wymiana zakończona", style = MaterialTheme.typography.titleLarge)
                                Text("Otrzymano ${number(result.quote.target_amount)} ${result.quote.target_currency}")
                                Text("Numer operacji: ${result.id}")
                            } } }
                            PortfolioCard(s)
                            Text("Twoje rachunki", style = MaterialTheme.typography.titleLarge)
                            currencies.forEach { currency ->
                                ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp)) {
                                    Text(currency, style = MaterialTheme.typography.labelLarge)
                                    Text(s.accounts?.let { accounts -> number(accounts.filter { it.currency == currency }.fold(BigDecimal.ZERO) { sum, a -> sum + a.balance.toBigDecimal() }.toPlainString()) } ?: "—", style = MaterialTheme.typography.headlineMedium)
                                } }
                            }
                        } else {
                            Text("Historia wymian", style = MaterialTheme.typography.titleLarge)
                            Text("Przeciągnij w dół, aby odświeżyć.", style = MaterialTheme.typography.bodySmall)
                            Notice(s.historyError, { model.loadHistory(true) })
                            if (s.operations.isEmpty() && !s.historyLoading && s.historyError == null) Text("Nie masz jeszcze wymian.")
                            s.operations.forEach { row -> ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${row.quote.source_currency} → ${row.quote.target_currency}", style = MaterialTheme.typography.titleLarge)
                                Text("Oddano ${number(row.quote.source_amount)} ${row.quote.source_currency}")
                                Text("Otrzymano ${number(row.quote.target_amount)} ${row.quote.target_currency}")
                                Text(time(row.created_at))
                                Text("Kurs: ${number(row.quote.rate, 4)} • ${date(row.quote.rate_date)}")
                                Text("Prowizja: ${number(row.quote.fee)} ${row.quote.source_currency}")
                                Text("Rachunki: #${row.quote.source_account_id ?: "—"} → #${row.quote.target_account_id ?: "—"}")
                                Text("Numer operacji: ${row.id}", style = MaterialTheme.typography.bodySmall)
                            } } }
                            if (s.historyLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if (s.more && !s.historyLoading) OutlinedButton({ model.loadHistory() }) { Text("Wczytaj kolejne") }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
        s.quote?.let { q -> ModalBottomSheet(onDismissRequest = model::dismissQuote) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Potwierdź wymianę", style = MaterialTheme.typography.headlineSmall)
                Text("Rachunki: #${q.source_account_id ?: "—"} → #${q.target_account_id ?: "—"}")
                Text("Oddajesz ${number(q.source_amount)} ${q.source_currency}")
                Text("Otrzymujesz ${number(q.target_amount)} ${q.target_currency}", style = MaterialTheme.typography.headlineSmall)
                Text("Kurs ${number(q.rate, 4)} • ${date(q.rate_date)} • ${q.table_number}")
                Text("Prowizja ${number(q.fee)} ${q.source_currency}")
                Text(if (s.remaining > 0) "Wycena ważna jeszcze ${s.remaining} s" else "Wycena wygasła. Pobierz nową ofertę.")
                Notice(s.error)
                Button(model::confirm, Modifier.fillMaxWidth(), enabled = !s.busy && (s.remaining > 0 || s.uncertain)) { Text(if (s.busy) "Sprawdzamy wynik…" else if (s.uncertain) "Sprawdź wynik ponownie" else "Potwierdzam wymianę") }
                if (!s.uncertain && !s.busy) TextButton(model::dismissQuote) { Text("Wróć do formularza") }
            }
        } }
    }
}

@Composable private fun RateChart(points: List<RatePoint>, base: String, quote: String) {
    if (points.isEmpty()) { Text("Brak notowań w wybranym okresie."); return }
    var selected by remember(points) { mutableIntStateOf(points.lastIndex) }
    val values = points.map { it.rate.toBigDecimal() }
    val min = values.min(); val max = values.max()
    val change = (values.last() - values.first()).multiply(BigDecimal(100)).divide(values.first(), 2, RoundingMode.HALF_EVEN)
    Text("Zmiana: ${if (change.signum() > 0) "+" else ""}${number(change.toPlainString())}%")
    Text("Min ${number(min.toPlainString(), 4)} • Max ${number(max.toPlainString(), 4)}")
    Text("${date(points[selected].date)}: 1 $base = ${number(points[selected].rate, 4)} $quote", style = MaterialTheme.typography.titleMedium)
    val days = points.map { LocalDate.parse(it.date).toEpochDay() }
    val span = (days.last() - days.first()).coerceAtLeast(1)
    val color = MaterialTheme.colorScheme.primary
    val range = (max - min).takeIf { it.signum() != 0 } ?: BigDecimal.ONE
    Canvas(Modifier.fillMaxWidth().height(200.dp).semantics { contentDescription = "Wykres $base do $quote. Zmiana $change procent. Wybierz datę suwakiem poniżej." }
        .pointerInput(points) { detectTapGestures { pos -> selected = days.indices.minBy { abs((days[it] - days.first()).toFloat() / span * size.width - pos.x) } } }
        .pointerInput(points) { detectDragGestures { changeEvent, _ -> changeEvent.consume(); selected = days.indices.minBy { abs((days[it] - days.first()).toFloat() / span * size.width - changeEvent.position.x) } } }) {
        fun position(i: Int) = Offset(if (points.size == 1) size.width / 2 else (days[i] - days.first()).toFloat() / span * size.width,
            if (max == min) size.height / 2 else size.height - 12 - values[i].subtract(min).divide(range, 12, RoundingMode.HALF_EVEN).toFloat() * (size.height - 24))
        val line = Path().apply { points.indices.forEach { i -> val p = position(i); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        if (points.size > 1) {
            val area = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = .25f), Color.Transparent)))
            drawPath(line, color, style = Stroke(3.dp.toPx()))
        }
        for (step in 1..3) {
            val y = size.height * step / 4
            drawLine(color.copy(alpha = .1f), Offset(0f, y), Offset(size.width, y))
        }
        val p = position(selected)
        drawLine(color.copy(alpha = .4f), Offset(p.x, 0f), Offset(p.x, size.height))
        drawCircle(color, 5.dp.toPx(), p)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(date(points.first().date)); Text(date(points.last().date)) }
    if (points.size > 1) Slider(selected.toFloat(), { selected = it.toInt() }, valueRange = 0f..points.lastIndex.toFloat(), steps = (points.size - 2).coerceAtLeast(0), modifier = Modifier.semantics { contentDescription = "Wybierz notowanie"; stateDescription = "${date(points[selected].date)}, ${number(points[selected].rate, 4)} $quote" })
}
