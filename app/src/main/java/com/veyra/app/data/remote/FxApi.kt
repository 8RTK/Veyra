package com.veyra.app.data.remote

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

data class FxAccount(
    val account_id: Long,
    val currency: String,
    val balance: String,
    val name: String? = null,
    val is_default: Boolean = false,
)

data class FxRates(
    val date: String,
    val table_number: String,
    val source: String,
    val rates_in_pln: Map<String, String>,
    val fetched_at: String,
)

data class RatePoint(val date: String, val rate: String)

data class FxHistory(
    val base: String,
    val quote: String,
    val source: String,
    val points: List<RatePoint>,
)

data class QuoteRequest(
    val source_currency: String,
    val target_currency: String,
    val amount: String,
    val source_account_id: Long? = null,
    val target_account_id: Long? = null,
)

data class FxQuote(
    val id: String,
    val source_currency: String,
    val target_currency: String,
    val source_amount: String,
    val target_amount: String,
    val rate: String,
    val rate_date: String,
    val table_number: String,
    val expires_at: String,
    val fee: String,
    val source_account_id: Long? = null,
    val target_account_id: Long? = null,
)

data class ConfirmRequest(val quote_id: String)

data class FxExchange(
    val id: String,
    val quote: FxQuote,
    val source_balance_after: String,
    val target_balance_after: String,
    val created_at: String,
)

interface FxApi {
    @GET("accounts") suspend fun accounts(@Header("Authorization") auth: String): List<FxAccount>

    @GET("fx/rates") suspend fun rates(): FxRates

    @GET("fx/history")
    suspend fun history(
        @Query("base") base: String,
        @Query("quote") quote: String,
        @Query("start") start: String,
        @Query("end") end: String,
    ): FxHistory

    @POST("fx/quotes")
    suspend fun quote(@Header("Authorization") auth: String, @Body body: QuoteRequest): FxQuote

    @POST("fx/exchanges")
    suspend fun exchange(
        @Header("Authorization") auth: String,
        @Header("Idempotency-Key") key: String,
        @Body body: ConfirmRequest,
    ): FxExchange

    @GET("fx/exchanges")
    suspend fun exchanges(
        @Header("Authorization") auth: String,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int,
    ): List<FxExchange>
}
