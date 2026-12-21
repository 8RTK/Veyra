package com.veyra.app.presentation.fx

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.FxAccount
import com.veyra.app.data.remote.FxExchange
import com.veyra.app.data.remote.FxQuote
import com.veyra.app.data.remote.FxRates
import com.veyra.app.data.remote.QuoteRequest
import com.veyra.app.data.remote.RatePoint
import com.veyra.app.data.repository.FxRepository
import com.veyra.app.data.repository.fxError
import com.veyra.app.domain.model.parseTransactionAmount
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FxState(
    val accounts: List<FxAccount>? = null,
    val rates: FxRates? = null,
    val base: String = "USD",
    val counter: String = "PLN",
    val days: Long = 30,
    val points: List<RatePoint> = emptyList(),
    val chartLoading: Boolean = false,
    val chartError: String? = null,
    val sourceId: Long? = null,
    val targetId: Long? = null,
    val source: String = "PLN",
    val target: String = "EUR",
    val amount: String = "",
    val quote: FxQuote? = null,
    val remaining: Long = 0,
    val busy: Boolean = false,
    val uncertain: Boolean = false,
    val error: String? = null,
    val success: FxExchange? = null,
    val operations: List<FxExchange> = emptyList(),
    val historyLoading: Boolean = false,
    val more: Boolean = true,
    val historyError: String? = null,
    val accountError: String? = null,
    val ratesError: String? = null,
)

