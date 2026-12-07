package com.veyra.app.presentation.bank

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.paging.*
import androidx.paging.compose.collectAsLazyPagingItems
import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.TransactionRow
import com.veyra.app.presentation.v2.V2Service
import com.veyra.app.presentation.v2.money
import com.veyra.app.presentation.v2.v2Message
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class TransactionFilters(
    val type: String? = null, val currency: String? = null, val accountId: Long? = null,
    val from: String? = null, val to: String? = null, val search: String? = null
)

@HiltViewModel
class TransactionHistoryViewModel @Inject constructor(
    private val service: V2Service, private val session: SessionStore
) : ViewModel() {
    fun history(filters: TransactionFilters): kotlinx.coroutines.flow.Flow<PagingData<TransactionRow>> {
        val generation = session.state.value.generation
        return Pager(PagingConfig(pageSize = 20, enablePlaceholders = false)) {
            object : PagingSource<String, TransactionRow>() {
                override fun getRefreshKey(state: PagingState<String, TransactionRow>): String? = null

                override suspend fun load(params: LoadParams<String>): LoadResult<String, TransactionRow> {
                    if (session.state.value.generation != generation) return LoadResult.Invalid()
                    return try {
                        val page = service.call { auth ->
                            service.api.transactions(
                                auth, filters.type, filters.accountId, filters.currency, filters.from,
                                filters.to, filters.search, params.loadSize.coerceAtMost(100), params.key
                            )
                        }
                        if (session.state.value.generation != generation) return LoadResult.Invalid()
                        LoadResult.Page(page.items, prevKey = null, nextKey = page.next_cursor)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        LoadResult.Error(error)
                    }
                }
            }
        }.flow
    }
}

@Composable
fun TransactionHistory(model: TransactionHistoryViewModel) {
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    var currency by rememberSaveable { mutableStateOf<String?>(null) }
    var account by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var filters by remember { mutableStateOf(TransactionFilters()) }
    var filterError by remember { mutableStateOf<String?>(null) }

    val history = remember(model, filters) { model.history(filters) }
    val rows = history.collectAsLazyPagingItems()
    LazyColumn(
        Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Historia transakcji", style = MaterialTheme.typography.headlineSmall)
        }
        item {
            OutlinedTextField(search, { search = it.take(200) }, Modifier.fillMaxWidth(),
                label = { Text("Szukaj po opisie lub ID") }, singleLine = true)
            TextButton({ expanded = !expanded }) { Text(if (expanded) "Ukryj filtry" else "Pokaż filtry") }
            if (expanded) {
                HistoryChips(listOf("transfer" to "Przeniesienia", "exchange" to "Wymiany"), type) { type = it }
                HistoryChips(listOf("PLN", "EUR", "USD").map { it to it }, currency) { currency = it }
                OutlinedTextField(account, { account = it }, Modifier.fillMaxWidth(),
                    label = { Text("ID rachunku") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(from, { from = it }, Modifier.fillMaxWidth(),
                    label = { Text("Od dnia (RRRR-MM-DD)") }, singleLine = true)
                OutlinedTextField(to, { to = it }, Modifier.fillMaxWidth(),
                    label = { Text("Do dnia włącznie (RRRR-MM-DD)") }, singleLine = true)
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
                        val applied = TransactionFilters(type, currency, accountId,
                            start?.atStartOfDay(zone)?.toInstant()?.toString(),
                            end?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toString(),
                            search.trim().ifEmpty { null })
                        filterError = null
                        if (filters == applied) rows.refresh() else filters = applied
                    } catch (_: RuntimeException) {
                        filterError = "Sprawdź ID rachunku oraz zakres dat."
                    }
                }) { Text("Zastosuj") }
                TextButton({ rows.refresh() }) { Text("Odśwież") }
            }
        }
        when (val refresh = rows.loadState.refresh) {
            LoadState.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            is LoadState.Error -> item { HistoryError(refresh.error, rows::retry) }
            is LoadState.NotLoading -> if (rows.itemCount == 0) item { Text("Brak pasujących operacji.") }
        }
        items(rows.itemCount) { index -> rows[index]?.let { TransactionCard(it) } }
        when (val append = rows.loadState.append) {
            LoadState.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            is LoadState.Error -> item { HistoryError(append.error, rows::retry) }
            is LoadState.NotLoading -> Unit
        }
    }
}

@Composable
private fun HistoryChips(options: List<Pair<String, String>>, selected: String?, choose: (String?) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected == value, { choose(value.takeUnless { it == selected }) }, label = { Text(label) })
        }
    }
}

@Composable
private fun HistoryError(error: Throwable, retry: () -> Unit) {
    Text((error as? Exception)?.let(::v2Message) ?: "Nie udało się pobrać historii.",
        color = MaterialTheme.colorScheme.error)
    TextButton(retry) { Text("Spróbuj ponownie") }
}

@Composable
private fun TransactionCard(row: TransactionRow) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (row.type == "exchange") "Wymiana" else "Przeniesienie",
                style = MaterialTheme.typography.titleMedium)
            val source = "${money(row.source_amount)} ${row.source_currency}"
            val target = "${money(row.target_amount)} ${row.target_currency}"
            Text(if (row.type == "exchange") "$source → $target" else source)
            Text("#${row.source_account_id} → #${row.target_account_id}")
            row.description?.let { Text(it) }
            val date = runCatching {
                Instant.parse(row.created_at).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
            }.getOrDefault(row.created_at)
            Text(date, style = MaterialTheme.typography.bodySmall)
            Text(row.id, style = MaterialTheme.typography.bodySmall)
        }
    }
}
