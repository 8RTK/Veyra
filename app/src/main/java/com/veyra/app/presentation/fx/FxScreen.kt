package com.veyra.app.presentation.fx

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import com.veyra.app.presentation.v2.TransferRow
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
import com.veyra.app.presentation.bank.BankPanel
import com.veyra.app.presentation.bank.SectionHeader
import com.veyra.app.presentation.bank.SectionTabs
import androidx.compose.ui.Alignment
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
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (tab == 1) {
            val leave = { if (startWithExchange) back() else tab = 0 }
            androidx.activity.compose.BackHandler(!startWithExchange && s.quote == null, leave)
            ExchangeForm(s, model, leave)
        } else Column(Modifier.widthIn(max = 600.dp).fillMaxSize().imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.height(4.dp))
            SectionHeader(listOf("Kursy walut", "Wymiana walut", "Historia wymian")[tab], back)
            SectionTabs(listOf("Kursy", "Wymiana", "Historia"), tab) { tab = it }
            key(tab) {
                PullToRefreshBox(isRefreshing = tab == 2 && s.historyLoading, onRefresh = { if (tab == 2) model.loadHistory(true) else { model.refresh(); model.loadChart() } }, modifier = Modifier.weight(1f)) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (tab == 0) {
                            BankPanel(highlight = true) {
                                Text("${s.base}  /  ${s.counter}", color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.titleMedium)
                                val rates = s.rates
                                val base = rates?.rates_in_pln?.get(s.base)?.toBigDecimalOrNull()
                                val counter = rates?.rates_in_pln?.get(s.counter)?.toBigDecimalOrNull()
                                val rate = if (base != null && counter != null && counter.signum() > 0) {
                                    base.divide(counter, 8, RoundingMode.HALF_EVEN)
                                } else null
                                Text("1 ${s.base} = ${rate?.let { number(it.toPlainString(), 4) } ?: "—"} ${s.counter}", style = MaterialTheme.typography.headlineMedium)
                                Text(rates?.let { "NBP · ${it.table_number} · ${date(it.date)}" } ?: "Kurs referencyjny NBP",
                                    style = MaterialTheme.typography.bodyMedium)
                                TextButton({ model.refresh(); model.loadChart() }) { Text("Odśwież kursy") }
                            }
                            Notice(s.ratesError, model::refresh)
                            BankPanel {
                                Text("Notowania", style = MaterialTheme.typography.titleLarge)
                                val periods = listOf(7L, 30L, 90L, 365L)
                                SectionTabs(listOf("1T", "1M", "3M", "1R"), periods.indexOf(s.days)) {
                                    model.pair(s.base, s.counter, periods[it])
                                }
                                if (s.chartLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                                Notice(s.chartError, model::loadChart)
                                if (!s.chartLoading && s.chartError == null) RateChart(s.points, s.base, s.counter)
                            }
                            BankPanel {
                                CurrencyChoice("Waluta bazowa", s.base, s.counter) { model.pair(it, s.counter) }
                                TextButton({ model.pair(s.counter, s.base) }) { Text("⇄ Odwróć parę") }
                                CurrencyChoice("Waluta docelowa", s.counter, s.base) { model.pair(s.base, it) }
                            }
                            PortfolioCard(s)
                        } else {
                            Text("Przeciągnij w dół, aby odświeżyć.", style = MaterialTheme.typography.bodySmall)
                            Notice(s.historyError, { model.loadHistory(true) })
                            if (s.operations.isEmpty() && !s.historyLoading && s.historyError == null) Text("Nie masz jeszcze wymian.")
                            s.operations.forEach { row -> BankPanel {
                                Text("${row.quote.source_currency} → ${row.quote.target_currency}", style = MaterialTheme.typography.titleLarge)
                                Text("Oddano ${number(row.quote.source_amount)} ${row.quote.source_currency}")
                                Text("Otrzymano ${number(row.quote.target_amount)} ${row.quote.target_currency}")
                                Text(time(row.created_at))
                                Text("Kurs: ${number(row.quote.rate, 4)} • ${date(row.quote.rate_date)}")
                                Text("Prowizja: ${number(row.quote.fee)} ${row.quote.source_currency}")
                                Text("Rachunki: #${row.quote.source_account_id ?: "—"} → #${row.quote.target_account_id ?: "—"}")
                                Text("Numer operacji: ${row.id}", style = MaterialTheme.typography.bodySmall)
                            } }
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
                Text("Potwierdź wymianę", style = MaterialTheme.typography.headlineMedium)
                BankPanel(highlight = true) {
                Text("Rachunki: #${q.source_account_id ?: "—"} → #${q.target_account_id ?: "—"}")
                Text("Oddajesz ${number(q.source_amount)} ${q.source_currency}")
                Text("Otrzymujesz ${number(q.target_amount)} ${q.target_currency}", style = MaterialTheme.typography.headlineSmall)
                }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun ExchangeForm(s: FxState, model: FxViewModel, back: () -> Unit) {
    var optionsOpen by rememberSaveable { mutableStateOf(false) }
    val accounts = s.accounts.orEmpty()
    val source = accounts.find { it.account_id == s.sourceId }
        ?: accounts.firstOrNull { it.currency == s.source } ?: accounts.firstOrNull()
    val destinations = accounts.filter { it.currency != source?.currency }
    val target = destinations.find { it.account_id == s.targetId }
        ?: destinations.firstOrNull { it.currency == s.target } ?: destinations.firstOrNull()
    val enabled = !s.busy && !s.uncertain && s.quote == null
    LaunchedEffect(source, target, enabled) {
        if (enabled && source != null && target != null &&
            (s.sourceId != source.account_id || s.targetId != target.account_id)) {
            model.selectAccounts(source.account_id, target.account_id)
        }
    }
    val amount = parseFxAmount(s.amount)
    val rates = s.rates?.rates_in_pln
    val from = rates?.get(source?.currency)?.toBigDecimalOrNull()
    val to = rates?.get(target?.currency)?.toBigDecimalOrNull()
    val rate = if (from != null && to != null && to.signum() > 0) from.divide(to, 8, RoundingMode.HALF_EVEN) else null
    Column(Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(back) { Text("← Wróć") }
            Text("Wymiana walut", style = MaterialTheme.typography.headlineMedium)
            if (rate != null) Text("1 ${source?.currency} ≈ ${number(rate.setScale(4, RoundingMode.HALF_EVEN).toPlainString(), 4)} ${target?.currency}",
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            val canSwap = source != null && target != null
            // Overlap the two cards with the button's 48 dp touch target, leaving a 4 dp seam.
            Column(verticalArrangement = Arrangement.spacedBy(if (canSwap) (-22).dp else 4.dp)) {
                TransferRow("Sprzedajesz", accounts, source, enabled, { id ->
                    val next = accounts.first { it.account_id == id }
                    val other = target?.takeIf { it.currency != next.currency } ?: accounts.firstOrNull { it.currency != next.currency }
                    model.selectAccounts(id, other?.account_id)
                }) {
                    Text(s.amount.ifEmpty { "0,00" }, Modifier.semantics { contentDescription = "Kwota w ${source?.currency.orEmpty()}" },
                        style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.End)
                }
                if (canSwap) {
                    Box(Modifier.fillMaxWidth().zIndex(1f), contentAlignment = Alignment.Center) {
                        IconButton(onClick = { model.selectAccounts(target.account_id, source.account_id) },
                            enabled = enabled, modifier = Modifier.size(48.dp)
                            .semantics { contentDescription = "Odwróć wymianę" }) {
                            Surface(Modifier.size(32.dp), shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("⇅", color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                }
                TransferRow("Kupujesz", destinations, target, enabled, { model.selectAccounts(source?.account_id, it) }) {
                    val estimate = if (amount != null && rate != null) amount.multiply(rate).setScale(2, RoundingMode.HALF_EVEN) else null
                    Text(estimate?.let { "≈ ${number(it.toPlainString())}" } ?: "—", style = MaterialTheme.typography.titleLarge)
                }
            }
            if (source != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                for (preset in listOf("50", "100", "200")) {
                    FilterChip(selected = s.amount == preset, onClick = { model.form(amount = preset) },
                        enabled = enabled, label = { Text("$preset ${source.currency}") })
                }
            }
            Column { AmountKeypad(s.amount, enabled) { model.form(amount = it) } }
            if (s.accounts == null && s.accountError == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (s.accounts != null && target == null) Text("Do wymiany potrzebujesz rachunków w dwóch walutach.")
            Notice(s.accountError, model::refresh)
            Notice(s.error)
            s.success?.let { result -> BankPanel {
                Text("Wymiana zakończona", style = MaterialTheme.typography.titleMedium)
                Text("Otrzymano ${number(result.quote.target_amount)} ${result.quote.target_currency}")
                Text("Numer operacji: ${result.id}", style = MaterialTheme.typography.bodySmall)
            } }
        }
        TextButton({ optionsOpen = true }, modifier = Modifier.align(Alignment.CenterHorizontally), enabled = enabled) {
            Text("Opcje wymiany")
        }
        Button(model::requestQuote, Modifier.fillMaxWidth().heightIn(min = 52.dp),
            enabled = enabled && amount != null && source != null && target != null && source.account_id == s.sourceId && target.account_id == s.targetId) {
            Text(if (s.busy) "Pobieranie…" else "Sprawdź wycenę")
        }
    }
    if (optionsOpen) ModalBottomSheet(onDismissRequest = { optionsOpen = false }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Wymiana cykliczna", style = MaterialTheme.typography.headlineSmall)
            Text("Kalendarz przypomni Ci o wymianie raz w miesiącu. Kurs sprawdzisz i zatwierdzisz w aplikacji.")
            val pair = if (source != null && target != null) " ${source.currency} → ${target.currency}" else ""
            com.veyra.app.presentation.v2.MonthlyReminder(enabled, "Wymiana$pair w Veyra")
        }
    }
}

@Composable private fun AmountKeypad(value: String, enabled: Boolean, change: (String) -> Unit) {
    val normalized = value.replace('.', ',')
    for (row in listOf("123", "456", "789", ",0⌫")) {
        Row(Modifier.fillMaxWidth()) {
            for (key in row) {
                TextButton(onClick = {
                    val next = when (key) {
                        '⌫' -> normalized.dropLast(1)
                        ',' -> if (normalized.isEmpty()) "0," else "$normalized,"
                        else -> if (normalized == "0") key.toString() else normalized + key
                    }
                    if (key == '⌫' || next.matches(Regex("[0-9]{1,7}(,[0-9]{0,2})?"))) change(next)
                }, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 68.dp)
                    .semantics { if (key == '⌫') contentDescription = "Usuń ostatnią cyfrę" }) {
                    Text(key.toString(), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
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