@HiltViewModel
class FxViewModel
@Inject
constructor(private val repository: FxRepository, private val session: SessionStore) : ViewModel() {
    private val mutable = MutableStateFlow(FxState())
    val state = mutable.asStateFlow()
    private var chartJob: Job? = null
    private var quoteJob: Job? = null
    private var timer: Job? = null
    private var historyJob: Job? = null
    private var offset = 0
    private var key: String? = null
    private var generation = -1L

    init {
        viewModelScope.launch {
            session.state.collect { s ->
                if (generation != s.generation) {
                    generation = s.generation
                    chartJob?.cancel()
                    quoteJob?.cancel()
                    timer?.cancel()
                    historyJob?.cancel()
                    mutable.value = FxState()
                    key = null
                    offset = 0
                    if (s.authenticated) {
                        refresh()
                        loadChart()
                        loadHistory(true)
                    }
                }
            }
        }
    }

    // Requests also guard their results against a changed session.
    private fun launchRequest(block: suspend () -> Unit) = viewModelScope.launch { block() }

    fun refresh() {
        val g = generation
        launchRequest {
            try {
                val a = repository.accounts()
                if (g == generation) mutable.update { it.copy(accounts = a, accountError = null) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (g == generation) mutable.update { it.copy(accountError = fxError(e)) }
            }
        }
        launchRequest {
            try {
                val r = repository.rates()
                if (g == generation) mutable.update { it.copy(rates = r, ratesError = null) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (g == generation) mutable.update { it.copy(ratesError = fxError(e)) }
            }
        }
    }

    fun pair(base: String, counter: String, days: Long = state.value.days) {
        if (base == counter) return
        mutable.update { it.copy(base = base, counter = counter, days = days) }
        loadChart()
    }

    fun loadChart() {
        chartJob?.cancel()
        val s = state.value
        val g = generation
        mutable.update { it.copy(chartLoading = true, chartError = null, points = emptyList()) }
        chartJob = launchRequest {
            try {
                val end = LocalDate.now(ZoneOffset.UTC)
                val result =
                    repository.history(
                        s.base,
                        s.counter,
                        end.minusDays(s.days - 1).toString(),
                        end.toString(),
                    )
                currentCoroutineContext().ensureActive()
                if (g == generation)
                    mutable.update { it.copy(points = result.points, chartLoading = false) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (g == generation)
                    mutable.update { it.copy(chartLoading = false, chartError = fxError(e)) }
            }
        }
    }

    fun selectAccounts(sourceId: Long?, targetId: Long?) {
        if (state.value.busy || state.value.uncertain) return
        val a = state.value.accounts?.find { it.account_id == sourceId }
        val b = state.value.accounts?.find { it.account_id == targetId }
        form(source = a?.currency ?: state.value.source, target = b?.currency ?: state.value.target)
        mutable.update { it.copy(sourceId = sourceId, targetId = targetId, quote = null) }
    }

    fun prepareTransfer(source: FxAccount, target: FxAccount, amount: String) {
        if (state.value.busy || state.value.uncertain || source.currency == target.currency) return
        form(source.currency, target.currency, amount)
        mutable.update { it.copy(sourceId = source.account_id, targetId = target.account_id) }
    }

    fun form(
        source: String = state.value.source,
        target: String = state.value.target,
        amount: String = state.value.amount,
    ) {
        if (state.value.busy || state.value.uncertain || source == target) return
        quoteJob?.cancel()
        timer?.cancel()
        key = null
        mutable.update {
            it.copy(
                source = source,
                target = target,
                amount = amount,
                sourceId = if (source == it.source) it.sourceId else null,
                targetId = if (target == it.target) it.targetId else null,
                quote = null,
                error = null,
                success = null,
            )
        }
    }

    fun dismissQuote() {
        if (!state.value.busy && !state.value.uncertain) {
            timer?.cancel()
            key = null
            mutable.update { it.copy(quote = null) }
        }
    }

    fun requestQuote() {
        val s = state.value
        if (s.busy || s.uncertain) return
        val sourceAccount = s.accounts?.find { it.account_id == s.sourceId }
        val targetAccount = s.accounts?.find { it.account_id == s.targetId }
        if (
            sourceAccount == null ||
                targetAccount == null ||
                sourceAccount.currency != s.source ||
                targetAccount.currency != s.target ||
                sourceAccount.currency == targetAccount.currency
        ) {
            mutable.update { it.copy(error = "Wybierz dwa rachunki w różnych walutach.") }
            return
        }
        val amount = parseTransactionAmount(s.amount)
        if (amount == null) {
            mutable.update {
                it.copy(error = "Podaj kwotę od 0,01 do 1 000 000,00 (maks. 2 miejsca).")
            }
            return
        }
        val g = generation
        mutable.update { it.copy(busy = true, error = null, success = null) }
        quoteJob = launchRequest {
            try {
                val q =
                    repository.quote(
                        QuoteRequest(
                            s.source,
                            s.target,
                            amount.toPlainString(),
                            s.sourceId,
                            s.targetId,
                        )
                    )
                if (g != generation) return@launchRequest
                key = UUID.randomUUID().toString()
                mutable.update { it.copy(quote = q, busy = false) }
                timer?.cancel()
                timer = launchRequest {
                    while (true) {
                        val seconds =
                            Duration.between(Instant.now(), Instant.parse(q.expires_at))
                                .seconds
                                .coerceAtLeast(0)
                        mutable.update { it.copy(remaining = seconds) }
                        if (seconds == 0L) break
                        delay(250.milliseconds)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (g == generation) mutable.update { it.copy(busy = false, error = fxError(e)) }
            }
        }
    }

    fun confirm() {
        val s = state.value
        val q = s.quote ?: return
        val k = key ?: return
        if (s.busy || (!s.uncertain && !Instant.now().isBefore(Instant.parse(q.expires_at)))) return
        val g = generation
        mutable.update { it.copy(busy = true, error = null) }
        launchRequest {
            try {
                val result = repository.exchange(q.id, k)
                if (g != generation) return@launchRequest
                timer?.cancel()
                key = null
                mutable.update {
                    it.copy(busy = false, uncertain = false, quote = null, success = result)
                }
                refresh()
                loadHistory(true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (g != generation) return@launchRequest
                val unknown = e !is retrofit2.HttpException || e.code() >= 500
                mutable.update {
                    it.copy(
                        busy = false,
                        uncertain = unknown,
                        error =
                            if (unknown)
                                "Sprawdzamy wynik. Połączenie przerwano; ponów sprawdzenie tej samej operacji."
                            else fxError(e),
                        quote = if (unknown) q else null,
                    )
                }
            }
        }
    }

    fun loadHistory(reset: Boolean = false) {
        if (!reset && (state.value.historyLoading || !state.value.more)) return
        if (reset) {
            historyJob?.cancel()
            offset = 0
        }
        val page = offset
        val g = generation
        mutable.update {
            it.copy(
                historyLoading = true,
                historyError = null,
                operations = if (reset) emptyList() else it.operations,
            )
        }
        historyJob = launchRequest {
            try {
                val result = repository.exchanges(page)
                currentCoroutineContext().ensureActive()
                if (g != generation) return@launchRequest
                offset = page + result.size
                mutable.update {
                    it.copy(
                        operations = (it.operations + result).distinctBy { row -> row.id },
                        historyLoading = false,
                        more = result.size == 20,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (g == generation)
                    mutable.update { it.copy(historyLoading = false, historyError = fxError(e)) }
            }
        }
    }
}
