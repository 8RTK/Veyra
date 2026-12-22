package com.veyra.app.presentation.bank

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.veyra.app.R
import com.veyra.app.data.remote.TransactionRow
import com.veyra.app.presentation.v2.accountErrorMessage
import com.veyra.app.presentation.v2.money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun TransactionHistory(
    model: TransactionHistoryViewModel,
    initialAccount: Long? = null,
    back: (() -> Unit)? = null,
) {
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    var currency by rememberSaveable { mutableStateOf<String?>(null) }
    var account by rememberSaveable { mutableStateOf(initialAccount?.toString().orEmpty()) }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var filters by remember { mutableStateOf(TransactionFilters(accountId = initialAccount)) }
    var filterError by remember { mutableStateOf<String?>(null) }

    val version by model.refreshVersion.collectAsStateWithLifecycle()
    val history = remember(model, filters, version) { model.history(filters) }
    val cachedAt by history.cachedAt.collectAsStateWithLifecycle()
    val rows = history.pages.collectAsLazyPagingItems()
    LazyColumn(
        Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            if (back != null) SectionHeader("Historia transakcji", back)
            else
                Text(
                    stringResource(R.string.transaction_history),
                    style = MaterialTheme.typography.headlineLarge,
                )
            if (filters.accountId != null)
                TextButton({
                    account = ""
                    filters = filters.copy(accountId = null)
                }) {
                    Text(stringResource(R.string.show_all_accounts))
                }
        }
        item {
            OutlinedTextField(
                search,
                { search = it.take(200) },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.search_history)) },
                singleLine = true,
            )
            TextButton({ expanded = !expanded }) {
                Text(if (expanded) "Ukryj filtry" else "Pokaż filtry")
            }
            if (expanded) {
                HistoryChips(listOf("transfer" to "Przeniesienia", "exchange" to "Wymiany"), type) {
                    type = it
                }
                HistoryChips(listOf("PLN", "EUR", "USD").map { it to it }, currency) {
                    currency = it
                }
                OutlinedTextField(
                    account,
                    { account = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.account_id)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    from,
                    { from = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.date_from)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    to,
                    { to = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.date_until)) },
                    singleLine = true,
                )
            }
            filterError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    try {
                        val accountId = account.trim().takeIf { it.isNotEmpty() }?.toLong()
                        require(accountId == null || accountId > 0)
                        val start = from.trim().takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
                        val end = to.trim().takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
                        require(start == null || end == null || start <= end)
                        val zone = ZoneId.systemDefault()
                        val applied =
                            TransactionFilters(
                                type,
                                currency,
                                accountId,
                                start?.atStartOfDay(zone)?.toInstant()?.toString(),
                                end?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toString(),
                                search.trim().ifEmpty { null },
                            )
                        filterError = null
                        if (filters == applied) rows.refresh() else filters = applied
                    } catch (_: RuntimeException) {
                        filterError = "Sprawdź ID rachunku oraz zakres dat."
                    }
                }) {
                    Text(stringResource(R.string.apply))
                }
                TextButton({ rows.refresh() }) { Text(stringResource(R.string.refresh)) }
            }
        }
        cachedAt?.let { time -> item { CachedDataNotice(time) } }
        when (val refresh = rows.loadState.refresh) {
            LoadState.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            is LoadState.Error -> item { HistoryError(refresh.error, rows::retry) }
            is LoadState.NotLoading ->
                if (rows.itemCount == 0) item { Text(stringResource(R.string.no_matches)) }
        }
        items(rows.itemCount) { index ->
            rows[index]?.let { TransactionCard(it, filters.accountId) }
        }
        when (val append = rows.loadState.append) {
            LoadState.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            is LoadState.Error -> item { HistoryError(append.error, rows::retry) }
            is LoadState.NotLoading -> Unit
        }
    }
}

@Composable
private fun HistoryChips(
    options: List<Pair<String, String>>,
    selected: String?,
    choose: (String?) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(
                selected == value,
                { choose(value.takeUnless { it == selected }) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun HistoryError(error: Throwable, retry: () -> Unit) {
    Text(
        (error as? Exception)?.let(::accountErrorMessage) ?: "Nie udało się pobrać historii.",
        color = MaterialTheme.colorScheme.error,
    )
    TextButton(retry) { Text(stringResource(R.string.retry)) }
}

@Composable
internal fun RecentTransactions(
    model: TransactionHistoryViewModel,
    accountId: Long?,
    hidden: Boolean,
    open: () -> Unit,
) {
    val version by model.refreshVersion.collectAsStateWithLifecycle()
    val feed =
        remember(model, accountId, version) {
            model.history(TransactionFilters(accountId = accountId))
        }
    val rows = feed.pages.collectAsLazyPagingItems()
    val cachedAt by feed.cachedAt.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            stringResource(R.string.recent_transactions),
            style = MaterialTheme.typography.titleLarge,
        )
        TextButton(open) { Text(stringResource(R.string.history_link)) }
    }
    cachedAt?.let { CachedDataNotice(it) }
    when (val state = rows.loadState.refresh) {
        LoadState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
        is LoadState.Error -> HistoryError(state.error, rows::retry)
        is LoadState.NotLoading ->
            if (rows.itemCount == 0)
                BankPanel {
                    Text(
                        stringResource(R.string.no_transactions),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        stringResource(R.string.history_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
    }
    repeat(minOf(rows.itemCount, 3)) { i ->
        rows.peek(i)?.let { TransactionCard(it, accountId, hidden) }
    }
}

@Composable
private fun TransactionCard(row: TransactionRow, accountId: Long?, hidden: Boolean = false) {
    var expanded by rememberSaveable(row.id) { mutableStateOf(false) }
    val incoming = row.target_account_id == accountId
    val exchange = row.type == "exchange"
    val amount = if (incoming) row.target_amount else row.source_amount
    val currency = if (incoming) row.target_currency else row.source_currency
    val sign = if (accountId == null) "" else if (incoming) "+" else "−"
    val date =
        remember(row.created_at) {
            runCatching {
                    Instant.parse(row.created_at)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm"))
                }
                .getOrDefault(row.created_at)
        }
    Surface(
        onClick = { expanded = !expanded },
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        if (exchange) "⇄" else if (incoming) "↙" else "↗",
                        Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (exchange) "Wymiana walut" else "Przelew własny",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        date,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    if (hidden) "••••" else "$sign${money(amount)} $currency",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            if (expanded) {
                HorizontalDivider()
                Text("#${row.source_account_id} → #${row.target_account_id}")
                if (exchange && !hidden)
                    Text(
                        "${money(row.source_amount)} ${row.source_currency} → ${money(row.target_amount)} ${row.target_currency}"
                    )
                row.description?.let { Text(it) }
                Text(row.id, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
