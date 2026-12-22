package com.veyra.app

import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.*
import com.veyra.app.data.repository.*
import com.veyra.app.domain.model.parseTransactionAmount
import com.veyra.app.presentation.fx.*
import java.io.IOException
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FxViewModelTest {
    private class Fake : FxRepository {
        var fail = true
        var exchangeError: Exception? = null
        val keys = mutableListOf<String>()
        var quoteRequest: QuoteRequest? = null
        var q =
            FxQuote(
                "q",
                "PLN",
                "EUR",
                "100.00",
                "23.00",
                "0.23",
                "2026-11-17",
                "A",
                Instant.now().plusSeconds(60).toString(),
                "0.00",
            )

        override suspend fun accounts() =
            listOf(FxAccount(1, "PLN", "1000"), FxAccount(2, "EUR", "0"), FxAccount(3, "USD", "0"))

        override suspend fun rates() =
            FxRates("2026-11-17", "A", "NBP", mapOf("PLN" to "1", "EUR" to "4", "USD" to "3"), "")

        override suspend fun history(
            base: String,
            quote: String,
            start: String,
            end: String,
        ): FxHistory {
            delay((if (base == "EUR") 100 else 1).milliseconds)
            return FxHistory(
                base,
                quote,
                "NBP",
                listOf(RatePoint(end, if (base == "EUR") "4" else "3")),
            )
        }

        override suspend fun quote(body: QuoteRequest): FxQuote {
            quoteRequest = body
            return q
        }

        override suspend fun exchange(id: String, key: String): FxExchange {
            keys += key
            exchangeError?.let { throw it }
            if (fail) throw IOException()
            return FxExchange("operation", q, "900.00", "23.00", Instant.now().toString())
        }

        override suspend fun exchanges(offset: Int) = emptyList<FxExchange>()
    }

    @Test
    fun validatesPolishAmounts() {
        assertEquals("12.34", parseTransactionAmount("12,34")?.toPlainString())
        listOf("0", "-1", "1.234", "1000000.01", "NaN", "1e2").forEach {
            assertNull(parseTransactionAmount(it))
        }
    }

    @Test
    fun transferToUsdQuotesSelectedAccountsAndAmount() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val repo = Fake()
            val model = FxViewModel(repo, session)
            session.open("test")
            runCurrent()
            val rows = repo.accounts()
            model.prepareTransfer(rows[0], rows[2], "12,50")
            model.requestQuote()
            runCurrent()
            assertEquals(QuoteRequest("PLN", "USD", "12.50", 1, 3), repo.quoteRequest)
            assertTrue(repo.keys.isEmpty())
            session.close()
            runCurrent()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun timeoutRetryKeepsKeyAndRefreshesAfterSuccess() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val repo = Fake()
            val model = FxViewModel(repo, session)
            session.open("test")
            runCurrent()
            model.selectAccounts(1, 2)
            model.form(amount = "100,00")
            model.requestQuote()
            runCurrent()
            model.confirm()
            runCurrent()
            assertTrue(model.state.value.uncertain)
            model.selectAccounts(1, 2)
            model.form(amount = "200")
            assertEquals("100,00", model.state.value.amount)
            repo.fail = false
            model.confirm()
            runCurrent()
            assertEquals(2, repo.keys.size)
            assertEquals(repo.keys[0], repo.keys[1])
            assertEquals("operation", model.state.value.success?.id)
            assertFalse(model.state.value.uncertain)
            session.close()
            runCurrent()
            assertNull(model.state.value.success)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun newPairCancelsOldRequestAndEmptyHistoryIsValid() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val model = FxViewModel(Fake(), session)
            session.open("test")
            runCurrent()
            model.pair("EUR", "PLN")
            runCurrent()
            model.pair("USD", "PLN")
            advanceTimeBy(200.milliseconds)
            runCurrent()
            assertEquals("3", model.state.value.points.single().rate)
            assertTrue(model.state.value.operations.isEmpty())
            assertFalse(model.state.value.more)
            session.close()
            runCurrent()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun expiredQuoteCannotBeConfirmed() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val repo = Fake()
            repo.q = repo.q.copy(expires_at = Instant.now().minusSeconds(1).toString())
            val model = FxViewModel(repo, session)
            session.open("test")
            runCurrent()
            model.selectAccounts(1, 2)
            model.form(amount = "1")
            model.requestQuote()
            runCurrent()
            model.confirm()
            runCurrent()
            assertTrue(repo.keys.isEmpty())
            assertEquals(0L, model.state.value.remaining)
            session.close()
            runCurrent()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun insufficientFundsIsDefinitiveAndAllowsNewQuote() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val repo = Fake()
            repo.exchangeError =
                retrofit2.HttpException(
                    retrofit2.Response.error<Any>(
                        409,
                        "{\"detail\":\"insufficient_funds\"}".toResponseBody(),
                    )
                )
            val model = FxViewModel(repo, session)
            session.open("test")
            runCurrent()
            model.selectAccounts(1, 2)
            model.form(amount = "1")
            model.requestQuote()
            runCurrent()
            model.confirm()
            runCurrent()
            assertFalse(model.state.value.uncertain)
            assertNull(model.state.value.quote)
            assertEquals("Brak wystarczających środków.", model.state.value.error)
            session.close()
            runCurrent()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
