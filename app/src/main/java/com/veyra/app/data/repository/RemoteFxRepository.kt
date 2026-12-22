package com.veyra.app.data.repository

import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.ConfirmRequest
import com.veyra.app.data.remote.FxAccount
import com.veyra.app.data.remote.FxApi
import com.veyra.app.data.remote.FxExchange
import com.veyra.app.data.remote.FxHistory
import com.veyra.app.data.remote.FxQuote
import com.veyra.app.data.remote.FxRates
import com.veyra.app.data.remote.QuoteRequest
import com.veyra.app.data.remote.parseErrorDetail
import javax.inject.Inject
import retrofit2.HttpException

interface FxRepository {
    suspend fun accounts(): List<FxAccount>

    suspend fun rates(): FxRates

    suspend fun history(base: String, quote: String, start: String, end: String): FxHistory

    suspend fun quote(body: QuoteRequest): FxQuote

    suspend fun exchange(id: String, key: String): FxExchange

    suspend fun exchanges(offset: Int): List<FxExchange>
}

class RemoteFxRepository
@Inject
constructor(private val api: FxApi, private val session: SessionStore) : FxRepository {
    override suspend fun accounts() = session.authorized { api.accounts(it) }

    override suspend fun rates() = api.rates()

    override suspend fun history(base: String, quote: String, start: String, end: String) =
        api.history(base, quote, start, end)

    override suspend fun quote(body: QuoteRequest) = session.authorized { api.quote(it, body) }

    override suspend fun exchange(id: String, key: String) =
        session.authorized { api.exchange(it, key, ConfirmRequest(id)) }

    override suspend fun exchanges(offset: Int) =
        session.authorized { api.exchanges(it, offset = offset) }
}

fun fxError(error: Throwable): String {
    val http = error as? HttpException ?: return "Brak połączenia. Spróbuj ponownie."
    val code =
        runCatching { parseErrorDetail(http.response()?.errorBody()?.string())?.asString }
            .getOrNull()
    return when (code) {
        "rates_unavailable" -> "Kursy NBP są chwilowo niedostępne. Spróbuj ponownie."
        "quote_expired" -> "Wycena wygasła. Pobierz nową ofertę."
        "insufficient_funds" -> "Brak wystarczających środków."
        "quote_already_executed" -> "Ta wycena została już zrealizowana. Sprawdź historię."
        "idempotency_key_reused" ->
            "Identyfikator potwierdzenia został już użyty. Sprawdź historię."
        "balance_limit_exceeded" -> "Przekroczono limit salda rachunku."
        "quote_not_found" -> "Nie znaleziono wyceny. Pobierz nową ofertę."
        "amount_too_small" -> "Kwota jest zbyt mała dla tej wymiany."
        else ->
            when (http.code()) {
                401 -> "Sesja wygasła. Zaloguj się ponownie."
                422 -> "Sprawdź waluty i kwotę (maksymalnie 2 miejsca po przecinku)."
                else -> "Nie udało się pobrać danych. Spróbuj ponownie."
            }
    }
}
